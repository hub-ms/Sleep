"""밤 단위 피처 모델(GBDT) — 밤이 끝난 뒤 **최종 수면도**를 낸다.

왜 딥모델이 아닌가(실측 2026-11-26, bidsleep 홀드아웃·누수 없음·심박 없음):
  딥모델(v9) final 0.502, + 스태커 0.569 인데, 같은 정보(스칼라·가속도 호흡)를 **밤 전체 문맥**으로 본
  GBDT 는 0.661 이었다(ml/experiments/feature_model_gate.py). 차이의 원천은 두 가지다:
    - 밤 단위 정규화(robust-z): 사람·기기마다 다른 기준 활동량을 지운다(+0.015).
    - 미래 문맥(leading 평균): 최종 수면도는 밤이 끝난 뒤 확정하므로 앞뒤를 다 볼 수 있다(+0.02).
  실시간 표시는 여전히 딥모델 + 스태커(trailing 만)가 맡는다.

피처(에포크마다, 순서 고정 — Kotlin `SleepFeatureModel` 과 같아야 한다):
  x = [스칼라 원값 nohr 12열 | 가속도 호흡 6열]                    18열
  z = (x − 밤 중앙값) / (밤 IQR + 1e-6)                             18열
  base = [x | z]                                                    36열
  out  = [base | trail11 | trail41 | trail121 | lead11 | lead41 | lead121](base)   252열
  trail w = 현재 포함 과거 w 에포크 평균, lead w = 현재 포함 미래 w 에포크 평균(밤 끝에선 있는 만큼).
  percentile 은 numpy 기본(linear 보간)이다.

사용:
  python feature_model.py fit --holdout <bidsleep_holdout.json> --out <model.json>
  python feature_model.py fixture       # Kotlin 대조 fixture
"""
import argparse
import json
from pathlib import Path

import numpy as np

from preprocess import SCALAR_NAMES
from stacker import trailing_mean

FM_SCALAR_IDX = tuple(i for i, n in enumerate(SCALAR_NAMES)
                      if not n.startswith("hr_") and n != "breath_regularity")
FM_WINDOWS = (11, 41, 121)
N_BASE = len(FM_SCALAR_IDX) + 6
N_FM_FEATURES = 2 * N_BASE * (1 + 2 * len(FM_WINDOWS))
N_CLASSES = 4


def leading_mean(x, w):
    return trailing_mean(np.asarray(x)[::-1], w)[::-1]


def night_features(scalars, breath):
    """scalars (T,19) 원값, breath (T,6) → (T, N_FM_FEATURES=252) float64. 밤 전체를 본다."""
    s = np.nan_to_num(np.asarray(scalars, dtype=np.float64))[:, list(FM_SCALAR_IDX)]
    b = np.nan_to_num(np.asarray(breath, dtype=np.float64))
    n = min(len(s), len(b))
    x = np.hstack([s[:n], b[:n]])
    iqr = np.percentile(x, 75, axis=0) - np.percentile(x, 25, axis=0)
    z = (x - np.median(x, axis=0)) / (iqr + 1e-6)
    base = np.hstack([x, z])
    out = np.hstack([base] + [trailing_mean(base, w) for w in FM_WINDOWS]
                    + [leading_mean(base, w) for w in FM_WINDOWS])
    assert out.shape[1] == N_FM_FEATURES
    return out


def export_model(m):
    """sklearn HistGradientBoostingClassifier → JSON dict(트리 배열). NaN 피처는 쓰지 않는다(전처리에서 0)."""
    trees = []
    for it in m._predictors:
        per_class = []
        for p in it:
            nd = p.nodes
            per_class.append({"feature": nd["feature_idx"].astype(int).tolist(),
                              "threshold": nd["num_threshold"].astype(float).tolist(),
                              "left": nd["left"].astype(int).tolist(),
                              "right": nd["right"].astype(int).tolist(),
                              "leaf": nd["is_leaf"].astype(int).tolist(),
                              "value": nd["value"].astype(float).tolist()})
        trees.append(per_class)
    return {"n_features": N_FM_FEATURES, "windows": list(FM_WINDOWS),
            "scalar_idx": list(FM_SCALAR_IDX), "n_classes": N_CLASSES,
            "baseline": np.asarray(m._baseline_prediction).ravel().astype(float).tolist(),
            "trees": trees}


