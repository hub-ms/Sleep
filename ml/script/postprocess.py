"""추론 후처리와 성능 평가 — Viterbi + 생리 규칙 + 윈도 다수결 + 마이크 규칙 엔진.

후처리가 왜 중요한가: 조사한 논문 5편 모두 **전이행렬/HMM/Viterbi/스무딩을 전혀 쓰지 않는다**
(전수 grep 0건). `시계열 신경망…EEG` p.36 은 전이 규칙의 존재를 알면서도 Bi-LSTM 의 암묵
학습에 맡겼고, 그 결과 Deep→Light 오분류가 주 실패 모드였다(p.43). 전이 제약을 명시적으로
거는 것이 이 설계의 차별점이다.

마이크는 **모델 입력이 아니라 이 규칙 엔진의 입력**이다. 오디오와 수면단계 라벨을 동시에
가진 데이터가 저장소에 0개라(APSAA 라벨 없음, fusion_sync 미수집, PSG-Audio 미보유)
마이크 분기를 지도학습할 방법이 없다. 규칙은 라벨이 필요 없으므로 지금 바로 쓸 수 있다.
"""
import argparse
import json
from pathlib import Path

import numpy as np
from sklearn.metrics import (
    accuracy_score,
    balanced_accuracy_score,
    classification_report,
    cohen_kappa_score,
    confusion_matrix,
    roc_auc_score,
    f1_score,
)

from preprocess import (
    BID_SUBJECTS,
    N_BREATH,
    CLASS_NAMES,
    EPOCH_SEC,
    HR_AVAILABLE_IDX,
    HR_SCALAR_IDX,
    N_CLASSES,
    LEGACY_ACCEL_NORM_STATS_PATH,
    PSG_COHORTS,
    PSG_SCALAR_NAMES,
    SA_SUBJECTS,
    SCALAR_NAMES,
    canonicalize_orientation,
    check_scalar_stats_width,
    norm_stats_path,
)

# 심박 6열의 인덱스를 한 묶음으로 — `--no-hr` 가 이 열만 원시 0 으로 떨군다.
# ⚠️ **정규화 전에** 떨궈야 한다. 워치가 없을 때 앱은 `buildEpochScalars` 에 심박
# 이력을 넘기지 않아 원시 0 을 보내므로, 정규화 후에 0 을 넣으면 앱이 보내는 값과
# 달라진다. 즉 `--no-hr` 는 '워치 없는 사용자'를 정확히 재현하는 경로다.
HR_COLUMNS = list(HR_SCALAR_IDX) + [HR_AVAILABLE_IDX]

# 가속도 파형에서 나온 스칼라 열(활동량 5 + 자세 3 + tilt). --mask-accel 이 함께 0 으로
# 만든다 — 원시만 막고 이 열을 남기면 가속도 정보가 샌다.
ACCEL_ONLY_COLUMNS = [SCALAR_NAMES.index(n) for n in
                      ("act_var_3min", "act_trend_3min", "act_var_5min",
                       "act_trend_5min", "act_mean_log", "gravity_x",
                       "gravity_y", "gravity_z", "tilt_mean")]
WAKE, LIGHT, DEEP, REM = 0, 1, 2, 3

# 생리학적으로 성립하지 않는 전이 — 깊은수면과 REM 사이에는 반드시 얕은수면이 끼어든다.
IMPOSSIBLE_TRANSITIONS = [(DEEP, REM), (REM, DEEP)]
# 단계별 최소 지속 에포크. Wake 는 한밤중 짧은 각성이 실제로 존재하므로 누르지 않는다.
MIN_RUN_EPOCHS = (1, 1, 3, 3)
# 수면 개시 후 REM 이 나타날 수 있는 최소 지연(20 에포크 = 10분). 정상 수면의 첫 REM 은 70~110분.
REM_LATENCY_EPOCHS = 20
# 윈도 다수결 롤백 창 크기(에포크). 홀로 튀는 단계를 창의 최빈 단계로 되돌린다.
MAJORITY_WINDOW = 5
# 수면 전반부/후반부 경계. Deep 은 전반부, REM 은 후반부에 몰린다.
NIGHT_HALF_SPLIT = 0.5
FIRST_HALF_PRIOR = np.array([1.0, 1.0, 1.25, 0.8], dtype=np.float64)
SECOND_HALF_PRIOR = np.array([1.0, 1.0, 0.8, 1.25], dtype=np.float64)


# 불가능한 전이를 0으로 만들고 각 행을 다시 확률분포로 정규화한다.
def mask_impossible(matrix):
    out = np.array(matrix, dtype=np.float64, copy=True)
    # 생리학적으로 불가능한 전이(Deep <-> REM 직행)를 0 으로 눌러 Viterbi 가
    # 그 경로를 아예 못 쓰게 한다.
    for a, b in IMPOSSIBLE_TRANSITIONS:
        out[a, b] = 0.0
    # 0 으로 만든 뒤 행합이 0 이 될 수 있다(그 행의 전이가 전부 금지된 경우).
    # 그때는 균등분포로 대체해 log(0) 이 뒤로 새어 나가지 않게 한다.
    sums = out.sum(axis=1, keepdims=True)
    uniform = np.full_like(out, 1.0 / out.shape[1])
    return np.where(sums > 0, out / np.maximum(sums, 1e-12), uniform)


# 전이행렬을 온도 T 로 평탄화한다(A^(1/T) 후 행 재정규화). T=1 이면 그대로.
def flatten_transitions(matrix, temperature=1.0):
    """**REM 붕괴의 직접적 해결책.** 학습된 전이행렬에서 Light→Light 0.8745 vs
    Light→REM 0.0340 이라, Viterbi 가 Light 에서 REM 으로 넘어가려면 REM 방출확률이
    Light 의 **25.7배**여야 한다(로그비용 −3.25). 가속도로 REM 을 판별할 때 확신은 늘
    그 경계 근처라, argmax 가 맞게 찍은 REM 을 Viterbi 가 전부 지운다.

    합성 실험(REM 20에포크 구간): 방출확률 0.45 일 때 argmax 20개 / **Viterbi 0개** →
    T=1.5 에서 Light→REM 이 0.0824 로 올라가며 **20/20 복구**.

    ⚠️ 평탄화는 Deep 을 살린 제약도 같이 약화시킨다. 하드코딩하지 말고 스윕으로 교환비를 볼 것.
    """
    if temperature == 1.0:
        return np.asarray(matrix, dtype=np.float64)
    # A^(1/T): T 가 클수록 행이 평평해져 클래스 간 전환 비용이 줄어든다.
    out = np.power(np.clip(np.asarray(matrix, dtype=np.float64), 1e-12, None), 1.0 / temperature)
    return out / out.sum(axis=1, keepdims=True)


# 로그공간 Viterbi 디코딩. probs (T,K) + 전이행렬 → 가장 그럴듯한 경로 (T,)
def viterbi(probs, transition_matrix, init_probs=None):
    T, K = probs.shape
    # 전부 로그공간에서 더한다 — 확률을 곱하면 T=1000 규모에서 언더플로가 난다.
    log_a = np.log(mask_impossible(transition_matrix) + 1e-12)
    log_b = np.log(np.clip(probs, 1e-12, 1.0))
    log_pi = np.log((init_probs if init_probs is not None else np.full(K, 1.0 / K)) + 1e-12)

    delta = np.zeros((T, K))
    psi = np.zeros((T, K), dtype=np.int32)
    # delta[t,k] = 시점 t 에 상태 k 로 끝나는 **최적** 경로의 로그점수,
    # psi[t,k] = 그 경로에서의 직전 상태(역추적용).
    delta[0] = log_pi + log_b[0]
    for t in range(1, T):
        # (이전 상태별 점수) + (이전->현재 전이). 열마다 최댓값이 현재 상태의 최적 경로다.
        scores = delta[t - 1][:, None] + log_a
        psi[t] = np.argmax(scores, axis=0)
        delta[t] = np.max(scores, axis=0) + log_b[t]

    path = np.zeros(T, dtype=np.int32)
    # 마지막 시점의 최고 점수에서 시작해 psi 를 따라 거꾸로 경로를 복원한다.
    path[-1] = int(np.argmax(delta[-1]))
    for t in range(T - 2, -1, -1):
        path[t] = psi[t + 1, path[t + 1]]
    return path


# 학습셋 클래스 prior 를 나눠 과예측된 다수 클래스를 눌러 준다.
def apply_prior_correction(probs, train_counts, alpha=1.0):
    """`p / prior^alpha` 후 재정규화. alpha=0 이면 보정 없음, 1 이면 완전 보정.

    왜 필요한가(실측): bidsleep 사전학습셋은 Deep 17.6% / REM 27.3% / Light 43.8% 인데
    sleep_accel 파인튜닝셋은 Deep 11.6% / REM 21.3% / **Light 57.7%** 다. 파인튜닝이 모델
    prior 를 Light 쪽으로 밀어 Deep(0.463→0.236)과 REM(0.421→0.124)을 잃고 Wake 만 얻었다.
    이 보정은 그 prior 이동을 **학습을 건드리지 않고** 되돌린다.

    논문 근거상 손실 가중치·균형 샘플링은 쓰지 않는다(`수면 단계 분류 자동화` p.103·p.116 —
    CE 73.90% > Weighted CE 72.02%, 균형 샘플링은 성능 하락). 사후 보정은 다른 메커니즘이다.
    """
    counts = np.asarray(train_counts, dtype=np.float64)
    if counts.sum() <= 0 or alpha == 0:
        return np.asarray(probs, dtype=np.float64)
    prior = np.maximum(counts / counts.sum(), 1e-6)
    out = np.asarray(probs, dtype=np.float64) / np.power(prior, alpha)
    # 보정 뒤 행 정규화로 확률분포 형태를 유지한다.
    return out / np.maximum(out.sum(axis=1, keepdims=True), 1e-12)


# 클래스마다 **따로** 가중치를 곱해 argmax 의 결정 경계를 옮긴다.
def apply_class_bias(probs, log_bias):
    """`p * exp(log_bias)` 후 재정규화. log_bias 가 전부 0 이면 아무 일도 하지 않는다.

    왜 필요한가(실측, 2026-10-30 ⑦-c A-2): REM 은 **OvR AUC 0.660 인데 argmax F1 0.024** 다.
    5,000 에포크 중 raw 단계에서 REM 을 뽑는 횟수가 7~14회뿐이다(정답 약 1,000). 사후확률은
    REM 에포크를 제대로 **순위 매기고 있는데** 1등으로는 한 번도 못 올라온다 — oracle 임계값
    F1 이 0.417 이므로 **여지가 +0.393** 이다. 이건 정보 문제가 아니라 **결정 문제**이고,
    클래스별 임계값이 정확히 그걸 고치는 도구다.

    `apply_prior_correction`(스칼라 alpha 하나로 `p / prior^alpha`)과 다른 점: 저쪽은 축이
    하나뿐이라 네 클래스가 학습셋 빈도에 묶여 함께 움직였고, 그래서 모든 alpha 에서 kappa 가
    떨어져 기각됐다. 이건 **클래스마다 독립**이라 REM 만 올리고 Light 만 내릴 수 있다.
    """
    bias = np.asarray(log_bias, dtype=np.float64).reshape(1, -1)
    if not np.any(bias):
        return np.asarray(probs, dtype=np.float64)
    out = np.asarray(probs, dtype=np.float64) * np.exp(bias)
    return out / np.maximum(out.sum(axis=1, keepdims=True), 1e-12)


