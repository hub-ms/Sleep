# -*- coding: utf-8 -*-
"""4-fold(fold0/2/3/4, hr15 태그) 체크포인트의 사후확률을 평균(앙상블)해서, 재학습 없이
단일 모델 대비 macro F1 이 오르는지 실측한다.

배경: 2026-11-12 재학습(cotrain + 4-fold finetune)에서 개별 fold의 bidsleep 홀드아웃
macro F1 평균이 0.4024±0.038 로, 기존 배포 모델(0.4148)과 통계적으로 구분 안 됐다.
여기서는 **같은 입력·같은 체크포인트들**로 모델을 더 학습하지 않고, 4개 모델의 소프트맥스
확률을 평균만 내서 분산을 줄이면(앙상블의 표준적 효과) macro F1 이 오르는지 본다 —
공짜로 시도해볼 수 있는 마지막 레버다.

postprocess.py 는 수정하지 않는다(원래 요청대로 ml 스크립트는 그대로 둔다). 이 파일은
postprocess.py 의 함수(collect_nights/decode_full/tune_class_bias/compute_metrics)를
그대로 가져다 쓰는 **독립 스크립트**다.

사용법:
    python ensemble_eval.py
"""
import argparse
import json
from pathlib import Path

import numpy as np
import tensorflow as tf

import model as model_module
import postprocess as pp
from preprocess import norm_stats_path

BASE_DIR = Path(__file__).resolve().parent.parent
OUTPUT_DIR = BASE_DIR / "output"
DATA_DIR = BASE_DIR / "data"

# ⚠️ 예전에는 run 이름 4개가 여기 하드코딩돼 있어 **매번 손으로 고쳐야** 했고,
# 그래서 실제로 한 번도 돌지 않았다(레포 전수 검색 결과 호출처 0건). 인자로 받는다.
def parse_args():
    ap = argparse.ArgumentParser(
        description="fold 모델들을 사후확률 평균으로 앙상블해 bidsleep 홀드아웃에서 평가한다")
    ap.add_argument("--pattern", default="*hr15*",
                    help="output/ 아래에서 고를 run 디렉터리 glob. "
                         "infer_model.keras 가 있는 것만 쓴다")
    ap.add_argument("--runs", nargs="*", default=None,
                    help="run 디렉터리 이름을 직접 나열한다(--pattern 보다 우선)")
    ap.add_argument("--context", type=int, default=20,
                    help="창 길이. run 의 config.json 과 같아야 한다")
    ap.add_argument("--with-hr", action="store_true",
                    help="심박을 켜고 평가한다. 기본은 끔 — 폰에는 심박 소스가 없다")
    return ap.parse_args()


def resolve_runs(args):
    if args.runs:
        names = list(args.runs)
    else:
        names = [d.name for d in sorted(OUTPUT_DIR.glob(args.pattern))
                 if (d / "infer_model.keras").exists()]
    if len(names) < 2:
        raise SystemExit(
            f"앙상블하려면 run 이 2개 이상 필요합니다 — 찾은 것 {len(names)}개 "
            f"(패턴 {args.pattern!r}). --runs 로 직접 지정하거나 ⑥셀을 먼저 돌리세요.")
    missing = [n for n in names if not (OUTPUT_DIR / n / "infer_model.keras").exists()]
    if missing:
        raise SystemExit("infer_model.keras 가 없는 run: " + ", ".join(missing))
    print(f"앙상블 대상 {len(names)}개: {names}")
    return names


def load_holdout_split():
    holdout_path = OUTPUT_DIR / "bidsleep_holdout.json"
    doc = json.loads(holdout_path.read_text(encoding="utf-8"))
    return doc["holdout"], doc["val"]


def load_run(run_name):
    run_dir = OUTPUT_DIR / run_name
    model_path = run_dir / "infer_model.keras"
    infer_model = tf.keras.models.load_model(
        model_path, compile=False,
        custom_objects={"TransitionCRF": model_module.TransitionCRF},
    )
    cfg = json.loads((run_dir / "config.json").read_text(encoding="utf-8"))
    stats_source = cfg.get("norm_stats_source")
    stats_path = norm_stats_path(stats_source) if stats_source else pp.LEGACY_ACCEL_NORM_STATS_PATH
    stats = np.load(stats_path, allow_pickle=True).item()
    transition = np.load(run_dir / "transition_matrix.npy")
    time_prior_path = run_dir / "time_prior.npy"
    time_prior = np.load(time_prior_path) if time_prior_path.exists() else None
    return run_dir, infer_model, stats, transition, time_prior