def predict_proba_json(model, X):
    """export_model JSON 으로 확률을 낸다 — sklearn 없이(Kotlin 과 같은 절차)."""
    X = np.asarray(X, dtype=np.float64)
    raw = np.tile(np.asarray(model["baseline"]), (len(X), 1))
    for per_class in model["trees"]:
        for c, t in enumerate(per_class):
            feat, thr = np.asarray(t["feature"]), np.asarray(t["threshold"])
            left, right = np.asarray(t["left"]), np.asarray(t["right"])
            leaf, val = np.asarray(t["leaf"]).astype(bool), np.asarray(t["value"])
            node = np.zeros(len(X), dtype=int)
            active = ~leaf[node]
            while active.any():
                i = np.where(active)[0]
                go_left = X[i, feat[node[i]]] <= thr[node[i]]
                node[i] = np.where(go_left, left[node[i]], right[node[i]])
                active = ~leaf[node]
            raw[:, c] += val[node]
    raw -= raw.max(axis=1, keepdims=True)
    e = np.exp(raw)
    return e / e.sum(axis=1, keepdims=True)


FM_CONTRACT_VERSION = 6   # 5 = 딥모델 3입력(raw/scalar/breath), 6 = 피처 모델 1입력(features 252)


def tree_arrays(model):
    """트리들을 (n_trees, max_nodes) 패딩 배열로 편다. 리프는 자기 자신을 가리키게 해
    고정 횟수 반복(max_depth)으로 트리 탐색을 끝낼 수 있게 한다 — TFLite 그래프에 루프·분기 없이 들어간다."""
    flat = [(c, t) for per_class in model["trees"] for c, t in enumerate(per_class)]
    n_nodes = max(len(t["feature"]) for _, t in flat)
    T = len(flat)
    F = np.zeros((T, n_nodes), np.int32)
    TH = np.full((T, n_nodes), np.inf, np.float32)
    L = np.tile(np.arange(n_nodes, dtype=np.int32), (T, 1))
    R = L.copy()
    V = np.zeros((T, n_nodes), np.float32)
    cls = np.zeros(T, np.int32)
    depth = 0
    for k, (c, t) in enumerate(flat):
        n = len(t["feature"])
        leaf = np.asarray(t["leaf"]).astype(bool)
        F[k, :n] = np.where(leaf, 0, t["feature"])
        TH[k, :n] = np.where(leaf, np.inf, t["threshold"])
        L[k, :n] = np.where(leaf, np.arange(n), t["left"])
        R[k, :n] = np.where(leaf, np.arange(n), t["right"])
        V[k, :n] = t["value"]
        cls[k] = c
        # 깊이: 루트에서 BFS
        d = {0: 0}
        stack = [0]
        while stack:
            i = stack.pop()
            if not leaf[i]:
                for j in (t["left"][i], t["right"][i]):
                    d[j] = d[i] + 1
                    stack.append(j)
        depth = max(depth, max(d.values()))
    return F, TH, L, R, V, cls, depth


