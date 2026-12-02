"""contract 7 수면 단계 모델 — 252 피처 + 폰 방식 BCG 심박 6열(CH3) = 336 피처, REM/Light 판별기를 같은 그래프에.

왜(2026-12-02): bid 홀드아웃(한 밤 단위, 디코딩 포함) contract 6 0.676 → CH3 추가 0.696(final_lr_eval --extras CH3).
CH3 는 bcg_device.py 가 밤 단위·2^k 0패딩 힐베르트로 계산한 값이라 앱(BcgExtractor.kt)이 그대로 재현할 수 있다.

피처(에포크마다, 순서 고정 — Kotlin SleepFeatureModel 과 같아야 한다):
  x = [스칼라 nohr 12열 | 가속도 호흡 6열 | 심박 CH3 6열]        24열
  z = (x − 밤 중앙값) / (밤 IQR + 1e-6)                           24열
  out = [x|z] 와 그 trail11/41/121, lead11/41/121                 336열
출력 = 1단 GBDT softmax p 에 판별기 s=sigmoid(…)로 p(L)+p(R) 를 재분배: [W, (L+R)(1−s), D, (L+R)s].

사용:
  python feature_model7.py build --holdout <json> --out-dir <폴더> --transition <npy> --time-prior <npy>
  python feature_model7.py fixture     # Kotlin BcgExtractor·SleepFeatureModel(336) 대조 fixture
"""
import argparse
import json
import sys
from pathlib import Path

import numpy as np

import bcg_device
from feature_model import (FM_SCALAR_IDX, FM_WINDOWS, N_CLASSES, export_model, leading_mean,
                           training_subjects)
from stacker import trailing_mean

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "experiments"))

CONTRACT = 7
N_BASE7 = len(FM_SCALAR_IDX) + 6 + 6
N_FEATURES7 = 2 * N_BASE7 * (1 + 2 * len(FM_WINDOWS))
REPO = Path(__file__).resolve().parents[2]


def night_features7(scalars, breath, ch):
    """scalars (T,19), breath (T,6), ch (T,6) 한 밤 → (T, 336)."""
    s = np.nan_to_num(np.asarray(scalars, np.float64))[:, list(FM_SCALAR_IDX)]
    b = np.nan_to_num(np.asarray(breath, np.float64))
    c = np.nan_to_num(np.asarray(ch, np.float64))
    n = min(len(s), len(b), len(c))
    x = np.hstack([s[:n], b[:n], c[:n]])
    iqr = np.percentile(x, 75, axis=0) - np.percentile(x, 25, axis=0)
    z = (x - np.median(x, axis=0)) / (iqr + 1e-6)
    base = np.hstack([x, z])
    out = np.hstack([base] + [trailing_mean(base, w) for w in FM_WINDOWS]
                    + [leading_mean(base, w) for w in FM_WINDOWS])
    assert out.shape[1] == N_FEATURES7
    return out


def load_subject(d, sid):
    """피험자 기록 → 밤 단위 피처(이어붙임), 라벨, 시간 피처, 밤 경계."""
    from lr_gate import night_bounds
    from preprocess import SCALAR_NAMES
    S = np.load(d / f"S_{sid}.npy")
    bf = d / f"B_{sid}.npy"
    B = np.load(bf) if bf.exists() else np.zeros((len(S), 6), np.float32)
    CH = np.load(d / f"CH3_{sid}.npy")
    y = np.load(d / f"y_{sid}.npy")
    n = min(len(S), len(B), len(CH), len(y))
    b = night_bounds(d, sid, n)
    X = np.vstack([night_features7(S[a:c], B[a:c], CH[a:c]) for a, c in zip(b[:-1], b[1:])]).astype(np.float32)
    return X, y[:n].astype(int), S[:n, SCALAR_NAMES.index("time_feature")], list(zip(b[:-1], b[1:]))