def main():
    args = parse_args()
    RUN_NAMES = resolve_runs(args)
    CONTEXT_LEN = args.context
    DROP_HR = not args.with_hr
    test_ids, val_ids = load_holdout_split()
    subjects_dir = DATA_DIR / "bidsleep" / "subjects"
    print(f"테스트 {len(test_ids)}명 / 검증 {len(val_ids)}명 (bidsleep 홀드아웃, 심박 없음)")

    # ── 각 fold 모델로 테스트+검증 피험자의 사후확률을 모은다(모델당 추론 1회) ──
    per_run_test = {}   # run_name -> {sid: probs}
    per_run_val = {}
    y_true_by_sid = {}
    time_feat_by_sid = {}
    transitions = []
    time_priors = []

    for run_name in RUN_NAMES:
        print(f"\n--- {run_name} 로딩/추론 ---")
        run_dir, infer_model, stats, transition, time_prior = load_run(run_name)
        transitions.append(transition)
        if time_prior is not None:
            time_priors.append(time_prior)

        test_packs = pp.collect_nights(
            infer_model, subjects_dir, test_ids, stats, CONTEXT_LEN, canonicalize=True,
            drop_hr=DROP_HR)
        val_packs = pp.collect_nights(
            infer_model, subjects_dir, val_ids, stats, CONTEXT_LEN, canonicalize=True,
            drop_hr=DROP_HR)

        per_run_test[run_name] = {sid: probs for sid, _, probs, _ in test_packs}
        per_run_val[run_name] = {sid: probs for sid, _, probs, _ in val_packs}
        for sid, y, _, tf_feat in test_packs:
            y_true_by_sid[sid] = y
            time_feat_by_sid[sid] = tf_feat

    # 모든 fold가 공유할 디코딩 설정 — 4개 모델 transition/time_prior 를 평균해 하나로 쓴다.
    # (각자의 걸 쓰면 "앙상블 효과"와 "디코딩 설정 차이"가 뒤섞여 해석이 어려워진다.)
    shared_transition = np.mean(transitions, axis=0)
    shared_time_prior = np.mean(time_priors, axis=0) if time_priors else None
    decode_kwargs = dict(
        transition_matrix=shared_transition, time_prior=shared_time_prior,
        time_prior_strength=0.5, use_viterbi=True,
    )

    def decode_and_score(probs_by_sid, bias):
        y_true, y_pred = [], []
        for sid in test_ids:
            probs = probs_by_sid[sid]
            _, stages = pp.decode_full(
                probs, class_bias=bias, time_features=time_feat_by_sid[sid], **decode_kwargs)
            y_true.append(y_true_by_sid[sid])
            y_pred.append(stages["final"][:len(y_true_by_sid[sid])])
        y_true = np.concatenate(y_true)
        y_pred = np.concatenate(y_pred)
        return pp.compute_metrics(y_true, y_pred)

    print("\n" + "=" * 70)
    print("개별 fold 성능 (공유 디코딩 설정, class_bias=0, 바이어스 튜닝 없음)")
    print("=" * 70)
    zero_bias = np.zeros(4, dtype=np.float64)
    for run_name in RUN_NAMES:
        m = decode_and_score(per_run_test[run_name], zero_bias)
        print(f"  {run_name:40s} macroF1 {m['macro_f1']:.4f}  kappa {m['cohen_kappa']:+.4f}"
              + "  " + " ".join(f"{k}={v:.3f}" for k, v in m["per_class_f1"].items()))

    # ── 앙상블: 4개 모델의 확률을 단순 평균 ──
    ensemble_test = {
        sid: np.mean([per_run_test[r][sid] for r in RUN_NAMES], axis=0) for sid in test_ids
    }
    ensemble_val = {
        sid: np.mean([per_run_val[r][sid] for r in RUN_NAMES], axis=0) for sid in val_ids
    }

    print("\n" + "=" * 70)
    print("앙상블(4모델 확률 평균), class_bias=0, 바이어스 튜닝 없음")
    print("=" * 70)
    m_ens = decode_and_score(ensemble_test, zero_bias)
    print(f"  macroF1 {m_ens['macro_f1']:.4f}  kappa {m_ens['cohen_kappa']:+.4f}"
          + "  " + " ".join(f"{k}={v:.3f}" for k, v in m_ens["per_class_f1"].items()))

    # ── 검증 피험자로 클래스 바이어스까지 맞춘 뒤 비교(가장 공정한 비교) ──
    val_y_by_sid = {}
    for sid in val_ids:
        y = np.load(subjects_dir / f"y_{sid}.npy").astype(np.int32)
        val_y_by_sid[sid] = y[:len(ensemble_val[sid])]

    def tune_bias(val_probs_by_sid):
        packs = [(sid, val_y_by_sid[sid], val_probs_by_sid[sid], time_feat_by_sid.get(sid))
                 for sid in val_ids]
        # val 피험자의 time_feature 가 없으면(테스트셋에만 모아 뒀으므로) 0 벡터로 대체 —
        # time_prior 보정이 살짝 무뎌질 뿐 바이어스 탐색 자체엔 영향이 적다.
        packs = [(sid, y, probs, tf_feat if tf_feat is not None else np.zeros(len(probs)))
                 for sid, y, probs, tf_feat in packs]
        bias, val_f1 = pp.tune_class_bias(packs, decode_kwargs, objective="min_f1")
        return bias, val_f1

    print("\n" + "=" * 70)
    print("바이어스 튜닝 포함 비교")
    print("=" * 70)
    for run_name in RUN_NAMES:
        bias, val_f1 = tune_bias(per_run_val[run_name])
        m = decode_and_score(per_run_test[run_name], bias)
        print(f"  {run_name:40s} (검증 min_f1 {val_f1:.4f}) → "
              f"테스트 macroF1 {m['macro_f1']:.4f}  kappa {m['cohen_kappa']:+.4f}")

    bias_ens, val_f1_ens = tune_bias(ensemble_val)
    m_ens_biased = decode_and_score(ensemble_test, bias_ens)
    print(f"  {'앙상블':40s} (검증 min_f1 {val_f1_ens:.4f}) → "
          f"테스트 macroF1 {m_ens_biased['macro_f1']:.4f}  kappa {m_ens_biased['cohen_kappa']:+.4f}")
    print("  per-class F1: " + " ".join(f"{k}={v:.3f}" for k, v in m_ens_biased["per_class_f1"].items()))


if __name__ == "__main__":
    main()
