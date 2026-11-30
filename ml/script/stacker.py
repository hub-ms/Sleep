"""2단계 스태커 — 딥모델 사후확률에 **인과(trailing) 긴 문맥**을 더해 단계를 다시 고른다.

왜 필요한가(실측 2026-11-25):
  - 딥모델 입력 문맥은 20 에포크(10분)뿐인데, GBDT 게이트에서 과거 20분·60분 평균을 더하면
    bid 홀드아웃 macro 0.583 → 0.634 로 올랐다(ml/experiments/bid_holdout_gate.py).
  - 사후확률을 중심 평활만 해서는 이득이 없었다(decode_gate.py, 0.491 → 0.479~0.489).
  - 그래서 확률 + 피처의 trailing 평균을 **로지스틱 회귀**로 다시 결합한다. v8 fold 모델의
    OOF 사후확률로 잰 sleep_accel 테스트 macro 0.475 → 0.537(stacker_gate.py).

입력 28열(에포크마다, 순서 고정 — Kotlin `SleepStacker` 와 같아야 한다):
  probs(4) | trail41(probs)(4) | trail121(probs)(4) | trail41(feat)(8) | trail121(feat)(8)
  feat = 스칼라 원값 act_var_3min..act_mean_log(0~4) + 호흡 breath_cycle_cv / regularity / quality.
trailing 평균은 **현재 포함 과거 w 에포크**다(세션 초반엔 있는 만큼만) — 스트리밍에서 그대로 계산된다.

출력: 4클래스 확률. 이 뒤에 기존 디코딩 체인(바이어스 → 시간 prior → Viterbi → 규칙)을 그대로 건다.

사용:
  python stacker.py fit --runs <fold run 디렉터리...> --out <stacker.json> [--norm-stats ...]
  → 각 fold 모델의 **테스트** 피험자 사후확률(그 모델이 학습에 쓰지 않은 = OOF)로 학습한다.
"""
import argparse
import json
from pathlib import Path

import numpy as np

STACK_WINDOWS = (41, 121)                 # 에포크. 41 ≈ 20분, 121 ≈ 60분
STACK_SCALAR_IDX = (0, 1, 2, 3, 4)        # SCALAR_NAMES 의 활동 5열
STACK_BREATH_IDX = (2, 4, 5)              # BREATH_FEATURE_NAMES: cycle_cv / regularity / quality
N_CLASSES = 4
N_STACK_FEATURES = N_CLASSES * (1 + len(STACK_WINDOWS)) \
    + (len(STACK_SCALAR_IDX) + len(STACK_BREATH_IDX)) * len(STACK_WINDOWS)


def trailing_mean(x, w):
    """(T, D) → (T, D). t 시점 값 = x[max(0, t-w+1) .. t] 평균."""
    x = np.asarray(x, dtype=np.float64)
    c = np.cumsum(np.vstack([np.zeros((1, x.shape[1])), x]), axis=0)
    idx = np.arange(1, len(x) + 1)
    lo = np.maximum(idx - w, 0)
    return (c[idx] - c[lo]) / (idx - lo)[:, None]


def stack_features(probs, scalars, breath):
    """probs (T,4), scalars (T,≥5) 원값, breath (T,6) → (T, N_STACK_FEATURES)."""
    n = len(probs)
    s = np.nan_to_num(np.asarray(scalars, dtype=np.float64)[:n, list(STACK_SCALAR_IDX)])
    b = np.nan_to_num(np.asarray(breath, dtype=np.float64)[:n, list(STACK_BREATH_IDX)])
    f = np.hstack([s, b])
    p = np.asarray(probs, dtype=np.float64)
    out = np.hstack([p] + [trailing_mean(p, w) for w in STACK_WINDOWS]
                    + [trailing_mean(f, w) for w in STACK_WINDOWS])
    assert out.shape[1] == N_STACK_FEATURES
    return out


def load_stacker(path):
    d = json.loads(Path(path).read_text(encoding="utf-8"))
    assert d["n_features"] == N_STACK_FEATURES, "스태커 입력 폭이 코드와 다르다"
    return d


def apply_stacker(stacker, probs, scalars, breath):
    """스태커 확률 (T,4). stacker 가 None 이면 probs 그대로."""
    if stacker is None:
        return np.asarray(probs, dtype=np.float64)
    x = stack_features(probs, scalars, breath)
    z = (x - np.asarray(stacker["mean"])) / np.asarray(stacker["scale"])
    logits = z @ np.asarray(stacker["coef"]).T + np.asarray(stacker["intercept"])
    logits -= logits.max(axis=1, keepdims=True)
    e = np.exp(logits)
    return e / e.sum(axis=1, keepdims=True)


