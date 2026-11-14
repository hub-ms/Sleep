# -*- coding: utf-8 -*-
"""리포트 화면은 에포크 단위 정확도가 아니라 **밤 전체 합산 비율**(Wake/Light/Deep/REM %)만
보여준다. 지금 배포된 클래스 바이어스(`DEFAULT_CLASS_BIAS`)는 `postprocess.tune_class_bias`가
**에포크별 최소 클래스 F1**을 목적함수로 찾은 값이라, 합산 비율까지 맞는다는 보장이 없다 —
실제로 디코딩 설정에 따라 Deep을 3배 과다예측하는 경우를 오늘 봤다.

이 스크립트는 **같은 탐색 절차**(검증 피험자, 좌표상승)를 쓰되 목적함수만 바꾼다:
"풀링한 전체 분/비율 오차(절대 백분율포인트 평균)"를 최소화하는 바이어스를 찾는다.
postprocess.py는 수정하지 않는다 — 그 함수들을 그대로 가져다 쓰는 독립 스크립트다.

⚠️ 2026-11-12 수정: 원래는 실제 배포 체크포인트(20261102_200529_deploy_fold0of1)로
돌리려 했으나, 그 체크포인트는 scalar_input이 15열(구버전 아키텍처)이라 지금
preprocess.py(18열)와 안 맞아 추론 자체가 안 된다 — 번들된 .tflite도 같은 15열이라
**지금 앱 코드(18열)와 어긋나는 상태**(별도 버그로 보고됨). 그래서 현재 아키텍처와
호환되는 오늘자 fold2(20261112_052210_hr15_fold2of5, 개별 macro F1 0.4073으로 4개 중
최고)로 대신한다 — 이 결과는 fold2를 .tflite로 변환할 때 그대로 반영 가능하고, 변환하면
스칼라 불일치 버그도 같이 고쳐진다.
"""
import json
from pathlib import Path

import numpy as np
import tensorflow as tf

import model as model_module
import postprocess as pp
from preprocess import norm_stats_path, CLASS_NAMES

BASE_DIR = Path(__file__).resolve().parent.parent
OUTPUT_DIR = BASE_DIR / "output"
DATA_DIR = BASE_DIR / "data"

RUN_NAME = "20261112_052210_hr15_fold2of5"
CONTEXT_LEN = 20
DROP_HR = True

CURRENT_APP_BIAS = np.array([1.0, 0.0, 0.25, 0.75], dtype=np.float64)


def load_holdout_split():
    doc = json.loads((OUTPUT_DIR / "bidsleep_holdout.json").read_text(encoding="utf-8"))
    return doc["holdout"], doc["val"]


def pooled_aggregate_pct_error(y_true_list, y_pred_list):
    """여러 피험자를 **풀링**(합)해서 클래스별 전체 비율(%) 오차를 잰다.
    리포트가 피험자(=하룻밤) 하나를 보여주므로, 진짜로 원하는 건 피험자별 오차의 평균이지만
    검증 피험자가 5명뿐이라 풀링이 더 안정적이다 — 둘 다 계산해서 같이 보여준다.
    """
    y_true = np.concatenate(y_true_list)
    y_pred = np.concatenate(y_pred_list)
    true_counts = np.bincount(y_true, minlength=4).astype(np.float64)
    pred_counts = np.bincount(y_pred, minlength=4).astype(np.float64)
    true_pct = true_counts / true_counts.sum() * 100
    pred_pct = pred_counts / pred_counts.sum() * 100
    return float(np.abs(true_pct - pred_pct).mean()), true_pct, pred_pct


def per_subject_aggregate_pct_error(y_true_list, y_pred_list):
    errs = []
    for y_true, y_pred in zip(y_true_list, y_pred_list):
        true_counts = np.bincount(y_true, minlength=4).astype(np.float64)
        pred_counts = np.bincount(y_pred, minlength=4).astype(np.float64)
        true_pct = true_counts / max(true_counts.sum(), 1) * 100
        pred_pct = pred_counts / max(pred_counts.sum(), 1) * 100
        errs.append(np.abs(true_pct - pred_pct).mean())
    return float(np.mean(errs))