def predict_json(model, X):
    """{m1, m2} JSON → 판별기 재분배 확률(numpy 기준 구현, tflite 검증용)."""
    from feature_model import predict_proba_json
    p = predict_proba_json(model["m1"], X)
    m2 = model["m2"]
    raw = np.full(len(X), float(np.asarray(m2["baseline"]).ravel()[0]))
    Xd = np.asarray(X, np.float64)
    for per in m2["trees"]:
        t = per[0]
        feat, thr = np.asarray(t["feature"]), np.asarray(t["threshold"])
        left, right = np.asarray(t["left"]), np.asarray(t["right"])
        leaf, val = np.asarray(t["leaf"]).astype(bool), np.asarray(t["value"])
        node = np.zeros(len(X), int)
        act = ~leaf[node]
        while act.any():
            i = np.where(act)[0]
            go = Xd[i, feat[node[i]]] <= thr[node[i]]
            node[i] = np.where(go, left[node[i]], right[node[i]])
            act = ~leaf[node]
        raw += val[node]
    s = 1 / (1 + np.exp(-raw))
    plr = p[:, 1] + p[:, 3]
    out = p.copy()
    out[:, 1] = plr * (1 - s)
    out[:, 3] = plr * s
    return out


def build_tflite(model):
    import tensorflow as tf
    from feature_model import tree_arrays

    F1, TH1, L1, R1, V1, cls1, d1 = tree_arrays(model["m1"])
    m2 = dict(model["m2"])
    F2, TH2, L2, R2, V2, _, d2 = tree_arrays({"trees": m2["trees"]})
    T1, T2 = F1.shape[0], F2.shape[0]
    rows1, rows2 = np.arange(T1, dtype=np.int32), np.arange(T2, dtype=np.int32)
    base1 = np.asarray(model["m1"]["baseline"], np.float32)
    base2 = np.float32(np.asarray(m2["baseline"]).ravel()[0])
    onehot = np.eye(N_CLASSES, dtype=np.float32)[cls1]

    def walk(x, F, TH, L, R, rows, depth):
        node = tf.zeros((F.shape[0],), tf.int32)
        for _ in range(depth):
            idx = tf.stack([rows, node], axis=1)
            go = tf.gather(x, tf.gather_nd(F, idx)) <= tf.gather_nd(TH, idx)
            node = tf.where(go, tf.gather_nd(L, idx), tf.gather_nd(R, idx))
        return node

    @tf.function(input_signature=[tf.TensorSpec((1, N_FEATURES7), tf.float32, name="features")])
    def predict(features):
        x = features[0]
        n1 = walk(x, F1, TH1, L1, R1, rows1, d1)
        lv1 = tf.gather_nd(V1, tf.stack([rows1, n1], axis=1))
        p = tf.nn.softmax(base1 + tf.reduce_sum(onehot * lv1[:, None], axis=0))
        n2 = walk(x, F2, TH2, L2, R2, rows2, d2)
        s = tf.sigmoid(base2 + tf.reduce_sum(tf.gather_nd(V2, tf.stack([rows2, n2], axis=1))))
        plr = p[1] + p[3]
        out = tf.stack([p[0], plr * (1 - s), p[2], plr * s])
        return {"probs": out[None, :]}

    conv = tf.lite.TFLiteConverter.from_concrete_functions([predict.get_concrete_function()], predict)
    return conv.convert(), max(d1, d2)


def tflite_predict(tfl, X):
    import tensorflow as tf
    it = tf.lite.Interpreter(model_content=tfl)
    it.allocate_tensors()
    i_in, i_out = it.get_input_details()[0]["index"], it.get_output_details()[0]["index"]
    out = np.zeros((len(X), N_CLASSES), np.float32)
    for k in range(len(X)):
        it.set_tensor(i_in, X[k:k + 1].astype(np.float32))
        it.invoke()
        out[k] = it.get_tensor(i_out)[0]
    return out