def fit_stacker(rows, c=1.0):
    """rows: [(X (T,F), y (T,))]. 표준화 + 다항 로지스틱. JSON 직렬화 가능한 dict 를 돌려준다."""
    from sklearn.linear_model import LogisticRegression

    X = np.concatenate([x for x, _ in rows])
    y = np.concatenate([y for _, y in rows])
    mean = X.mean(axis=0)
    scale = X.std(axis=0)
    scale[scale < 1e-9] = 1.0
    m = LogisticRegression(max_iter=3000, C=c).fit((X - mean) / scale, y)
    return {"n_features": N_STACK_FEATURES, "windows": list(STACK_WINDOWS),
            "scalar_idx": list(STACK_SCALAR_IDX), "breath_idx": list(STACK_BREATH_IDX),
            "mean": mean.tolist(), "scale": scale.tolist(),
            "coef": m.coef_.tolist(), "intercept": m.intercept_.tolist(),
            "n_epochs": int(len(y)), "C": c}


def subject_rows(packs, subjects_dir):
    """collect_nights 결과 → 스태커 학습 행. S·B 원값은 피험자 파일에서 다시 읽는다."""
    from postprocess import _resolve_subject_dir

    rows = []
    for sid, y, probs, _ in packs:
        d = _resolve_subject_dir(subjects_dir, sid)
        S = np.load(d / f"S_{sid}.npy")
        bf = d / f"B_{sid}.npy"
        B = np.load(bf) if bf.exists() else np.zeros((len(S), 6), dtype=np.float32)
        n = min(len(probs), len(y), len(S), len(B))
        rows.append((stack_features(probs[:n], S[:n], B[:n]), np.asarray(y[:n])))
    return rows

_REPO = Path(__file__).resolve().parents[2]
KOTLIN_PARAMS_PATH = (_REPO / "shared/src/commonMain/kotlin/com/soundsleeper/app/util/SleepStackerParams.kt")
KOTLIN_FIXTURE_PATH = (_REPO / "shared/src/commonTest/kotlin/com/soundsleeper/app/util/AccelBreathFixture.kt")


def _kt_arr(v, kind="double"):
    if kind == "float":
        return "floatArrayOf(" + ", ".join(repr(float(x)) + "f" for x in v) + ")"
    return "doubleArrayOf(" + ", ".join(repr(float(x)) for x in v) + ")"


def _kt_mat(a, kind="double"):
    rows = ",\n".join("        " + _kt_arr(r, kind) for r in a)
    return "arrayOf(\n" + rows + ",\n    )"


def write_kotlin_params(st, out):
    """배포 계수를 Kotlin object 로 쓴다. 손으로 고치지 않도록 생성 출처를 박아 둔다."""
    out.write_text(
        "package com.soundsleeper.app.util\n\n"
        "/**\n"
        " * 배포 스태커 계수. **`python ml/script/stacker.py kotlin --in <stacker.json>` 가 생성했다"
        " — 손으로 고치지 않는다.**\n"
        f" * 학습: OOF {st['n_epochs']} 에포크, C={st.get('C', 1.0)}. 열 순서는 [SleepStacker] 주석 참조.\n"
        " */\n"
        "object SleepStackerParams {\n"
        "    val DEFAULT: StackerParams? = StackerParams(\n"
        f"        mean = {_kt_arr(st['mean'])},\n"
        f"        scale = {_kt_arr(st['scale'])},\n"
        f"        coef = {_kt_mat(st['coef'])},\n"
        f"        intercept = {_kt_arr(st['intercept'])},\n"
        "    )\n"
        "}\n", encoding="utf-8")
    print(f"Kotlin 계수: {out}")


def fixture_accel_signal(n_ep):
    """결정적 합성 가속도(Kotlin 테스트가 같은 식으로 다시 만든다 — 배열을 박제하지 않는다).

    z = 1 + 0.002·sin(2π·0.25t) + 0.0005·sin(2π·3.1t), x = 0.0003·sin(2π·1.7t), y = 0.0003·cos(2π·2.3t).
    """
    t = np.arange(n_ep * 1500) / 50.0
    X = np.zeros((n_ep, 1500, 4))
    X[:, :, 0] = (0.0003 * np.sin(2 * np.pi * 1.7 * t)).reshape(n_ep, 1500)
    X[:, :, 1] = (0.0003 * np.cos(2 * np.pi * 2.3 * t)).reshape(n_ep, 1500)
    X[:, :, 2] = (1.0 + 0.002 * np.sin(2 * np.pi * 0.25 * t)
                  + 0.0005 * np.sin(2 * np.pi * 3.1 * t)).reshape(n_ep, 1500)
    return X