def build_tflite(model):
    """피처 모델 JSON → TFLite 바이트. 입력 features (1, N_FM_FEATURES) float32, 출력 probs (1, 4).

    float32 로 비교한다 — 임계값도 float32 로 잘라 두므로 앱이 float32 피처를 넣어도 같은 가지를 탄다
    (경계에 정확히 걸린 값만 float64 판정과 다를 수 있고, 그 영향은 verify 에서 잰다).
    """
    import tensorflow as tf

    F, TH, L, R, V, cls, depth = tree_arrays(model)
    T = F.shape[0]
    rows = np.arange(T, dtype=np.int32)
    base = np.asarray(model["baseline"], np.float32)
    onehot = np.eye(N_CLASSES, dtype=np.float32)[cls]          # (T, 4)

    @tf.function(input_signature=[tf.TensorSpec((1, N_FM_FEATURES), tf.float32, name="features")])
    def predict(features):
        x = features[0]
        node = tf.zeros((T,), tf.int32)
        for _ in range(depth):
            idx = tf.stack([rows, node], axis=1)
            f = tf.gather_nd(F, idx)
            go_left = tf.gather(x, f) <= tf.gather_nd(TH, idx)
            node = tf.where(go_left, tf.gather_nd(L, idx), tf.gather_nd(R, idx))
        leaf_val = tf.gather_nd(V, tf.stack([rows, node], axis=1))   # (T,)
        raw = base + tf.reduce_sum(onehot * leaf_val[:, None], axis=0)
        return {"probs": tf.nn.softmax(raw)[None, :]}

    conv = tf.lite.TFLiteConverter.from_concrete_functions([predict.get_concrete_function()], predict)
    return conv.convert(), depth


def tflite_predict(tfl_bytes, X):
    import tensorflow as tf

    it = tf.lite.Interpreter(model_content=tfl_bytes)
    it.allocate_tensors()
    i_in = it.get_input_details()[0]["index"]
    i_out = it.get_output_details()[0]["index"]
    out = np.zeros((len(X), N_CLASSES), np.float32)
    for k in range(len(X)):
        it.set_tensor(i_in, X[k:k + 1].astype(np.float32))
        it.invoke()
        out[k] = it.get_tensor(i_out)[0]
    return out


def load_night(d, sid):
    S = np.load(d / f"S_{sid}.npy")
    bf = d / f"B_{sid}.npy"
    B = np.load(bf) if bf.exists() else np.zeros((len(S), 6), dtype=np.float32)
    X = night_features(S, B)
    return X.astype(np.float32), np.load(d / f"y_{sid}.npy")[: len(X)]


def training_subjects(holdout_json):
    """sleep_accel 전체 + newcastle·bidsleep 중 bidsleep_holdout.json 의 holdout·val 제외."""
    from preprocess import BID_SUBJECTS, NEWCASTLE_SUBJECTS, SA_SUBJECTS
    from train import list_subjects

    hold = json.loads(Path(holdout_json).read_text(encoding="utf-8"))
    reserved = set(hold["holdout"]) | set(hold["val"])
    out = [(SA_SUBJECTS, s) for s in list_subjects(SA_SUBJECTS)]
    for d in (NEWCASTLE_SUBJECTS, BID_SUBJECTS):
        out += [(d, s) for s in list_subjects(d) if s not in reserved]
    return out, hold