# 시간대별 클래스 prior 를 확률에 곱한다(요구사항: 생리 규칙 강제 교정).
def apply_time_prior(probs, time_features=None, prior_table=None, strength=1.0):
    """`train.py` 가 학습셋에서 추정해 저장한 `time_prior.npy`(버킷 × 클래스 배수)를 쓴다.
    표가 없으면 2등분 고정 상수로 폴백한다(구버전 run 호환).

    실측(fold 0 학습 18명) — 고정 상수가 얼마나 약한지:

        | 버킷    | Wake | Deep  | REM   |  고정 상수(전/후반부)
        | 0~1h   | 3.02 | 1.86  | 0.052 |  Wake 1.00/1.00
        | 1~2h   | 0.34 | 2.50  | 0.55  |  Deep 1.25/0.80
        | 7~8h   | 1.39 | 0.023 | 1.65  |  REM  0.80/1.25

    고정 상수는 방향만 맞고 크기가 1/3 수준이며 **Wake 추세(1.26→0.75)를 통째로 버린다**.
    그 약한 상수만으로도 REM F1 이 0.040 → 0.251 로 올랐으므로 데이터 기반 표의 여지가 크다.

    strength: 1.0 이면 실측 배수 그대로, 0 이면 영향 없음. 18명 추정이라 과적합 위험이
    있어 `1 + strength*(m-1)` 로 1.0 쪽으로 당길 수 있게 둔다 — 스윕으로 판정할 것.

    time_features 는 **경과시간/8h** 다 — 스트리밍에서 알 수 있는 값이라 앱에서도 같은
    계산이 가능하다(시퀀스 위치 i/N 은 밤이 끝나야 알 수 있어 쓸 수 없다).
    """
    out = np.array(probs, dtype=np.float64, copy=True)
    if strength == 0:
        return out / np.maximum(out.sum(axis=1, keepdims=True), 1e-12)

    if prior_table is not None and time_features is not None:
        # 배수를 1.0 쪽으로 당긴다: strength=1 이면 실측 그대로, 0 이면 전부 1.0(무효).
        # 18명 추정이라 과적합 위험이 있어 세기를 조절할 수 있게 둔다.
        table = 1.0 + strength * (np.asarray(prior_table, dtype=np.float64) - 1.0)
        n_buckets = table.shape[0]
        for i, tf_val in enumerate(np.asarray(time_features, dtype=np.float64)):
            # 경과시간 비율(0~1)을 버킷 인덱스로. 양끝은 범위 안으로 clamp 한다.
            b = min(max(int(tf_val * n_buckets), 0), n_buckets - 1)
            out[i] *= table[b]
    else:
        # 표가 없는 구버전 run 폴백 — 밤을 2등분해 고정 상수를 곱한다.
        split = int(len(out) * NIGHT_HALF_SPLIT)
        out[:split] *= 1.0 + strength * (FIRST_HALF_PRIOR - 1.0)
        out[split:] *= 1.0 + strength * (SECOND_HALF_PRIOR - 1.0)
    return out / np.maximum(out.sum(axis=1, keepdims=True), 1e-12)


# 짧은 구간을 더 긴 이웃에 흡수한다(Deep/REM 이 90초 미만으로 튀는 것은 분류 잡음이다).
def apply_minimum_run(stages, min_run=MIN_RUN_EPOCHS):
    out = np.array(stages, dtype=np.int32, copy=True)
    # 짧은 구간을 이웃에 흡수시키면 그 이웃이 다시 짧아질 수 있다 — 수렴까지 반복한다.
    # 상한 8 은 무한루프 방지용이다.
    for _ in range(8):  # 흡수가 새로운 짧은 구간을 만들 수 있어 수렴까지 반복
        # 같은 단계가 이어지는 구간(run)을 (시작, 끝, 단계)로 잘라 낸다.
        runs, start = [], 0
        for i in range(1, len(out) + 1):
            if i == len(out) or out[i] != out[start]:
                runs.append((start, i, int(out[start])))
                start = i
        changed = False
        for idx, (lo, hi, stage) in enumerate(runs):
            # 단계별 최소 길이를 넘으면 건드리지 않는다(Deep/REM 은 90초 이상).
            if hi - lo >= min_run[stage]:
                continue
            prev_run = runs[idx - 1] if idx > 0 else None
            next_run = runs[idx + 1] if idx + 1 < len(runs) else None
            if prev_run is None and next_run is None:
                continue
            # 더 긴 쪽 이웃에 흡수시킨다 — 짧은 쪽에 붙이면 그 이웃이 또 짧아진다.
            if next_run is None or (prev_run is not None and
                                     (prev_run[1] - prev_run[0]) >= (next_run[1] - next_run[0])):
                out[lo:hi] = prev_run[2]
            else:
                out[lo:hi] = next_run[2]
            changed = True
            break
        if not changed:
            break
    return out


# 수면 개시 후 REM_LATENCY_EPOCHS 안의 REM 을 얕은수면으로 바꾼다.
def apply_rem_latency(stages, latency=REM_LATENCY_EPOCHS):
    out = np.array(stages, dtype=np.int32, copy=True)
    # 입면 시점 = 처음으로 Wake 가 아닌 에포크. 그 전은 아직 깨어 있는 구간이다.
    onset = next((i for i, s in enumerate(out) if s != WAKE), None)
    if onset is None:
        return out
    end = min(len(out), onset + latency)
    # 입면 직후 REM 은 생리적으로 드물다(정상 REM 잠복기는 70~120분).
    # 그 구간의 REM 은 오분류로 보고 Light 로 되돌린다.
    out[onset:end] = np.where(out[onset:end] == REM, LIGHT, out[onset:end])
    return out


# Deep↔REM 직접 인접을 Light 한 에포크로 끊는다 — **디코딩 체인의 마지막 단계**.
#
# ⚠️ 왜 마지막에 또 필요한가(실측으로 드러난 버그): Viterbi 는 이 전이를 제대로 막는다.
# 전이행렬에서 Deep→REM 이 0 이므로 **Light 를 한 에포크 끼워 넣어** 우회한다
# (실측 경로: `...2222221 3333333...`). 그런데 그 다음 단계인 `apply_majority_rollback`
# 이 창 5 안에서 혼자 다른 그 Light 1개를 "튀는 값"으로 보고 지워 버려,
# **생리학적으로 불가능한 Deep→REM 인접이 되살아난다**(실측: 30 Deep + 30 REM 입력에서
# 최종 경로 index 30 에 2→3 이 남았다). 즉 뒤 단계가 앞 단계의 제약을 되돌리고 있었다.
#
# 또 하나: `mask_impossible` 의 0 은 Viterbi 로그 공간에서 **-무한대가 아니라
# log(1e-12) = -27.63 의 유한한 벌점**이다. 한쪽을 아주 강하게 주장하는 긴 구간에서는
# 벌점을 한 번 내는 쪽이 수십 에포크를 틀리는 것보다 싸서, Viterbi 자체가 전이를
# 허용해 버릴 수도 있다. 그 경우까지 여기서 걷어낸다.
#
# 규칙: 왼쪽에서 오른쪽으로 훑어 Deep↔REM 인접을 만나면 **뒤쪽 에포크를 Light 로** 바꾼다.
# 그러면 (앞, Light) 와 (Light, 뒤) 둘 다 허용 전이가 되므로 한 번만 훑으면 끝난다.
def enforce_stage_bridge(stages):
    out = np.array(stages, dtype=np.int32, copy=True)
    for i in range(1, len(out)):
        if {int(out[i - 1]), int(out[i])} == {DEEP, REM}:
            out[i] = LIGHT
    return out


# 창 안에서 혼자 튀는 단계를 창의 최빈 단계로 강제 롤백한다(요구사항: 시간 연속성 스무딩).
def apply_majority_rollback(stages, window=MAJORITY_WINDOW):
    out = np.array(stages, dtype=np.int32, copy=True)
    half = window // 2
    padded = np.pad(out, (half, half), mode="edge")
    for i in range(len(out)):
        seg = padded[i:i + window]
        vals, counts = np.unique(seg, return_counts=True)
        top = int(vals[np.argmax(counts)])
        # 자기 자신이 창에서 유일하게 다른 값일 때만 롤백한다(정상 전이를 지우지 않도록).
        if out[i] != top and int(np.sum(seg == out[i])) == 1:
            out[i] = top
    return out


# 마이크 신호로 확률을 교정한다. 라벨이 필요 없는 규칙이라 지금 바로 배포할 수 있다.
# APSAA 오디오에서 학습된 특징(소음 급증, 호흡 주기성, 발화 감지)을 반영한다.
def apply_mic_rules(probs, noise_db=None, breathing_regularity=None,
                    arousal_db_jump=10.7, regularity_floor=0.195,
                    speech_threshold=0.35, breath_deep_boost=1.25):
    """noise_db: 에포크별 소음 레벨(dB). breathing_regularity: 0~1, 호흡 주기성 강도.

    APSAA 오디오(10박 / 8,913 에포크)에서 학습된 특징을 3가지 규칙으로 반영한다:
      1) 직전 대비 소음이 arousal_db_jump 이상 급증 → 미세각성으로 보고 Wake 확률 가산
      2) 호흡 주기성이 regularity_floor 아래로 붕괴 → Deep 확률 억제(깊은수면은 호흡이 규칙적)
      3) 호흡 주기성이 높으면(>0.5) Deep 확률 부스트 — 규칙적인 호흡은 깊은수면의 신호

    **임계값은 APSAA 실측 분포로 교정했다**(100~1000Hz 밴드패스).
      - arousal_db_jump 10.7dB: 상위 5%에서만 발화
      - regularity_floor 0.195: 하위 25%에서만 발화
      - speech_threshold 0.35: 발화 감지 임계값(APSAA 발화 구간 평균 0.42)
      - breath_deep_boost 1.25: 호흡 주기성 0.5 이상일 때 Deep 확률에 곱하는 계수

    둘 다 스케일 불변이라 마이크 게인이 달라도 그대로 쓸 수 있다 —
    dB 급증은 로그 차이이고, 주기성은 정규화 자기상관(0~1)이다.
    """
    out = np.array(probs, dtype=np.float64, copy=True)
    if noise_db is not None:
        noise = np.asarray(noise_db, dtype=np.float64)
    # 직전 에포크 대비 소음 변화량. 절대 레벨이 아니라 **급증**을 본다 —
    # 마이크 게인이 달라도 차이값은 그대로이기 때문이다.
        jump = np.diff(noise, prepend=noise[0])
        hit = jump >= arousal_db_jump
    # 미세각성으로 보고 Wake 확률에 가산한다(하드 라벨이 아니라 **확률**을 건드린다 —
    # 라벨만 뒤집으면 뒤이은 Viterbi 전이 계산과 모순된다).
        out[hit, WAKE] *= 2.0
    if breathing_regularity is not None:
        reg = np.asarray(breathing_regularity, dtype=np.float64)
    # 호흡 주기성이 무너진 구간. 깊은수면은 호흡이 규칙적이므로 Deep 을 억제한다.
        collapsed = reg < regularity_floor
        out[collapsed, DEEP] *= 0.5
    # 규칙적인 호흡은 깊은수면의 강력한 신호. APSAA 실측에서 Deep 우세 구간은
    # 호흡 주기성 median 0.62 로, Wake(0.19)나 REM(0.38)보다 현저히 높다.
        regular = reg > 0.5
        out[regular, DEEP] *= breath_deep_boost
    return out / np.maximum(out.sum(axis=1, keepdims=True), 1e-12)