def write_fixture(out):
    """합성 입력으로 파이썬 결과를 박제한다 — SleepStacker / AccelBreathExtractor 대조용.

    스태커: 무작위 계수 + 무작위 확률·스칼라(5열)·호흡 125 에포크(121 창이 다 차도록) → apply_stacker 출력.
    가속도 호흡: [fixture_accel_signal] 6 에포크 → 스트리밍 절차(accel_breath_stream_check)의 출력.
    ⚠️ JVM 메서드 64KB 제한 때문에 큰 배열(가속도 원신호)은 박제하지 않고 식으로 다시 만든다.
    """
    import sys as _sys
    _sys.path.insert(0, str(_REPO / "ml" / "experiments"))
    from accel_breath_stream_check import stream_features

    rng = np.random.default_rng(7)
    T = 125
    probs = rng.dirichlet(np.ones(N_CLASSES), size=T).astype(np.float32)
    scal = (rng.normal(size=(T, 5)) * 0.5).astype(np.float32)
    br = rng.uniform(size=(T, 6)).astype(np.float32)
    st = {"n_features": N_STACK_FEATURES, "mean": rng.normal(size=N_STACK_FEATURES).tolist(),
          "scale": rng.uniform(0.5, 2.0, size=N_STACK_FEATURES).tolist(),
          "coef": (rng.normal(size=(N_CLASSES, N_STACK_FEATURES)) * 0.3).tolist(),
          "intercept": rng.normal(size=N_CLASSES).tolist()}
    exp_st = apply_stacker(st, probs, scal, br)

    n_ep = 6
    exp_br = stream_features(fixture_accel_signal(n_ep))

    # 2026-11-26: 앱에서 스태커를 걷어냈다(배포 모델이 밤 단위 피처 GBDT 로 바뀜) — 가속도 호흡 대조만 남긴다.
    # 스태커 기대값(exp_st)은 파이썬 회귀 확인용으로만 계산한다.
    assert exp_st.shape == (T, N_CLASSES)
    out.write_text(
        "package com.soundsleeper.app.util\n\n"
        "// 생성: python ml/script/stacker.py fixture (가속도 호흡 부분) — 손으로 고치지 않는다.\n"
        "object AccelBreathFixture {\n"
        f"    /** 가속도 호흡 대조: AccelBreathParityTest 가 같은 식으로 {n_ep} 에포크 신호를 만든다. */\n"
        f"    const val ACCEL_EPOCHS = {n_ep}\n"
        f"    val ACCEL_EXPECTED = {_kt_mat(exp_br)}\n"
        "}\n", encoding="utf-8")
    print(f"fixture: {out}")


def main():
    p = argparse.ArgumentParser(description=__doc__)
    sub = p.add_subparsers(dest="cmd", required=True)
    f = sub.add_parser("fit")
    f.add_argument("--runs", nargs="+", required=True, help="fold run 디렉터리들(테스트 = OOF)")
    f.add_argument("--out", required=True)
    f.add_argument("--norm-stats", default=None, help="기본: config 의 norm_stats_source")
    f.add_argument("--C", type=float, default=1.0)
    k = sub.add_parser("kotlin", help="stacker.json → SleepStackerParams.kt")
    k.add_argument("--in", dest="inp", required=True)
    k.add_argument("--out", default=str(KOTLIN_PARAMS_PATH))
    fx = sub.add_parser("fixture", help="Kotlin 대조 테스트용 fixture(스태커·가속도 호흡)")
    fx.add_argument("--out", default=str(KOTLIN_FIXTURE_PATH))
    a = p.parse_args()

    if a.cmd == "kotlin":
        write_kotlin_params(load_stacker(a.inp), Path(a.out))
        return
    if a.cmd == "fixture":
        write_fixture(Path(a.out))
        return

    import postprocess as pp
    import tensorflow as tf

    import model as model_module
    from preprocess import SA_SUBJECTS, norm_stats_path

    rows, seen = [], set()
    for run in map(Path, a.runs):
        cfg = json.loads((run / "config.json").read_text(encoding="utf-8"))
        stats_path = a.norm_stats or norm_stats_path(cfg.get("norm_stats_source", "sleep_accel"))
        stats = np.load(stats_path, allow_pickle=True).item()
        m = tf.keras.models.load_model(run / "infer_model.keras", compile=False,
                                       custom_objects={"TransitionCRF": model_module.TransitionCRF})
        test = [s for s in cfg["test_subjects"] if s not in seen]
        seen.update(test)
        packs = pp.collect_nights(m, SA_SUBJECTS, test, stats, cfg["context"], True, drop_hr=True)
        rows += subject_rows(packs, SA_SUBJECTS)
        print(f"  {run.name}: OOF {len(test)}명", flush=True)
    st = fit_stacker(rows, c=a.C)
    Path(a.out).write_text(json.dumps(st, indent=1), encoding="utf-8")
    print(f"스태커 저장: {a.out} (OOF {len(seen)}명 / {st['n_epochs']} 에포크)")


if __name__ == "__main__":
    main()