def main():
    test_ids, val_ids = load_holdout_split()
    subjects_dir = DATA_DIR / "bidsleep" / "subjects"
    run_dir = OUTPUT_DIR / RUN_NAME

    cfg = json.loads((run_dir / "config.json").read_text(encoding="utf-8"))
    stats_source = cfg.get("norm_stats_source")
    stats_path = norm_stats_path(stats_source) if stats_source else pp.LEGACY_ACCEL_NORM_STATS_PATH
    stats = np.load(stats_path, allow_pickle=True).item()
    transition = np.load(run_dir / "transition_matrix.npy")
    time_prior_path = run_dir / "time_prior.npy"
    time_prior = np.load(time_prior_path) if time_prior_path.exists() else None

    infer_model = tf.keras.models.load_model(
        run_dir / "infer_model.keras", compile=False,
        custom_objects={"TransitionCRF": model_module.TransitionCRF},
    )

    print(f"모델: {RUN_NAME}  테스트 {len(test_ids)}명 / 검증 {len(val_ids)}명")

    val_packs = pp.collect_nights(infer_model, subjects_dir, val_ids, stats, CONTEXT_LEN,
                                  canonicalize=True, drop_hr=DROP_HR)
    test_packs = pp.collect_nights(infer_model, subjects_dir, test_ids, stats, CONTEXT_LEN,
                                   canonicalize=True, drop_hr=DROP_HR)

    decode_kwargs = dict(
        transition_matrix=transition, time_prior=time_prior,
        time_prior_strength=0.5, use_viterbi=True,
    )

    def decode_all(packs, bias):
        y_true_list, y_pred_list = [], []
        for sid, y, probs, tf_feat in packs:
            _, stages = pp.decode_full(probs, class_bias=bias, time_features=tf_feat, **decode_kwargs)
            y_true_list.append(y)
            y_pred_list.append(stages["final"][:len(y)])
        return y_true_list, y_pred_list

    # ── 좌표상승: 검증셋 풀링 집계 오차를 최소화하는 바이어스 탐색 ──
    grid = np.arange(-1.5, 1.51, 0.25)
    pinned = 1  # Light 고정(평행이동 불변성 제거) — tune_class_bias와 같은 관례
    best = np.zeros(4, dtype=np.float64)

    def score(bias):
        y_t, y_p = decode_all(val_packs, bias)
        err, _, _ = pooled_aggregate_pct_error(y_t, y_p)
        return -err  # 점수는 높을수록 좋게(오차의 음수)

    cur = score(best)
    print(f"\n탐색 시작 — 검증 풀링 집계 오차(초기, bias=0) {-cur:.2f}%p")
    for p in range(4):
        improved = False
        for c in range(4):
            if c == pinned:
                continue
            for g in grid:
                if abs(g - best[c]) < 1e-9:
                    continue
                trial = best.copy()
                trial[c] = float(g)
                s = score(trial)
                if s > cur + 1e-9:
                    cur, best, improved = s, trial, True
        print(f"  pass {p + 1}: 집계 오차 {-cur:.2f}%p  bias "
              + " ".join(f"{n}={b:+.2f}" for n, b in zip(CLASS_NAMES, best)))
        if not improved:
            break

    print(f"\n찾은 바이어스: " + " ".join(f"{n}={b:+.2f}" for n, b in zip(CLASS_NAMES, best)))

    # ── 테스트셋에서 세 가지 바이어스 비교 ──
    for label, bias in [
        ("현재 앱 바이어스(min_f1 최적화)", CURRENT_APP_BIAS),
        ("바이어스 0(순정)", np.zeros(4)),
        ("새 바이어스(집계오차 최적화)", best),
    ]:
        y_t, y_p = decode_all(test_packs, bias)
        pooled_err, true_pct, pred_pct = pooled_aggregate_pct_error(y_t, y_p)
        per_subj_err = per_subject_aggregate_pct_error(y_t, y_p)
        macro_f1 = pp.compute_metrics(np.concatenate(y_t), np.concatenate(y_p))["macro_f1"]
        print(f"\n[{label}]  bias=" + " ".join(f"{b:+.2f}" for b in bias))
        print(f"  풀링 집계 오차: {pooled_err:.2f}%p / 피험자별 평균 오차: {per_subj_err:.2f}%p "
              f"/ macro F1(참고용): {macro_f1:.4f}")
        print(f"  진짜 비율: " + " ".join(f"{n}={v:.1f}%" for n, v in zip(CLASS_NAMES, true_pct)))
        print(f"  예측 비율: " + " ".join(f"{n}={v:.1f}%" for n, v in zip(CLASS_NAMES, pred_pct)))


if __name__ == "__main__":
    main()