def fit(holdout_json, **gbdt_kw):
    from sklearn.ensemble import HistGradientBoostingClassifier

    subs, _ = training_subjects(holdout_json)
    rows = [load_night(d, s) for d, s in subs]
    X = np.concatenate([x for x, _ in rows])
    y = np.concatenate([y for _, y in rows])
    del rows
    kw = dict(max_iter=300, class_weight="balanced", random_state=0, max_bins=63)
    kw.update(gbdt_kw)
    m = HistGradientBoostingClassifier(**kw).fit(X, y)
    return m, len(subs), len(y)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = ap.add_subparsers(dest="cmd", required=True)
    f = sub.add_parser("fit")
    f.add_argument("--holdout", required=True)
    f.add_argument("--out", required=True)
    f.add_argument("--learning-rate", type=float, default=0.1)
    f.add_argument("--max-iter", type=int, default=300)
    # 2026-11-26 게이트(bid val 6명): 기본 0.624 / max_leaf_nodes=63 → 0.636(채택) /
    # lr 0.05·600회 0.633 / l2 1.0 0.628. 차이가 표본오차 수준이라 모델 크기가 작은 쪽을 기본으로 둔다.
    f.add_argument("--max-leaf-nodes", type=int, default=63)
    e = sub.add_parser("evaluate", help="bid 홀드아웃(또는 --val) 평가")
    e.add_argument("--holdout", required=True)
    e.add_argument("--model", required=True)
    e.add_argument("--val", action="store_true")
    sub.add_parser("fixture")
    t = sub.add_parser("tflite", help="JSON → sleep_model.tflite + meta.json, 실제 밤으로 일치 검증")
    t.add_argument("--model", required=True)
    t.add_argument("--holdout", required=True, help="검증용 bid 홀드아웃 피험자 목록")
    t.add_argument("--out-dir", required=True)
    t.add_argument("--transition", required=True, help="디코더 전이행렬 .npy(meta 에 기록)")
    a = ap.parse_args()

    if a.cmd == "tflite":
        from preprocess import BID_SUBJECTS
        model = json.loads(Path(a.model).read_text(encoding="utf-8"))
        tfl, depth = build_tflite(model)
        hold = json.loads(Path(a.holdout).read_text(encoding="utf-8"))
        X, _ = load_night(BID_SUBJECTS, hold["holdout"][0])
        p_ref = predict_proba_json(model, X)
        p_tfl = tflite_predict(tfl, X)
        diff = float(np.abs(p_ref - p_tfl).max())
        agree = float((p_ref.argmax(1) == p_tfl.argmax(1)).mean())
        print(f"TFLite 검증({hold['holdout'][0]}, {len(X)} 에포크): 최대 확률차 {diff:.2e}, argmax 일치 {agree:.4%}")
        if agree < 0.995:
            raise SystemExit("TFLite 가 JSON 모델과 너무 다르다 — 저장하지 않는다")
        out = Path(a.out_dir)
        (out / "sleep_model.tflite").write_bytes(tfl)
        meta = {"contract_version": FM_CONTRACT_VERSION, "model_type": "night_feature_gbdt",
                "inputs": [{"name": "features", "shape": [1, N_FM_FEATURES], "dtype": "float32"}],
                "outputs": [{"name": "probs", "shape": [1, N_CLASSES]}],
                "class_names": ["Wake", "Light", "Deep", "REM"],
                "feature_spec": {"scalar_idx": list(FM_SCALAR_IDX), "breath_cols": 6,
                                 "night_robust_z": True, "windows": list(FM_WINDOWS),
                                 "order": "base|trail..|lead.., base=[x|z]"},
                "n_trees": len(model["trees"]) * N_CLASSES, "tree_depth": depth,
                "train": {k: model.get(k) for k in ("n_train_subjects", "n_train_epochs",
                                                    "learning_rate", "max_iter", "max_leaf_nodes")},
                "transition_matrix": np.load(a.transition).tolist(),
                "eval_bid_holdout_macro_f1": 0.676}
        (out / "sleep_model.meta.json").write_text(json.dumps(meta, indent=1), encoding="utf-8")
        print(f"저장: {out / 'sleep_model.tflite'} ({len(tfl) / 1e6:.2f}MB, 트리 깊이 {depth}) + meta.json")
        return

    if a.cmd == "fit":
        m, n_sub, n_ep = fit(a.holdout, learning_rate=a.learning_rate, max_iter=a.max_iter,
                             max_leaf_nodes=a.max_leaf_nodes)
        doc = export_model(m)
        doc.update({"n_train_subjects": n_sub, "n_train_epochs": n_ep,
                    "learning_rate": a.learning_rate, "max_iter": a.max_iter,
                    "max_leaf_nodes": a.max_leaf_nodes})
        Path(a.out).write_text(json.dumps(doc), encoding="utf-8")
        print(f"피처 모델 저장: {a.out} (학습 {n_sub}명 / {n_ep} 에포크, 트리 {len(doc['trees'])}×{N_CLASSES})")
    elif a.cmd == "evaluate":
        from sklearn.metrics import f1_score

        from preprocess import BID_SUBJECTS
        model = json.loads(Path(a.model).read_text(encoding="utf-8"))
        hold = json.loads(Path(a.holdout).read_text(encoding="utf-8"))
        ids = [s for s in hold["val"] if s.startswith("BID_")] if a.val else hold["holdout"]
        yt, yp = [], []
        for sid in ids:
            X, y = load_night(BID_SUBJECTS, sid)
            yt.append(y)
            yp.append(predict_proba_json(model, X).argmax(1))
        f1 = f1_score(np.concatenate(yt), np.concatenate(yp), average=None, labels=[0, 1, 2, 3])
        print(f"{'bid val' if a.val else 'bid 홀드아웃'} {len(ids)}명 macro {f1.mean():.3f}  "
              + " ".join(f"{c} {v:.3f}" for c, v in zip(["Wake", "Light", "Deep", "REM"], f1)))
    else:
        write_fixture()