def build(a):
    import gc

    import postprocess as pp
    from preprocess import BID_SUBJECTS
    from sklearn.ensemble import HistGradientBoostingClassifier as H
    from sklearn.metrics import accuracy_score, cohen_kappa_score, f1_score

    subs, hold = training_subjects(a.holdout)
    rows = [load_subject(d, s)[:2] for d, s in subs]
    X = np.concatenate([x for x, _ in rows])
    y = np.concatenate([b for _, b in rows])
    del rows
    gc.collect()
    print(f"학습 {X.shape} ({len(subs)}명)", flush=True)
    m1 = H(max_iter=300, max_leaf_nodes=63, class_weight="balanced", random_state=0, max_bins=63).fit(X, y)
    lr = (y == 1) | (y == 3)
    m2 = H(max_iter=400, max_leaf_nodes=63, class_weight="balanced", random_state=0, max_bins=63,
           learning_rate=0.05).fit(X[lr], (y[lr] == 3).astype(int))
    del X
    gc.collect()
    model = {"m1": export_model(m1), "m2": export_model(m2)}
    model["m1"]["n_features"] = model["m2"]["n_features"] = N_FEATURES7

    A = np.load(a.transition)
    TP = np.load(a.time_prior)
    yt, yp = [], []
    for sid in hold["holdout"]:
        x, yy, tf_, nb = load_subject(BID_SUBJECTS, sid)
        p = predict_json(model, x)
        yp.append(np.concatenate([pp.decode_full(p[s:e], A, time_features=tf_[s:e], time_prior=TP,
                                                 time_prior_strength=0.5)[1]["final"][:e - s] for s, e in nb]))
        yt.append(yy)
    yt, yp = np.concatenate(yt), np.concatenate(yp)
    f = f1_score(yt, yp, average=None, labels=[0, 1, 2, 3])
    mf = float(f.mean())
    print(f"[홀드아웃] acc {accuracy_score(yt, yp):.3f} macroF1 {mf:.3f} κ {cohen_kappa_score(yt, yp):.3f} "
          + " ".join(f"{v:.3f}" for v in f), flush=True)

    tfl, depth = build_tflite(model)
    x, *_ = load_subject(BID_SUBJECTS, hold["holdout"][0])
    p_ref, p_tfl = predict_json(model, x), tflite_predict(tfl, x)
    agree = float((p_ref.argmax(1) == p_tfl.argmax(1)).mean())
    print(f"TFLite 검증({hold['holdout'][0]}, {len(x)} 에포크): 최대 확률차 {np.abs(p_ref - p_tfl).max():.2e}, "
          f"argmax 일치 {agree:.4%}", flush=True)
    if agree < 0.995:
        raise SystemExit("TFLite 가 JSON 모델과 너무 다르다 — 저장하지 않는다")
    out = Path(a.out_dir)
    out.mkdir(parents=True, exist_ok=True)
    (out / "sleep_model.tflite").write_bytes(tfl)
    meta = {"contract_version": CONTRACT, "model_type": "night_feature_gbdt_bcg_rl",
            "inputs": [{"name": "features", "shape": [1, N_FEATURES7], "dtype": "float32"}],
            "outputs": [{"name": "probs", "shape": [1, N_CLASSES]}],
            "class_names": ["Wake", "Light", "Deep", "REM"],
            "feature_spec": {"scalar_idx": list(FM_SCALAR_IDX), "breath_cols": 6, "hr_cols": 6,
                             "hr_source": "bcg_device (night, pow2 hilbert) + hr_scalars_from_c",
                             "night_robust_z": True, "windows": list(FM_WINDOWS),
                             "order": "x=[scalars|breath|hr], base=[x|z], base|trail..|lead.."},
            "specialist": "REM/Light redistribution inside graph",
            "tree_depth": depth, "n_train_subjects": len(subs),
            "transition_matrix": A.tolist(),
            "eval_bid_holdout_macro_f1": round(mf, 3)}
    (out / "sleep_model.meta.json").write_text(json.dumps(meta, indent=1), encoding="utf-8")
    (out / "model7.json").write_text(json.dumps(model), encoding="utf-8")
    print(f"저장: {out / 'sleep_model.tflite'} ({len(tfl) / 1e6:.2f}MB, 깊이 {depth}) + meta + model7.json", flush=True)


# ── Kotlin fixture ───────────────────────────────────────────────────────────

def synth_accel(n_ep):
    """결정적 합성 가속도(g, 50Hz, (n_ep,1500,3)) — Kotlin 테스트가 같은 식으로 만든다.
    중력 + 호흡(0.25Hz) + 심박(68bpm, 박동마다 10Hz 감쇠 진동, 심박 천천히 흔들림)."""
    n = n_ep * 1500
    t = np.arange(n) / 50.0
    hr_hz = 68 / 60 + 0.05 * np.sin(2 * np.pi * t / 90.0)
    phase = np.cumsum(hr_hz) / 50.0
    frac = phase - np.floor(phase)
    beat = np.exp(-frac / 0.04) * np.sin(2 * np.pi * 10.0 * frac / hr_hz)
    breath = np.sin(2 * np.pi * 0.25 * t)
    ax = 0.02 + 0.004 * breath + 0.0015 * beat
    ay = -0.05 + 0.002 * breath + 0.0010 * beat * np.cos(0.3 * t)
    az = 0.998 + 0.003 * breath + 0.0020 * beat
    return np.stack([ax, ay, az], axis=1).astype(np.float32).reshape(n_ep, 1500, 3)