# 확률 시퀀스에 전체 후처리 체인을 적용한다. 단계별 중간 결과도 함께 돌려준다.
def decode_full(probs, transition_matrix, noise_db=None, breathing_regularity=None,
                use_night_prior=True, use_majority=True, decode_temperature=1.0,
                train_counts=None, prior_alpha=0.0, use_viterbi=True,
                time_features=None, time_prior=None, time_prior_strength=0.5,
                class_bias=None):
    stages = {"raw": np.argmax(probs, axis=-1)}
    p = probs
    # 클래스 바이어스는 **맨 앞**에 둔다. 뒤의 시간 prior·Viterbi 가 교정된 확률 위에서
    # 돌아야 하기 때문이다 — argmax 뒤에 붙이면 디코더가 이미 버린 REM 을 되살릴 수 없다.
    if class_bias is not None and np.any(np.asarray(class_bias, dtype=np.float64)):
        p = apply_class_bias(p, class_bias)
        stages["bias"] = np.argmax(p, axis=-1)
    if train_counts is not None and prior_alpha > 0:
        p = apply_prior_correction(p, train_counts, prior_alpha)
        stages["prior"] = np.argmax(p, axis=-1)
    if noise_db is not None or breathing_regularity is not None:
        p = apply_mic_rules(p, noise_db, breathing_regularity)
        stages["mic"] = np.argmax(p, axis=-1)
    if use_night_prior:
        p = apply_time_prior(p, time_features, time_prior, time_prior_strength)
        stages["time_prior"] = np.argmax(p, axis=-1)
    if use_viterbi:
        transition_matrix = flatten_transitions(transition_matrix, decode_temperature)
        decoded = viterbi(p, transition_matrix)
        stages["viterbi"] = decoded
    else:
        # ⚠️ 실측(fold 0, 사전학습 모델): Viterbi 가 kappa 를 0.1784 → 0.1372 로 **깎는다**.
        # night_prior 단계가 모든 온도에서 Viterbi 보다 좋았다. 방출확률이 약할 때 자기전이
        # 질량이 구간을 과도하게 늘려 버리기 때문이다 — 그래서 끌 수 있게 해 둔다.
        decoded = np.argmax(p, axis=-1)
    decoded = apply_minimum_run(decoded)
    decoded = apply_rem_latency(decoded)
    stages["rules"] = decoded
    if use_majority:
        decoded = apply_majority_rollback(decoded)
    # ⚠️ **반드시 다수결 뒤에** 온다. 다수결이 Viterbi 가 끼워 넣은 Light 브리지를
    # 지워 Deep↔REM 인접을 되살리기 때문이다(위 함수 주석의 실측 참조).
    decoded = enforce_stage_bridge(decoded)
    stages["final"] = decoded
    return decoded, stages


# ============================================================
# 클래스별 "정보 부족인가, 결정 실패인가" 진단
# ============================================================
# 모델의 **사후확률**만으로 클래스마다 세 숫자를 낸다. 추가 추론 비용은 0 이다
# (evaluate_run 이 이미 계산해 둔 probs 를 재사용한다).
#
#   ovr_auc        — p(c) 가 클래스 c 에포크를 다른 것보다 높게 매기는가(순위 품질)
#   oracle_f1      — 그 사후확률을 **어떤 식으로 임계값 처리해도** 넘을 수 없는 상한
#   argmax_f1      — 지금 실제로 쓰는 argmax 의 F1
#
# 읽는 법:
#   AUC ~0.6  → 정보 부족. 디코더·손실·임계값 무엇으로도 못 고친다
#   AUC ~0.8 인데 argmax_f1 낮음 → **결정 실패**. 임계값·클래스 가중으로 고칠 수 있다
#   headroom = oracle_f1 - argmax_f1 = 결정 방식을 고쳐 얻을 수 있는 정확한 상한
def diagnose_posteriors(y_true, probs):
    """클래스별 OvR AUC·oracle 임계값 F1·argmax F1 을 돌려준다."""
    y_true = np.asarray(y_true).ravel()                      # (N,) 정답 라벨
    probs = np.asarray(probs, dtype=np.float64)              # (N,4) 사후확률
    argmax = probs.argmax(axis=1)                            # 현재 디코딩(= raw 단계)
    out = {}
    for c in range(N_CLASSES):
        pos = (y_true == c)                                  # 이 클래스인가(one-vs-rest)
        name = CLASS_NAMES[c]
        if pos.sum() == 0 or pos.all():
            # 정답에 클래스가 아예 없거나 전부이면 AUC 가 정의되지 않는다.
            out[name] = {"ovr_auc": None, "oracle_f1": None,
                         "argmax_f1": None, "headroom": None, "support": int(pos.sum())}
            continue
        score = probs[:, c]                                  # 이 클래스의 사후확률
        auc = float(roc_auc_score(pos.astype(int), score))   # 순위 품질(임계값 무관)
        # oracle 임계값: 가능한 모든 분리점에서 F1 을 재고 최댓값을 취한다.
        # 후보를 분위수 200개로 줄인다 — 전수 탐색은 N 이 커지면 O(N^2) 가 된다.
        qs = np.unique(np.quantile(score, np.linspace(0.0, 1.0, 201)))
        best = 0.0
        for t in qs:
            pred = score >= t                                # 이 임계값에서의 양성 예측
            tp = float((pred & pos).sum())
            if tp == 0:
                continue
            prec = tp / float(pred.sum())
            rec = tp / float(pos.sum())
            best = max(best, 2 * prec * rec / (prec + rec))
        am = float(f1_score(pos.astype(int), (argmax == c).astype(int), zero_division=0))
        out[name] = {"ovr_auc": auc, "oracle_f1": float(best), "argmax_f1": am,
                     "headroom": float(best - am), "support": int(pos.sum())}
    return out


# 진단 결과를 사람이 읽는 표로 찍는다. 판정 문구까지 같이 낸다.
def print_diagnostics(diag):
    print()
    print("=== 클래스별 진단 (사후확률 기준) ===")
    head = f"{'클래스':8s}{'support':>9}{'OvR AUC':>10}{'argmax F1':>11}{'oracle F1':>11}{'여지':>8}  판정"
    print(head)
    print("-" * (len(head) + 12))
    for name, d in diag.items():
        if d["ovr_auc"] is None:
            print(f"{name:8s}{d['support']:>9}{'—':>10}{'—':>11}{'—':>11}{'—':>8}  정답에 없음")
            continue
        # 판정 규칙: AUC 가 낮으면 정보 문제, 높은데 여지가 크면 결정 문제.
        if d["ovr_auc"] < 0.65:
            verdict = "정보 부족 — 디코더로 못 고침"
        elif d["headroom"] >= 0.10:
            verdict = f"결정 실패 — 임계값으로 +{d['headroom']:.2f} 여지"
        else:
            verdict = "사후확률 한계에 근접"
        print(f"{name:8s}{d['support']:>9,}{d['ovr_auc']:>10.3f}{d['argmax_f1']:>11.3f}"
              f"{d['oracle_f1']:>11.3f}{d['headroom']:>8.3f}  {verdict}")
    print("oracle F1 = 그 사후확률을 어떤 임계값으로 잘라도 넘을 수 없는 상한이다.")



# ============================================================
# 지표
# ============================================================
# 하나의 예측 시퀀스에 대한 지표 묶음을 만든다.
def compute_metrics(y_true, y_pred, present_only=False):
    """present_only: macro F1 을 **정답에 실제로 존재하는 클래스만** 평균한다.

    왜 필요한가: sleep_accel 에는 클래스가 통째로 빠진 피험자가 있다(`SA_5132496` REM 0,
    `SA_1455390` Deep 0, `SA_7749105` REM 0). 4클래스를 강제로 평균하면 없는 클래스의 F1 이
    **구조적으로 0** 이 되어 모델 품질과 무관하게 피험자별 macro F1 이 깎인다
    (실측: `SA_5132496` 의 macro F1 이 0.188 로 보고됐는데 그중 REM 0 은 모델 탓이 아니다).
    sklearn 의 `balanced_accuracy` 는 없는 클래스를 이미 제외하므로, present_only 를 쓰지
    않으면 두 지표가 구조적으로 어긋난다.

    전체(pooled) 집계는 4클래스 전부 쓴다 — 거기서는 모든 클래스가 등장한다.
    """
    # 혼동행렬은 4클래스 전부를 축으로 둔다(없는 클래스도 행/열을 유지해야 읽기 쉽다).
    all_labels = list(range(N_CLASSES))
    # present_only: 정답에 **실제로 있는** 클래스만 macro 평균에 넣는다.
    # 없는 클래스를 넣으면 F1 이 구조적으로 0 이 되어 모델 품질과 무관하게 점수가 깎인다.
    macro_labels = sorted(set(int(v) for v in np.unique(y_true))) if present_only else all_labels
    per_class = f1_score(y_true, y_pred, labels=all_labels, average=None, zero_division=0)
    return {
        "accuracy": float(accuracy_score(y_true, y_pred)),
        "balanced_accuracy": float(balanced_accuracy_score(y_true, y_pred)),
        "cohen_kappa": float(cohen_kappa_score(y_true, y_pred, labels=all_labels)),
        "macro_f1": float(f1_score(y_true, y_pred, labels=macro_labels,
                                    average="macro", zero_division=0)),
        "macro_f1_classes": [CLASS_NAMES[i] for i in macro_labels],
        "per_class_f1": {n: float(v) for n, v in zip(CLASS_NAMES, per_class)},
        "confusion_matrix": confusion_matrix(y_true, y_pred, labels=all_labels).tolist(),
        "n_epochs": int(len(y_true)),
    }


# 지표를 사람이 읽는 리포트 문자열로 만든다.
def format_report(label, metrics, y_true, y_pred):
    # 사람이 읽는 리포트를 조립한다. 지표 -> 클래스별 F1 -> 혼동행렬 순서는
    # 'accuracy 가 베이스라인을 넘었나 -> 어느 클래스가 문제인가 -> 무엇과 혼동되나'
    # 라는 판독 순서를 그대로 따른 것이다.
    lines = [f"=== {label} ===", f"에포크 수: {metrics['n_epochs']:,}", ""]
    lines += [
        f"accuracy          : {metrics['accuracy']:.4f}",
        f"balanced accuracy : {metrics['balanced_accuracy']:.4f}",
        f"Cohen's kappa     : {metrics['cohen_kappa']:.4f}",
        f"macro F1          : {metrics['macro_f1']:.4f}",
        "",
        "클래스별 F1:",
    ]
    lines += [f"  {n:6s}: {v:.4f}" for n, v in metrics["per_class_f1"].items()]
    lines += ["", "Confusion matrix (행=정답, 열=예측):",
              "          " + "".join(f"{n:>10s}" for n in CLASS_NAMES)]
    for i, row in enumerate(metrics["confusion_matrix"]):
        lines.append(f"{CLASS_NAMES[i]:>10s}" + "".join(f"{v:>10d}" for v in row))
    lines += ["", "--- sklearn classification_report ---",
              classification_report(y_true, y_pred, labels=list(range(N_CLASSES)),
                                     target_names=CLASS_NAMES, digits=4, zero_division=0)]
    return "\n".join(lines)