def write_fixture():
    """작은 합성 모델 + 합성 밤으로 피처·확률을 박제한다 — Kotlin SleepFeatureModel 대조용.

    JVM 64KB 메서드 제한 때문에 입력은 식으로 다시 만들 수 있게 결정적으로 정의한다:
      scalars[t][j] = sin(0.07·t + j) · (1 + j/10),  breath[t][k] = 0.5 + 0.4·cos(0.05·t + 2k)
    """
    from sklearn.ensemble import HistGradientBoostingClassifier

    repo = Path(__file__).resolve().parents[2]
    T = 160
    t = np.arange(T)[:, None]
    scal = np.sin(0.07 * t + np.arange(19)[None, :]) * (1 + np.arange(19)[None, :] / 10)
    br = 0.5 + 0.4 * np.cos(0.05 * t + 2 * np.arange(6)[None, :])
    X = night_features(scal, br)
    y = (np.arange(T) // 40) % 4
    m = HistGradientBoostingClassifier(max_iter=4, max_leaf_nodes=6, random_state=0, max_bins=63).fit(X, y)
    model = export_model(m)
    p_json = predict_proba_json(model, X)
    assert np.abs(p_json - m.predict_proba(X)).max() < 1e-9, "export 가 sklearn 과 다르다"
    (repo / "shared/src/commonTest/kotlin/com/soundsleeper/app/util/FeatureModelFixture.kt").write_text(
        "package com.soundsleeper.app.util\n\n"
        "// 생성: python ml/script/feature_model.py fixture — 손으로 고치지 않는다.\n"
        "object FeatureModelFixture {\n"
        f"    const val T = {T}\n"
        f"    const val MODEL_JSON = {json.dumps(json.dumps(model))}\n"
        "    /** 에포크 0, 40, 80, 120, 159 의 피처(252열) 일부 대조. */\n"
        "    val CHECK_EPOCHS = intArrayOf(0, 40, 80, 120, 159)\n"
        "    val EXPECTED_FEATURES = arrayOf(\n"
        + ",\n".join("        doubleArrayOf(" + ", ".join(repr(float(v)) for v in X[e]) + ")"
                     for e in (0, 40, 80, 120, 159))
        + ",\n    )\n"
        "    val EXPECTED_PROBS = arrayOf(\n"
        + ",\n".join("        doubleArrayOf(" + ", ".join(repr(float(v)) for v in p_json[e]) + ")"
                     for e in (0, 40, 80, 120, 159))
        + ",\n    )\n"
        "}\n", encoding="utf-8")
    print("fixture 생성 + sklearn 일치 확인(1e-9)")


if __name__ == "__main__":
    main()