def fixture():
    from cardioresp import hr_scalars_from_c
    from sklearn.ensemble import HistGradientBoostingClassifier as H

    T = 40
    X = synth_accel(T)
    C = bcg_device.bcg_night(X)
    CH = hr_scalars_from_c(C)
    # 피처(336) — 스칼라·호흡은 기존 fixture 식, 심박은 위 CH
    t = np.arange(T)[:, None]
    scal = np.sin(0.07 * t + np.arange(19)[None, :]) * (1 + np.arange(19)[None, :] / 10)
    br = 0.5 + 0.4 * np.cos(0.05 * t + 2 * np.arange(6)[None, :])
    F = night_features7(scal, br, CH)
    yy = (np.arange(T) // 10) % 4
    m1 = H(max_iter=3, max_leaf_nodes=4, random_state=0, max_bins=63).fit(F, yy)
    lr = (yy == 1) | (yy == 3)
    m2 = H(max_iter=3, max_leaf_nodes=4, random_state=0, max_bins=63).fit(F[lr], (yy[lr] == 3).astype(int))
    model = {"m1": export_model(m1), "m2": export_model(m2)}
    P = predict_json(model, F)

    def rows(a, idx):
        return ",\n".join("        doubleArrayOf(" + ", ".join(repr(float(v)) for v in a[i]) + ")" for i in idx)

    allep = range(T)
    chk = (0, 13, 27, 39)
    path = REPO / "shared/src/commonTest/kotlin/com/soundsleeper/app/util/BcgFixture.kt"
    path.write_text(
        "package com.soundsleeper.app.util\n\n"
        "// 생성: python ml/script/feature_model7.py fixture — 손으로 고치지 않는다.\n"
        "// 입력 가속도는 BcgParityTest.synthAccel 이 파이썬 synth_accel 과 같은 식으로 만든다.\n"
        "object BcgFixture {\n"
        f"    const val T = {T}\n"
        "    /** bcg_device.bcg_night → (T,4) [hr, quality, rmssd, hr_rel] */\n"
        "    val EXPECTED_C = arrayOf(\n" + rows(C, allep) + ",\n    )\n"
        "    /** hr_scalars_from_c → (T,6) [dbpm, var5, rel, var15, rmssd, available] */\n"
        "    val EXPECTED_CH = arrayOf(\n" + rows(CH, allep) + ",\n    )\n"
        "    /** 336 피처 일부 에포크 대조 */\n"
        "    val CHECK_EPOCHS = intArrayOf(" + ", ".join(map(str, chk)) + ")\n"
        "    val EXPECTED_FEATURES = arrayOf(\n" + rows(F, chk) + ",\n    )\n"
        f"    const val MODEL_JSON = {json.dumps(json.dumps(model))}\n"
        "    /** 판별기 재분배 확률(모든 에포크) */\n"
        "    val EXPECTED_PROBS = arrayOf(\n" + rows(P, allep) + ",\n    )\n"
        "}\n", encoding="utf-8")
    print(f"fixture → {path}  hr 범위 {C[:, 0].min():.1f}~{C[:, 0].max():.1f}, 품질 평균 {C[:, 1].mean():.3f}, "
          f"가용 {int(CH[:, 5].sum())}/{T}")


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = ap.add_subparsers(dest="cmd", required=True)
    b = sub.add_parser("build")
    b.add_argument("--holdout", required=True)
    b.add_argument("--out-dir", required=True)
    b.add_argument("--transition", required=True)
    b.add_argument("--time-prior", required=True)
    sub.add_parser("fixture")
    a = ap.parse_args()
    if a.cmd == "build":
        build(a)
    else:
        fixture()


if __name__ == "__main__":
    main()