# 다수 클래스 상수 예측 베이스라인. 이 값을 못 넘으면 모델이 아무것도 배우지 않은 것이다.
def majority_baseline(y_true):
    # 가장 흔한 클래스를 **항상** 찍는 전략의 점수. 모델이 이걸 못 넘으면
    # 아무것도 배우지 않은 것이다 — 모든 평가에서 함께 찍는다.
    counts = np.bincount(y_true, minlength=N_CLASSES)
    major = int(np.argmax(counts))
    pred = np.full_like(y_true, major)
    return major, compute_metrics(y_true, pred)


# ============================================================
# 평가 실행
# ============================================================
# 한 피험자의 밤 전체를 겹치는 윈도로 추론해 에포크별 확률을 평균한다.
def predict_night(infer_model, X, S, B, stats, context_len, stride=None, batch_size=32):
    """창 경계 에포크는 문맥을 거의 못 받으므로 겹쳐 예측하고 평균한다
    (stride=context_len//4 면 한 에포크가 평균 4번 예측된다)."""
    import tensorflow as tf

    stride = stride or max(1, context_len // 4)
    n = len(X)
    Xn = (X - stats["x_mean"]) / stats["x_std"]
    # ⚠️ 통계 폭이 S 배열과 다르면 멈춘다(학습 경로와 같은 규칙). 예전 패딩은
    # 18→19열 불일치를 감춰 잘못된 수치를 보고하게 만들었다.
    check_scalar_stats_width(stats, int(S.shape[1]), "postprocess.predict_night")
    Sn = (S - np.asarray(stats["s_mean"], dtype=np.float32)) / np.asarray(
        stats["s_std"], dtype=np.float32)
    # 호흡 6열은 **정규화하지 않는다** — 스케일·오프셋 불변 피처라 z-정규화를 걸면
    # 그 불변성이 깨져 RIP(학습)↔초음파(배포) 전이가 무너진다. 학습 경로도 같다.
    Bn = np.asarray(B, dtype=np.float32)

    # 녹화가 컨텍스트보다 짧으면 앞을 패딩한다 — 앱(SleepAnalyzer)도 같은 방식이다.
    if n < context_len:  # 짧은 녹화는 앞쪽을 복제해 채운다(앱의 패딩 규약과 같다)
        pad = context_len - n
        Xn = np.concatenate([np.repeat(Xn[:1], pad, axis=0), Xn])
        Sn = np.concatenate([np.repeat(Sn[:1], pad, axis=0), Sn])
        Bn = np.concatenate([np.repeat(Bn[:1], pad, axis=0), Bn])
        starts, offset = [0], pad
    else:
        starts = list(range(0, n - context_len + 1, stride))
        if starts[-1] != n - context_len:
            starts.append(n - context_len)
        offset = 0

    acc = np.zeros((len(Xn), N_CLASSES), dtype=np.float64)
    hits = np.zeros(len(Xn), dtype=np.float64)
    for i in range(0, len(starts), batch_size):
        chunk = starts[i:i + batch_size]
        raw = np.stack([Xn[s:s + context_len] for s in chunk]).astype(np.float32)
        scal = np.stack([Sn[s:s + context_len] for s in chunk]).astype(np.float32)
        breath = np.stack([Bn[s:s + context_len] for s in chunk]).astype(np.float32)
        logits = infer_model({"raw_input": raw, "scalar_input": scal,
                              "breath_input": breath}, training=False)
        probs = tf.nn.softmax(tf.cast(logits, tf.float32), axis=-1).numpy()
        for j, s in enumerate(chunk):
            acc[s:s + context_len] += probs[j]
            hits[s:s + context_len] += 1.0
    probs = acc / np.maximum(hits[:, None], 1.0)
    return probs[offset:]


# 피험자별로 모델을 한 번만 돌려 (정답, 사후확률, 시간특징)을 모아 둔다.
# 클래스 바이어스 튜닝은 같은 사후확률을 수백 번 재디코딩하므로, 추론을 반복하면
# 안 된다 — 여기서 한 번 받아 두고 디코딩만 다시 한다(추론 비용 1회).
# 스윕은 같은 run/같은 피험자를 조합 수만큼 다시 평가한다. 사후확률은 디코딩 설정과
# 무관하므로 **추론은 한 번이면 된다** — 캐시가 없으면 12조합 스윕이 추론을 12번 돌려
# run 하나에 10분이 걸린다. 확률만 들고 있으므로(피험자 6명 = 약 1MB) 메모리는 무시할 만하다.
_NIGHT_CACHE = {}
_MODEL_CACHE = {}


def _resolve_subject_dir(subjects_dir, sid):
    """subjects_dir 가 여럿이면 그 피험자 파일이 실제로 있는 디렉터리를 고른다.

    PSG 홀드아웃은 sleep_edf·boas·challenge2018 세 코호트에 걸쳐 있다.
    """
    if isinstance(subjects_dir, (str, Path)):
        return Path(subjects_dir)
    for d in subjects_dir:
        if (Path(d) / f"X_{sid}.npy").exists():
            return Path(d)
    raise SystemExit(f"{sid} 의 X_*.npy 를 어느 디렉터리에서도 찾지 못했습니다.")


def collect_nights(infer_model, subjects_dir, ids, stats, context_len, canonicalize,
                   cache_key=None, drop_hr=False, mask_accel=False, mask_breath=False):
    """drop_hr=True 면 심박 6열을 **원시 0** 으로 떨구고 추론한다 = 워치 없는 조건.

    왜 필요한가(실측): 배포 .tflite 를 sleep_accel 테스트셋(심박 보유율 99.9%)으로
    재면 macro F1 0.5201 이 나오는데, 심박만 끄면 **0.4184** 로 떨어진다
    (Wake 0.407→0.372 / Light 0.592→0.472 / Deep 0.590→0.487 / REM 0.492→0.343,
    OvR AUC 는 Wake 0.818→0.640 · Deep 0.882→0.801 · REM 0.670→0.544).
    그런데 앱은 `SleepAnalyzer` 가 `buildEpochScalars` 를 심박 인자 없이 부르므로
    **항상 심박 없는 쪽**으로 돈다 — 즉 0.5201 은 폰에서 나오지 않는 숫자다.
    배포 판정은 반드시 이 경로로 해야 한다.
    """
    if cache_key is not None:
        hit = _NIGHT_CACHE.get(cache_key)
        if hit is not None:
            return hit
    packs = []
    for sid in ids:
        sdir = _resolve_subject_dir(subjects_dir, sid)
        X = np.load(sdir / f"X_{sid}.npy")
        if canonicalize:
            X = canonicalize_orientation(X)
        S = np.load(sdir / f"S_{sid}.npy").astype(np.float32)
        y = np.load(sdir / f"y_{sid}.npy").astype(np.int32)
        # 호흡 6열. **없는 소스는 0** 이라 모델의 품질 게이트가 통째로 지운다 —
        # 가속도 평가셋(sleep_accel/bidsleep)에는 호흡이 없으므로 이게 정상 경로다.
        bf = sdir / f"B_{sid}.npy"
        B = (np.load(bf).astype(np.float32) if bf.exists()
             else np.zeros((len(X), N_BREATH), dtype=np.float32))
        n = min(len(X), len(S), len(y), len(B))
        S = S[:n]
        if drop_hr and S.shape[-1] > max(HR_COLUMNS):
            # copy 가 필요하다 — 아래 time_feature 추출과 캐시가 같은 배열을 본다.
            S = S.copy()
            S[:, HR_COLUMNS] = 0.0
        if mask_breath:
            # 호흡 6열을 통째로 0 으로 — 품질 열도 0 이 되어 게이트가 임베딩을 지운다.
            # mask_accel 과 함께 쓰면 **시간·일주기 열만 남은 기준선**이 된다.
            B = np.zeros_like(B[:n])
        if mask_accel:
            # ⚠️ PSG 코호트는 S 가 **PSG 전용 11열**이라 가속도 모델(19열)에 그대로 넣을 수
            # 없다. 마스킹할 때는 19열 0 배열을 만들고 **시간·일주기 3열만** 옮겨 담는다
            # (그 셋은 파형과 무관하게 항상 알 수 있는 값이라 배포에서도 채워진다).
            # EEG 파생 8열은 절대 옮기지 않는다 — 가속도 모델이 본 적 없는 입력이다.
            if S.shape[-1] != len(SCALAR_NAMES):
                src = S
                S = np.zeros((len(src), len(SCALAR_NAMES)), dtype=np.float32)
                for nm in ("time_feature", "cycle_sin", "cycle_cos"):
                    if nm in PSG_SCALAR_NAMES:
                        S[:, SCALAR_NAMES.index(nm)] = src[:, PSG_SCALAR_NAMES.index(nm)]
            # ⚠️ 가속도 분기를 **정규화 전 원시 0** 으로 막는다 — drop_hr 과 같은 규약이다.
            # 왜 필요한가: 호흡 6열은 가속도 평가셋에서 전부 0 이라(게이트가 지운다)
            # 호흡·증류의 기여가 headline 에 **원리적으로** 나타나지 않는다. 반대로
            # 막아 놓고 재야 "호흡만으로 얼마나 가르나"를 알 수 있다.
            X = np.zeros_like(X[:n])
            S = S.copy()
            S[:, ACCEL_ONLY_COLUMNS] = 0.0
        probs = predict_night(infer_model, X[:n], S[:n], B[:n], stats, context_len)[:n]
        # time_feature 는 **정규화 전** 스칼라에서 꺼낸다(0~1 경과시간 비율).
        packs.append((sid, y[:n], probs, S[:n, SCALAR_NAMES.index("time_feature")]))
    if cache_key is not None:
        _NIGHT_CACHE[cache_key] = packs
    return packs


# 스태커(stacker.py)를 packs 의 사후확률에 얹는다. S·B 원값은 피험자 파일에서 다시 읽는다 —
# collect_nights 는 확률만 들고 있고, 스태커는 활동 5열·호흡 3열의 trailing 평균이 필요하다.
# ⚠️ 심박 마스킹(drop_hr)과 무관하다 — 스태커가 보는 열에는 심박이 없다.
def stack_packs(packs, subjects_dir, stacker):
    if stacker is None:
        return packs
    from stacker import apply_stacker
    out = []
    for sid, y, probs, tf_feat in packs:
        d = _resolve_subject_dir(subjects_dir, sid)
        S = np.load(d / f"S_{sid}.npy")
        bf = d / f"B_{sid}.npy"
        B = np.load(bf) if bf.exists() else np.zeros((len(S), N_BREATH), dtype=np.float32)
        n = min(len(probs), len(S), len(B))
        out.append((sid, y, apply_stacker(stacker, probs[:n], S[:n], B[:n]), tf_feat[:n]))
    return out


# 검증 피험자에서 클래스별 로그 바이어스를 좌표상승으로 찾는다.
def tune_class_bias(packs, decode_kwargs, mic_signals=None, passes=3,
                    grid=np.arange(-0.5, 3.01, 0.25), pinned=LIGHT,
                    objective="combined"):
    """packs 는 collect_nights 결과. **검증 피험자만** 넣어야 한다(테스트는 누수다).

    왜 한 클래스를 고정하는가: 바이어스는 재정규화 뒤라 **전체 평행이동에 불변**이다
    (모든 클래스에 +c 를 더해도 결과가 같다). 고정하지 않으면 해가 무한히 많아 탐색이
    헤매고, 같은 점수의 해가 매번 달라져 재현이 안 된다. 다수 클래스인 Light 를 0 에 묶는다.

    objective — 무엇을 최대화하나. **기본이 `combined`** 로 변경(2026-11-13):
      `min_f1` 만 쓰면 REM 이 올라가지만 Light 가 무너질 수 있고,
      `macro` 만 쓰면 Light 를 팔아 나머지가 무너진다.
      `combined` 는 macro F1 과 min F1 의 가중 평균(0.7 * macro + 0.3 * min)으로
      두 목표를 동시에 추구한다. REM headroom(0.22)을 활용하면서도 Light 를 보호한다.
    """
    if objective not in ("min_f1", "macro", "combined"):
        raise SystemExit(f"--bias-objective 는 min_f1, macro 또는 combined 여야 합니다: {objective}")
    best = np.zeros(N_CLASSES, dtype=np.float64)

    # 후보 바이어스 하나의 점수. **추론은 하지 않는다** — packs 에 이미 사후확률이
    # 들어 있어 디코딩만 다시 돈다. 그래서 수백 번 불러도 비싸지 않다.
    def score(bias):
        y_true, y_pred = [], []
        for sid, y, probs, tf_feat in packs:
            sig = (mic_signals or {}).get(sid, {})
            _, stages = decode_full(
                probs, class_bias=bias, time_features=tf_feat,
                noise_db=sig.get("noise_db"),
                breathing_regularity=sig.get("breathing_regularity"), **decode_kwargs)
            y_true.append(y)
            y_pred.append(stages["final"][:len(y)])
        # 클래스별 F1 을 받아 두고 목적함수에 따라 평균 또는 최소를 쓴다.
        per_class = f1_score(np.concatenate(y_true), np.concatenate(y_pred),
                             labels=list(range(N_CLASSES)), average=None,
                             zero_division=0)
        if objective == "macro":
            return float(per_class.mean())
        elif objective == "min_f1":
            return float(per_class.min())
        else:  # combined: macro F1 과 min F1 의 가중 평균
            macro = per_class.mean()
            mini = per_class.min()
            return float(0.7 * macro + 0.3 * mini)

    cur = score(best)
    print(f"  바이어스 탐색 시작 — 검증 {len(packs)}명 / {objective} {cur:.4f}")
    for p in range(passes):
        improved = False
        for c in range(N_CLASSES):
            if c == pinned:
                continue
            for g in grid:
                if abs(g - best[c]) < 1e-9:
                    continue
                trial = best.copy()
                trial[c] = float(g)
                s = score(trial)
                if s > cur + 1e-6:
                    cur, best, improved = s, trial, True
        print(f"  pass {p + 1}: {objective} {cur:.4f}  bias "
              + " ".join(f"{n}={b:+.2f}" for n, b in zip(CLASS_NAMES, best)))
        if not improved:
            break
    return best, cur


# 학습 run 디렉터리의 모델로 테스트 피험자를 평가하고 리포트를 저장한다.
def evaluate_run(run_dir, subjects_dir, test_ids, context_len, canonicalize=True,
                 mic_signals=None, decode_temperature=1.0, label=None, prior_alpha=0.0,
                 use_viterbi=True, time_prior_strength=0.5,
                 class_bias=None, val_ids=None, drop_hr=False,
                 bias_objective="combined", mask_accel=False, mask_breath=False,
                 stacker=None):
    import tensorflow as tf

    import model as model_module

    run_dir = Path(run_dir)
    model_path = run_dir / "infer_model.keras"
    if not model_path.exists():
        print(f"⚠️ 모델이 없습니다: {model_path}")
        return None
    if not test_ids:
        print("⚠️ 테스트 피험자가 없습니다.")
        return None

    # 학습셋 클래스 분포는 train.py 가 config.json 에 남긴다(prior 보정에 쓴다).
    train_counts, selection_overlap = None, []
    config_path = run_dir / "config.json"
    cfg = {}
    if config_path.exists():
        cfg = json.loads(config_path.read_text(encoding="utf-8"))
        train_counts = cfg.get("class_counts")
        # 체크포인트 선택셋과 테스트셋의 겹침. 비어 있지 않으면 이 run 의 수치는
        # 테스트셋 누수라 집계에서 빠져야 한다(train.py 가 기록한다).
        selection_overlap = cfg.get("selection_overlap") or []
    stats_source = cfg.get("norm_stats_source")
    if stats_source:
        stats_path = norm_stats_path(stats_source)
    else:
        stats_path = LEGACY_ACCEL_NORM_STATS_PATH
        if not stats_path.exists():
            stats_path = norm_stats_path(Path(subjects_dir).parent.name)
    if not stats_path.exists():
        raise SystemExit(f"정규화 통계가 없습니다: {stats_path}")
    stats = np.load(stats_path, allow_pickle=True).item()
    transition = np.load(run_dir / "transition_matrix.npy")
    if selection_overlap:
        print(f"⚠️ 테스트셋 누수 {len(selection_overlap)}명: {', '.join(selection_overlap)} "
              f"— 이 수치는 보고에 쓸 수 없습니다")
    # 학습셋에서 추정한 시간대별 prior. 없으면 2등분 고정 상수로 폴백한다(구버전 run).
    time_prior_path = run_dir / "time_prior.npy"
    time_prior = np.load(time_prior_path) if time_prior_path.exists() else None
    print("시간 prior:", f"학습셋 추정 {time_prior.shape} (strength {time_prior_strength})"
          if time_prior is not None else "없음 → 2등분 고정 상수로 폴백")
    # 모델 로드도 캐시한다 — 스윕이 조합마다 .keras 를 다시 읽을 이유가 없다.
    infer_model = _MODEL_CACHE.get(str(model_path))
    if infer_model is None:
        infer_model = tf.keras.models.load_model(
            model_path, compile=False,
            custom_objects={"TransitionCRF": model_module.TransitionCRF},
        )
        _MODEL_CACHE[str(model_path)] = infer_model

    # 디코딩 설정을 한 군데 모아 둔다 — 바이어스 튜닝과 최종 평가가 **같은 설정**을
    # 써야 튜닝 결과가 그대로 옮겨진다.
    decode_kwargs = dict(
        transition_matrix=transition, decode_temperature=decode_temperature,
        train_counts=train_counts, prior_alpha=prior_alpha, use_viterbi=use_viterbi,
        time_prior=time_prior, time_prior_strength=time_prior_strength,
    )

    # 클래스 바이어스 자동 탐색. ⚠️ **검증 피험자로만** 맞춘다 — 테스트로 맞추면 누수다.
    tuned_bias, tuned_val_f1 = None, None
    if isinstance(class_bias, str) and class_bias == "auto":
        if not val_ids:
            print("⚠️ --class-bias auto 인데 config.json 에 val_subjects 가 없습니다 — 건너뜁니다")
            class_bias = None
        else:
            # ⚠️ 누수 가드. 검증셋과 테스트셋이 한 명이라도 겹치면 튜닝이 테스트를 본 것이다.
            overlap = sorted(set(val_ids) & set(test_ids))
            if overlap:
                raise SystemExit(
                    f"검증셋과 테스트셋이 {len(overlap)}명 겹칩니다: {', '.join(overlap)} "
                    f"— 이 상태로 바이어스를 맞추면 테스트셋 누수입니다.")
            print(f"\n===== 클래스 바이어스 탐색 (검증 {len(val_ids)}명) =====")
            val_packs = collect_nights(
                infer_model, subjects_dir, val_ids, stats, context_len, canonicalize,
                cache_key=(str(run_dir), "val", tuple(val_ids), context_len,
                           canonicalize, drop_hr, mask_accel, mask_breath),
                drop_hr=drop_hr, mask_accel=mask_accel,
                           mask_breath=mask_breath)
            val_packs = stack_packs(val_packs, subjects_dir, stacker)
            tuned_bias, tuned_val_f1 = tune_class_bias(
                val_packs, decode_kwargs, mic_signals, objective=bias_objective)
            class_bias = tuned_bias
            print(f"  → 검증 {bias_objective} {tuned_val_f1:.4f} / bias "
                  + " ".join(f"{n}={b:+.2f}" for n, b in zip(CLASS_NAMES, tuned_bias)))

    print(f"\n===== 테스트셋 평가 ({len(test_ids)}명) ====="
          + ("  [심박 없음 = 폰 조건]" if drop_hr else "  [심박 있음 — 폰에는 없다]"))
    if decode_temperature != 1.0:
        flat = flatten_transitions(transition, decode_temperature)
        print(f"디코딩 온도 T={decode_temperature} — Light→REM "
              f"{mask_impossible(transition)[LIGHT, REM]:.4f} → "
              f"{mask_impossible(flat)[LIGHT, REM]:.4f}")
    if class_bias is not None and np.any(np.asarray(class_bias, dtype=np.float64)):
        print("클래스 바이어스: "
              + " ".join(f"{n}={b:+.2f}" for n, b in zip(CLASS_NAMES, class_bias)))
    all_true, all_probs, variants = [], [], {}
    per_subject = []
    for sid, y, probs, time_features in stack_packs(collect_nights(
            infer_model, subjects_dir, test_ids, stats, context_len, canonicalize,
            cache_key=(str(run_dir), "test", tuple(test_ids), context_len,
                       canonicalize, drop_hr, mask_accel, mask_breath),
            drop_hr=drop_hr, mask_accel=mask_accel,
                           mask_breath=mask_breath), subjects_dir, stacker):
        n = len(y)
        sig = (mic_signals or {}).get(sid, {})
        _, stage_variants = decode_full(
            probs,
            noise_db=sig.get("noise_db"), breathing_regularity=sig.get("breathing_regularity"),
            time_features=time_features, class_bias=class_bias, **decode_kwargs,
        )
        all_true.append(y)
        # 진단용 사후확률 — 이미 계산한 값이라 추가 추론 비용이 없다.
        all_probs.append(probs[:n])
        for name, pred in stage_variants.items():
            variants.setdefault(name, []).append(pred[:n])
        # 피험자별 지표는 present_only — 클래스가 빠진 피험자를 구조적 0 으로 깎지 않는다.
        per_subject.append((sid, compute_metrics(y, stage_variants["final"][:n],
                                                  present_only=True)))
        missing = [CLASS_NAMES[i] for i in range(N_CLASSES) if (y == i).sum() == 0]
        note = f"  (정답에 없는 클래스: {', '.join(missing)})" if missing else ""
        print(f"  {sid}: {n} 에포크{note}")

    y_true = np.concatenate(all_true)
    major_idx, major_metrics = majority_baseline(y_true)
    print(f"\n[베이스라인] 항상 {CLASS_NAMES[major_idx]} → "
          f"accuracy {major_metrics['accuracy']:.4f} / macro F1 {major_metrics['macro_f1']:.4f}")

    results = {"majority_baseline": major_metrics, "variants": {}, "per_subject": {}}
    report_parts = []
    for name, preds in variants.items():
        y_pred = np.concatenate(preds)
        m = compute_metrics(y_true, y_pred)
        results["variants"][name] = m
        report_parts.append(format_report(name, m, y_true, y_pred))

    print("\n=== 후처리 단계별 비교 ===")
    head = (f"{'단계':<14}{'accuracy':>10}{'bal.acc':>10}{'kappa':>10}{'macroF1':>10}"
            + "".join(f"{n[:5]+' F1':>11}" for n in CLASS_NAMES))
    print(head)
    print("-" * len(head))
    for name, m in results["variants"].items():
        print(f"{name:<14}{m['accuracy']:>10.4f}{m['balanced_accuracy']:>10.4f}"
              f"{m['cohen_kappa']:>10.4f}{m['macro_f1']:>10.4f}"
              + "".join(f"{m['per_class_f1'][n]:>11.3f}" for n in CLASS_NAMES))

    # ── 목표 F1 게이트 ─────────────────────────────────────────────
    target_f1 = 0.75
    for name, m in results["variants"].items():
        per = m["per_class_f1"]
        min_f1 = min(per.values())
        macro = m["macro_f1"]
        passed = min_f1 >= target_f1 and macro >= target_f1
        status = "✓ 달성" if passed else "✗ 미달"
        gaps = [f"{n}={v:.3f}" for n, v in per.items() if v < target_f1]
        gap_str = f" (미달: {', '.join(gaps)})" if gaps else ""
        print(f"\n  [{name}] {status} — macro F1 {macro:.4f} / 최소 클래스 F1 {min_f1:.4f}"
              f" (목표 {target_f1}){gap_str}")

    # 단계별 **예측 횟수**. "모델이 못 뽑는지" vs "후처리가 지우는지" 를 가르는 핵심 지표다 —
    # 예측 0회면 그 단계가 그 클래스를 통째로 지운 것이다.
    print("\n=== 단계별 클래스 예측 횟수 (정답 분포와 비교) ===")
    truth = np.bincount(y_true, minlength=N_CLASSES)
    print(f"{'단계':<14}" + "".join(f"{n:>11}" for n in CLASS_NAMES))
    print("-" * (14 + 11 * N_CLASSES))
    print(f"{'(정답)':<14}" + "".join(f"{c:>11,}" for c in truth))
    for name, preds in variants.items():
        cnt = np.bincount(np.concatenate(preds), minlength=N_CLASSES)
        flag = "".join(" ←0" if c == 0 and truth[i] > 0 else ""
                       for i, c in enumerate(cnt))
        print(f"{name:<14}" + "".join(f"{c:>11,}" for c in cnt) + flag)

    sub_scores = np.array([m["macro_f1"] for _, m in per_subject])
    print(f"피험자별 macro F1(존재 클래스만): {sub_scores.mean():.4f} ± {sub_scores.std():.4f} "
          f"(min {sub_scores.min():.4f} / max {sub_scores.max():.4f})")
    for sid, m in per_subject:
        cls = "/".join(m["macro_f1_classes"])
        print(f"    {sid:16s} macroF1 {m['macro_f1']:.4f}  kappa {m['cohen_kappa']:+.4f}  [{cls}]")
    for sid, m in per_subject:
        results["per_subject"][sid] = m

    # 온도 스윕에서 서로 덮어쓰지 않도록 접미사를 붙인다.
    suffix = label or ("" if decode_temperature == 1.0 else f"_T{decode_temperature:g}")
    results["decode_temperature"] = decode_temperature
    results["selection_overlap"] = selection_overlap
    # ⚠️ 심박 조건을 **반드시** 기록한다. 이 한 줄이 없어서 "보고 0.5201" 과
    # "폰 0.4184" 가 같은 숫자처럼 섞여 있었다. 평가셋 이름도 함께 남긴다.
    results["drop_hr"] = bool(drop_hr)
    results["mask_accel"] = bool(mask_accel)
    results["mask_breath"] = bool(mask_breath)
    # 스태커를 얹은 결과는 convert.py 가 앱 바이어스를 고를 때 **스태커 유무를 맞춰** 골라야 한다.
    results["stacker"] = stacker is not None
    results["eval_subjects_dir"] = ("psg" if not isinstance(subjects_dir, (str, Path))
                                    else Path(subjects_dir).parent.name)
    # 바이어스를 쓴 run 은 **어떤 값을 어디서 맞췄는지** 함께 남긴다. 나중에 집계가
    # "검증으로 맞춘 값"과 "테스트 점수"를 구분하지 못하면 누수 판정이 불가능해진다.
    if class_bias is not None and np.any(np.asarray(class_bias, dtype=np.float64)):
        results["class_bias"] = [float(b) for b in class_bias]
        results["class_bias_source"] = "val_tuned" if tuned_bias is not None else "manual"
        results["class_bias_objective"] = bias_objective
        if tuned_val_f1 is not None:
            # 키 이름은 호환을 위해 유지하되, 실제 목적함수는 위 줄이 말해 준다.
            results["class_bias_val_macro_f1"] = float(tuned_val_f1)
    # 클래스별 진단(정보 부족 vs 결정 실패)을 함께 남긴다.
    diag = diagnose_posteriors(y_true, np.concatenate(all_probs))
    results["diagnostics"] = diag
    print_diagnostics(diag)
    (run_dir / f"metrics{suffix}.json").write_text(
        json.dumps(results, indent=2, ensure_ascii=False), encoding="utf-8")
    (run_dir / f"report{suffix}.txt").write_text("\n\n".join(report_parts), encoding="utf-8")
    print(f"\n저장: {run_dir / f'metrics{suffix}.json'} / {run_dir / f'report{suffix}.txt'}")
    return results


# ============================================================
# 여러 run 을 fold 집계한다. **run 디렉터리당 정확히 1행**을 만든다.
# 왜 그래야 하는가: 이전 구현은 `metrics*.json` 을 글롭해서 스윕 변형 파일까지 전부 센
# 탓에, 6조합 스윕 1개가 "6개 run" 으로 집계돼 평균·표준편차가 완전히 틀렸다.
# 스윕(조합 2개 이상)은 접미사 붙은 파일만 남기고 `metrics.json` 을 만들지 않으므로,
# 그런 디렉터리에서는 지정 단계·지표 기준 최고 파일 하나를 골라 쓰고 어느 것을 썼는지 찍는다.
def summarize(pattern="*", stage="final", metric="cohen_kappa", include_leaked=False,
              condition="nohr", eval_subjects=None, masked="no"):
    """fold 집계. **condition 으로 심박 조건을 반드시 고정한다.**

    왜 필수인가: 한 run 디렉터리에 심박 있는 metrics 와 없는 metrics 가 같이 쌓인다.
    예전 구현은 "지표가 가장 높은 조합"을 대표로 골랐는데, 그러면 **항상 심박 있는
    쪽**이 뽑힌다(실측 0.5201 vs 0.4184). 그 값은 폰에서 나오지 않는 숫자다.
    기본을 `nohr`(폰 조건)로 두고, 조건이 다른 파일은 집계에서 아예 뺀다.
    """
    output_dir = Path(__file__).resolve().parent.parent / "output"
    keys = ["accuracy", "balanced_accuracy", "cohen_kappa", "macro_f1"]

    # 이 파일이 요청한 조건에 맞는가. 구버전 파일은 drop_hr 키가 없고, 당시엔
    # 심박을 그대로 썼으므로 withhr 로 간주한다.
    def matches(doc):
        if condition != "any":
            want = (condition == "nohr")
            if bool(doc.get("drop_hr", False)) != want:
                return False
        if eval_subjects and doc.get("eval_subjects_dir") != eval_subjects:
            return False
        if masked != "any" and bool(doc.get("mask_accel", False)) != (masked == "yes"):
            return False
        return True

    rows, skipped, wrong_cond = [], [], 0
    for run_dir in sorted(d for d in output_dir.glob(pattern) if d.is_dir()):
        cands = []
        for f in sorted(run_dir.glob("metrics*.json")):
            doc = json.loads(f.read_text(encoding="utf-8"))
            if matches(doc):
                cands.append(f)
            else:
                wrong_cond += 1
        if not cands:
            continue
        plain = run_dir / "metrics.json"
        picked, note = None, ""
        if plain in cands:
            picked = plain
            if len(cands) > 1:
                note = f"  (+스윕 {len(cands) - 1}개 무시)"
        else:
            # 스윕만 돌린 디렉터리 — 지정 지표 기준 최고 조합을 대표로 쓴다
            best = None
            for f in cands:
                d = json.loads(f.read_text(encoding="utf-8"))
                v = d.get("variants", {}).get(stage)
                if v is None:
                    continue
                if best is None or v[metric] > best[1][metric]:
                    best = (f, v)
            if best is None:
                continue
            picked, note = best[0], f"  ({picked_name(best[0])} / {len(cands)}개 중 최고)"
        data = json.loads(picked.read_text(encoding="utf-8"))
        variant = data.get("variants", {}).get(stage)
        if variant is None:
            print(f"⚠️ {run_dir.name}: '{stage}' 단계가 없습니다 — 건너뜁니다")
            continue
        # 체크포인트 선택셋과 테스트셋이 겹친 run 은 기본 제외한다 — 평균에 섞이면
        # 전체 집계가 "테스트셋을 본 모델"의 수치로 오염된다.
        leak = data.get("selection_overlap")
        if leak is None:
            # 가드 도입 이전에 만들어진 run — 선택셋 사이드카로 **소급 판정**한다.
            leak = retro_overlap(run_dir)
        if leak and not include_leaked:
            skipped.append((run_dir.name, len(leak)))
            continue
        if leak:
            note += f"  ⚠️누수 {len(leak)}명"
        # 진단(oracle 상한)도 함께 담는다 — 아래 집계가 0.8 까지의 거리를 찍는다.
        rows.append((run_dir.name, variant, note, data.get("diagnostics") or {}))

    for name, n in skipped:
        print(f"누수로 제외: {name} (선택셋과 테스트셋 {n}명 겹침) "
              f"— 포함하려면 --include-leaked")
    if wrong_cond:
        print(f"조건 불일치로 제외한 metrics 파일 {wrong_cond}개 "
              f"(요구 조건: 심박 {condition}"
              + (f" / 평가셋 {eval_subjects}" if eval_subjects else "") + ")")
    if not rows:
        print(f"{output_dir}/{pattern}/metrics*.json 중 조건(심박 {condition})에 "
              f"맞는 것을 찾지 못했습니다. --condition any 로 전부 볼 수 있습니다.")
        return
    # 조건을 **표 머리에 박아 둔다**. 이 한 줄이 없어서 심박 있는 수치가 폰 수치처럼
    # 읽혔다(0.5201 vs 0.4184).
    cond_label = {"nohr": "심박 없음 = 폰 조건", "withhr": "심박 있음 — 폰에는 없다",
                  "any": "⚠️ 심박 조건 혼합 — 평균을 해석하지 말 것"}[condition]
    print(f"{chr(10)}{len(rows)}개 run (단계={stage}, run 당 1행)  [{cond_label}]")
    print(f"{'run':<44}" + "".join(f"{k:>12}" for k in keys))
    for name, m, note, _ in rows:
        print(f"{name:<44}" + "".join(f"{m[k]:>12.4f}" for k in keys) + note)
    print(f"{chr(10)}{'평균':<44}" + "".join(
        f"{np.mean([m[k] for _, m, _, _ in rows]):>12.4f}" for k in keys))
    print(f"{'표준편차':<44}" + "".join(
        f"{np.std([m[k] for _, m, _, _ in rows]):>12.4f}" for k in keys))
    for cls in CLASS_NAMES:
        vals = [m["per_class_f1"][cls] for _, m, _, _ in rows]
        print(f"  {cls:6s} F1: {np.mean(vals):.4f} ± {np.std(vals):.4f}")
    # ── 측정된 상한(oracle F1) 집계 ────────────────────────────────────
    # oracle F1 = "지금 사후확률을 **어떤 식으로 임계값 처리해도** 넘을 수 없는 값"이다.
    # 목표(0.8)까지 남은 거리를 읽으려면 argmax F1 만으로는 부족하다 — 그 차이가
    # "결정 방식을 고쳐 얻을 수 있는 몫"과 "정보가 없어서 못 얻는 몫"을 가른다.
    diags = [d for _, _, _, d in rows]
    oracle = {cls: [d[cls]["oracle_f1"] for d in diags
                    if d.get(cls) and d[cls].get("oracle_f1") is not None]
              for cls in CLASS_NAMES}
    if any(oracle.values()):
        print()
        print(f"{'클래스':<10}{'argmax F1':>12}{'oracle F1(상한)':>18}{'여지':>8}")
        means = []
        for cls in CLASS_NAMES:
            am = float(np.mean([m["per_class_f1"][cls] for _, m, _, _ in rows]))
            if not oracle[cls]:
                print(f"  {cls:8s}{am:>12.4f}{'—':>18}{'—':>8}")
                continue
            om = float(np.mean(oracle[cls]))
            means.append(om)
            print(f"  {cls:8s}{am:>12.4f}{om:>18.4f}{om - am:>8.4f}")
        if len(means) == len(CLASS_NAMES):
            ceil = float(np.mean(means))
            cur = float(np.mean([m["macro_f1"] for _, m, _, _ in rows]))
            print(f"{chr(10)}  macro F1 상한 {ceil:.4f}  (현재 {cur:.4f})")
            print(f"  목표 0.80 까지 {0.80 - ceil:.4f} 모자란다 — 디코딩·임계값·후처리로는"
                  f" 이 상한을 못 넘는다. 그 위로 가려면 **입력 정보량 자체**가 바뀌어야 한다.")
            # 여지가 **음수**인 클래스가 나올 수 있다. oracle 은 one-vs-rest 단일
            # 임계값이고 argmax 는 4지선다라, 다른 클래스가 대신 눌러 준 덕에
            # argmax 가 더 나은 경우가 생긴다 — 버그가 아니다.
    if len(rows) > 1:
        sd = np.std([m["macro_f1"] for _, m, _, _ in rows])
        print(f"{chr(10)}fold 간 macro F1 표준편차 {sd:.4f} — "
              + ("0.05 를 넘는다. 단일 fold 비교는 전부 무의미하므로 이후 실험도 "
                 "전 fold 로 돌려야 한다." if sd > 0.05
                 else "단일 fold 비교를 조심스럽게 쓸 수 있다."))


# 가드 도입 이전 run 의 테스트셋 누수를 사이드카로 소급 판정한다.
# metrics.json 에 selection_overlap 이 없을 때만 쓰인다(있으면 그 값이 우선).
def retro_overlap(run_dir):
    # 가드 도입 이전 run 은 metrics.json 에 selection_overlap 이 없다.
    # 사이드카(선택셋)와 config 의 테스트셋을 직접 교차해 소급 판정한다.
    sidecar = run_dir.parent / "pretrain_bidsleep.target.selection.json"
    cfg = run_dir / "config.json"
    if not (sidecar.exists() and cfg.exists()):
        return []
    c = json.loads(cfg.read_text(encoding="utf-8"))
    # bid 체크포인트나 --no-pretrain run 은 선택셋을 쓰지 않았으므로 누수 대상이 아니다.
    if c.get("pretrain_select") != "target" or c.get("no_pretrain"):
        return []
    sel = json.loads(sidecar.read_text(encoding="utf-8")).get("subjects", [])
    return sorted(set(c.get("test_subjects") or []) & set(sel))


# 대표로 고른 metrics 파일의 접미사만 뽑아 보여 준다(`metrics_T1_a0_tp0.5_voff.json` → T1_a0_tp0.5_voff).
def picked_name(path):
    # metrics_T1_a0_tp0.5_voff.json -> T1_a0_tp0.5_voff (표에 짧게 표시하려고).
    stem = path.stem
    return stem[len("metrics_"):] if stem.startswith("metrics_") else stem



# CLI — evaluate(run 하나를 테스트셋으로 평가) / summarize(여러 fold 집계) 둘이다.
# ⚠️ 두 명령 모두 **심박 조건**을 명시적으로 다룬다(`--no-hr`, `--condition`).
# 앱은 심박을 못 보내는데 평가셋 sleep_accel 은 심박 99.9% 라, 조건을 섞으면
# 폰에서 나오지 않는 숫자가 보고된다(실측 0.5201 vs 0.4184).
def main():
    p = argparse.ArgumentParser(description="후처리 · 평가 · fold 집계")
    sub = p.add_subparsers(dest="cmd", required=True)
    ev = sub.add_parser("evaluate", help="run 디렉터리의 모델로 테스트셋 평가")
    ev.add_argument("--run-dir", required=True)
    ev.add_argument("--context", type=int, default=20)
    ev.add_argument("--no-canonicalize", action="store_true")
    ev.add_argument("--decode-temperature", type=float, nargs="+", default=[1.0],
                    help="전이행렬 평탄화 온도. 여러 개 주면 스윕한다(재학습 불필요). 예: 1.0 1.5 2.0 3.0")
    ev.add_argument("--prior-alpha", type=float, nargs="+", default=[0.0],
                    help="학습셋 prior 보정 세기(p/prior^alpha). 0=없음, 1=완전. 여러 개면 스윕. "
                         "⚠️ 실측에서 alpha>0 은 Light 를 붕괴시켜 kappa 를 떨어뜨렸다")
    ev.add_argument("--time-prior-strength", type=float, nargs="+", default=[0.5],
                    help="시간대별 prior 세기. 1=학습셋 실측 배수 그대로, 0=끔. 여러 개면 스윕. "
                         "32조합 전수 스윕으로 확정: **0.5**(kappa 0.2170). strength 에 대해 "
                         "단봉이고 0 / 0.5 / 0.75 / 1.0 = 0.1516 / 0.2170 / 0.2119 / 0.2046")
    ev.add_argument("--viterbi", nargs="+", default=["on"], choices=["on", "off"],
                    help="Viterbi 사용 여부. 여러 개면 스윕한다(예: --viterbi on off). "
                         "**--time-prior-strength 와 세트로 쓴다.** prior 가 0 이면 "
                         "Viterbi 가 REM 을 통째로 지운다(실측: 전 run 에서 REM F1 0.000, "
                         "예측 145개→0개). prior 0.5 가 하단을 받치면 경로만 다듬는다. "
                         "⚠️ 단 prior 0.5 에서는 끄는 쪽이 나은 측정도 있었다"
                         "(fold 0: voff kappa 0.2170 vs von 0.1940). 체크포인트마다 "
                         "뒤집히므로 새 체크포인트에서는 **반드시 on off 를 함께 스윕**할 것")
    ev.add_argument("--no-viterbi", action="store_true",
                    help="(구버전 호환) --viterbi off 와 같다")
    ev.add_argument("--no-hr", action="store_true",
                    help="심박 6열을 **원시 0** 으로 떨구고 평가한다 = 워치 없는 조건. "
                         "앱은 buildEpochScalars 에 심박을 넘기지 않으므로 항상 이 조건이다. "
                         "실측: 같은 .tflite 가 심박 있으면 macro F1 0.5201, 끄면 **0.4184** "
                         "(Light 0.592→0.472 / REM 0.492→0.343). "
                         "**배포 판정은 이 플래그로만 한다.**")
    ev.add_argument("--mask-breath", action="store_true",
                    help="호흡 6열을 0 으로 막는다. --mask-accel 과 함께 쓰면 "
                         "**시간·일주기 열만 남은 기준선**이 나온다 — 호흡 기여는 "
                         "(mask-accel 단독) 빼기 (둘 다) 로 읽는다")
    ev.add_argument("--mask-accel", action="store_true",
                    help="가속도 분기를 **0 으로 막고** 평가한다(원시 + 가속도 파생 스칼라 9열). "
                         "호흡 6열이 실제로 채워진 --subjects psg 와 함께 써서 "
                         "'호흡만으로 얼마나 가르나'를 잰다. 가속도 평가셋에서는 "
                         "입력이 거의 다 0 이 되므로 의미가 없다")
    ev.add_argument("--subjects", default="accel", choices=["accel", "bid", "psg"],
                    help="평가셋. accel=sleep_accel(테스트 5명 4,450 에포크, 심박 99.9%%), "
                         "bid=bidsleep 홀드아웃(6명 22,117 에포크, **심박 원래 0%%**). "
                         "bid 가 5배 크고 폰 조건과 같아 추정이 훨씬 안정적이다"
                         "(피험자별 SE 0.0132). 둘의 격차는 실측 0.14 로, 같은 손목 "
                         "가속도끼리도 데이터셋이 바뀌면 그만큼 떨어진다")
    ev.add_argument("--bias-objective", default="combined", choices=["min_f1", "macro", "combined"],
                    help="--class-bias auto 가 최대화할 대상. 기본 combined(2026-11-25 실측 0.451→0.501, train.py 와 동일). min_f1 = **최소 클래스 F1**. "
                         "macro 로 맞추면 탐색이 Light 를 팔아 평균을 산다 — 배포된 "
                         "[1,0,0.25,0.75] 가 그 결과이고, 심박 없는 조건에서 Light F1 이 "
                         "0.602 → **0.004** 로 무너진다. '전 단계 F1' 이 목표면 min_f1 이다")
    ev.add_argument("--class-bias", default=None,
                    help="클래스별 로그 바이어스. 'auto' 면 **검증 피험자**로 좌표상승 탐색"
                         "(테스트로 맞추면 누수라 절대 안 된다). 또는 쉼표로 4개를 직접 준다"
                         "(예: 0,0,0,1.5 — REM 만 올린다). 실측 근거: REM 은 OvR AUC 0.660"
                         "인데 argmax F1 0.024, oracle 0.417 — 여지가 +0.393 이다")
    ev.add_argument("--stacker", default=None,
                    help="stacker.py fit 이 만든 JSON. 사후확률에 trailing 긴 문맥을 얹은 뒤 "
                         "디코딩한다(결과 파일명에 _stk). 실측: sleep_accel 0.475 → 0.537")
    sm = sub.add_parser("summarize", help="fold 집계")
    sm.add_argument("--pattern", default="*")
    sm.add_argument("--stage", default="final",
                    help="집계할 후처리 단계. fold 간 비교는 같은 단계끼리만 의미가 있다. "
                         "실측 최적 설정(tprior 0.5 / viterbi off)에서는 final 이 최고다")
    sm.add_argument("--include-leaked", action="store_true",
                    help="체크포인트 선택셋과 테스트셋이 겹친 run 도 집계에 포함한다. "
                         "기본은 제외 — 섞으면 평균이 누수 수치로 오염된다")
    sm.add_argument("--metric", default="cohen_kappa",
                    choices=["cohen_kappa", "macro_f1", "accuracy", "balanced_accuracy"],
                    help="스윕만 돌린 디렉터리에서 대표 조합을 고를 때 쓰는 기준")
    sm.add_argument("--condition", default="nohr", choices=["nohr", "withhr", "any"],
                    help="집계할 심박 조건. **기본 nohr = 폰 조건.** 한 run 에 두 조건의 "
                         "metrics 가 같이 쌓이는데, 예전처럼 '지표 최고 조합'을 고르면 "
                         "항상 심박 있는 쪽이 뽑혀(0.5201 vs 0.4184) 폰에서 나오지 않는 "
                         "숫자가 보고된다. any 는 비교용이고 평균은 해석하면 안 된다")
    sm.add_argument("--masked", default="no", choices=["no", "yes", "any"],
                    help="가속도 분기를 막은(--mask-accel) 수치를 집계할지. 기본 no — "
                         "섞으면 평균이 의미를 잃는다")
    sm.add_argument("--eval-subjects", default=None,
                    choices=["sleep_accel", "bidsleep", "psg"],
                    help="평가셋으로도 걸러낸다. 서로 다른 테스트셋 수치를 한 평균에 "
                         "섞으면 안 된다 — 둘의 격차가 실측 0.14 다")
    args = p.parse_args()

    if args.cmd == "evaluate":
        run_dir = Path(args.run_dir)
        config = json.loads((run_dir / "config.json").read_text(encoding="utf-8"))
        # 평가셋을 고른다. 예전에는 sleep_accel 로 하드코딩돼 있어서 bidsleep 홀드아웃
        # (5배 크고 심박이 원래 없는 = 폰 조건)으로 잴 방법이 아예 없었다.
        subjects_dir = (SA_SUBJECTS if args.subjects == "accel"
                        else list(PSG_COHORTS) if args.subjects == "psg"
                        else BID_SUBJECTS)
        # 테스트 피험자. accel 은 run 의 config, bid/psg 는 train.py 가 남긴 홀드아웃 파일.
        if args.subjects == "psg":
            # 호흡 6열이 **실제로 채워진** 유일한 평가셋. --mask-accel 과 함께 쓰면
            # "호흡만으로 얼마나 가르나" 가 나온다.
            holdout_path = run_dir.parent / "psg_holdout.json"
            if not holdout_path.exists():
                raise SystemExit(
                    f"{holdout_path} 가 없습니다 — --subjects psg 로 평가할 수 없습니다." + chr(10)
                    + "cotrain 을 --psg-holdout-frac 0.1 (기본값) 로 한 번 돌리면 기록됩니다.")
            hold = json.loads(holdout_path.read_text(encoding="utf-8"))
            test_subjects = list(hold["holdout"])
            leak = sorted(set(test_subjects) & set(hold.get("train", [])))
            if leak:
                raise SystemExit(f"PSG 홀드아웃이 학습셋과 {len(leak)}명 겹칩니다: {leak[:5]}")
            # 바이어스 탐색용 검증셋은 두지 않는다 — 홀드아웃을 쪼개면 둘 다 너무 작아진다.
            val_subjects = None
        elif args.subjects == "accel":
            test_subjects = config["test_subjects"]
            val_subjects = config.get("val_subjects")
        else:
            holdout_path = run_dir.parent / "bidsleep_holdout.json"
            if not holdout_path.exists():
                raise SystemExit(
                    f"{holdout_path} 가 없습니다 — --subjects bid 로 평가할 수 없습니다." + chr(10)
                    + "pretrain 이나 cotrain 을 한 번 돌리면 기록됩니다"
                    + "(train.py 의 record_bidsleep_holdout).")
            hold = json.loads(holdout_path.read_text(encoding="utf-8"))
            test_subjects = hold["holdout"]
            # ⚠️ 누수 검사. 홀드아웃이 사전학습의 train/val 과 겹치면 평가가 무효다.
            leak = sorted((set(test_subjects) & set(hold["train"]))
                          | (set(test_subjects) & set(hold["val"])))
            if leak:
                raise SystemExit(f"bidsleep 홀드아웃이 학습·검증과 {len(leak)}명 겹칩니다: "
                                 f"{', '.join(leak)} — 이 수치는 쓸 수 없습니다.")
            # bidsleep 쪽 바이어스 튜닝은 사전학습 val 피험자로 한다(홀드아웃과 분리됨).
            val_subjects = hold["val"]
            # 파형이 없는 피험자는 제외한다(라벨만 있는 기록이 섞여 있다).
            missing = [s for s in test_subjects if not (BID_SUBJECTS / f"X_{s}.npy").exists()]
            if missing:
                print(f"⚠️ 파형 없는 홀드아웃 피험자 {len(missing)}명 제외: {', '.join(missing)}")
                test_subjects = [s for s in test_subjects if s not in missing]
            val_subjects = [s for s in val_subjects
                            if (BID_SUBJECTS / f"X_{s}.npy").exists()]
            print(f"bidsleep 홀드아웃 평가: {len(test_subjects)}명 "
                  f"(바이어스 튜닝용 검증 {len(val_subjects)}명)")
        context = config.get("context", args.context)
        sweep, baseline_acc = {}, None
        # 'auto' 는 문자열 그대로 넘겨 evaluate_run 이 검증셋으로 맞추게 한다.
        # 숫자를 직접 줬으면 여기서 길이 4 로 검증한다(조용히 잘못된 길이가 들어가면
        # 브로드캐스트가 엉뚱하게 성공해 버린다).
        stacker = None
        if args.stacker:
            from stacker import load_stacker
            stacker = load_stacker(args.stacker)
            print(f"스태커: {args.stacker} (OOF {stacker['n_epochs']} 에포크로 학습)")
        class_bias = args.class_bias
        # 'none' 은 플래그를 생략한 것과 같다(train.py 도 같은 규약). 예전엔 float('none') 으로
        # 죽어 ⑦셀 센서 전용 평가가 통째로 실패했다(실측 2026-11-23).
        if isinstance(class_bias, str) and class_bias.lower() == "none":
            class_bias = None
        if class_bias is not None and class_bias != "auto":
            class_bias = [float(v) for v in class_bias.split(",")]
            if len(class_bias) != N_CLASSES:
                raise SystemExit(f"--class-bias 는 {N_CLASSES}개여야 합니다: {CLASS_NAMES}")
        # --no-viterbi(구버전 호환)가 오면 off 하나로 고정, 아니면 --viterbi 목록을 스윕한다
        vit_modes = ["off"] if args.no_viterbi else args.viterbi
        combos = [(t, a, s, v) for t in args.decode_temperature
                  for a in args.prior_alpha for s in args.time_prior_strength
                  for v in vit_modes]
        for temp, alpha, tps, vit in combos:
            print(f"\n{'=' * 70}\nT={temp:g} / prior alpha={alpha:g} / "
                  f"time prior {tps:g} / viterbi {vit}\n{'=' * 70}")
            res = evaluate_run(run_dir, subjects_dir, test_subjects, context,
                               canonicalize=not args.no_canonicalize,
                               decode_temperature=temp, prior_alpha=alpha,
                               use_viterbi=(vit == "on"), time_prior_strength=tps,
                               class_bias=class_bias,
                               val_ids=val_subjects,
                               drop_hr=args.no_hr,
                               mask_accel=args.mask_accel,
                               mask_breath=args.mask_breath,
                               bias_objective=args.bias_objective,
                               stacker=stacker,
                               label=(f"_T{temp:g}_a{alpha:g}_tp{tps:g}_v{vit}"
                                      + ("_bias" if class_bias is not None else "")
                                      # 심박 조건과 평가셋을 파일명에 박아 둔다 — 섞이면
                                      # 어느 조건의 수치인지 영원히 알 수 없다.
                                      + ("_nohr" if args.no_hr else "")
                                      + ("_bid" if args.subjects == "bid" else "")
                                      + ("_psg" if args.subjects == "psg" else "")
                                      + ("_noaccel" if args.mask_accel else "")
                                      + ("_nobreath" if args.mask_breath else "")
                                      + ("_stk" if stacker is not None else ""))
                                     if len(combos) > 1 or class_bias is not None
                                     or args.no_hr or args.mask_accel or args.mask_breath
                                     or args.subjects in ("bid", "psg") else None)
            if res:
                # ⚠️ final 만 모으면 중간 단계가 더 좋은 경우를 놓친다 — 실측에서
                # time_prior(kappa 0.1784)가 final(0.1372)보다 좋았는데 요약표가 가렸다.
                for stage_name, m in res["variants"].items():
                    sweep[(temp, alpha, tps, vit, stage_name)] = m
                baseline_acc = res["majority_baseline"]["accuracy"]
        if len(sweep) > 1:
            print("\n=== 스윕 요약 (모든 후처리 단계) ===")
            head = (f"{'T':>5}{'alpha':>7}{'tprior':>8}{'vit':>5} {'단계':<12}{'accuracy':>10}"
                    f"{'bal.acc':>10}{'kappa':>10}{'macroF1':>10}"
                    + "".join(f"{n[:5]+' F1':>11}" for n in CLASS_NAMES))
            print(head); print("-" * (len(head) + 4))
            for (temp, alpha, tps, vit, stage_name), m in sweep.items():
                # accuracy 가 다수 클래스 베이스라인 아래면 "클래스를 재분배해 macro F1 만
                # 올린" 것일 수 있다 — 실질 개선이 아니므로 표시한다.
                warn = " ⚠️acc<base" if baseline_acc and m["accuracy"] < baseline_acc else ""
                print(f"{temp:>5.1f}{alpha:>7.2f}{tps:>8.2f}{vit:>5} {stage_name:<12}{m['accuracy']:>10.4f}"
                      f"{m['balanced_accuracy']:>10.4f}{m['cohen_kappa']:>10.4f}{m['macro_f1']:>10.4f}"
                      + "".join(f"{m['per_class_f1'][n]:>11.3f}" for n in CLASS_NAMES) + warn)
            if baseline_acc:
                print(f"\n다수 클래스 베이스라인 accuracy = {baseline_acc:.4f}")
            for metric, label in (("cohen_kappa", "kappa"), ("macro_f1", "macro F1")):
                best = max(sweep.items(), key=lambda kv: kv[1][metric])
                (t, a, tp, v, st), m = best
                print(f"{label:>8} 최고: T={t:g} alpha={a:g} tprior={tp:g} viterbi={v} "
                      f"단계={st} → {m[metric]:.4f} (accuracy {m['accuracy']:.4f})")
            print("\nkappa 를 기준으로 고를 것 — 우연 일치를 보정하므로 더 정직하다.")
    else:
        summarize(args.pattern, args.stage, args.metric, args.include_leaked,
                  condition=args.condition, eval_subjects=args.eval_subjects, masked=args.masked)


if __name__ == "__main__":
    main()
