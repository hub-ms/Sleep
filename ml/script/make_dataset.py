"""원본 데이터 → 학습용 .npy 생성.

출력(피험자 1명당, `<소스>/subjects/` 에 저장):
  X_<sid>.npy  (N, 1500, 4) float32  — 원시 가속도 x/y/z + tilt. 분기 A(Multi-Scale CNN) 입력
  S_<sid>.npy  (N, 19) float32        — 에포크 스칼라 특징. 분기 B 입력 (N_SCALARS=19)
  y_<sid>.npy  (N,)          int32    — 수면 단계 0=Wake 1=Light 2=Deep 3=REM
  h_<sid>.npy  (N,)          float32  — 심박(BPM) **보조 학습 타깃**. 없으면 NaN

왜 X 와 S 를 나누는가: 이전 설계는 7채널을 모두 (1500,) 로 펼쳐 저장했는데, 그중
activity_variability/activity_trend/time_feature 3개는 **에포크 안에서 상수**라 1500번
복제된 중복이었다(실측: 에포크 내 상수 비율 100%). 입력 텐서의 43%가 같은 값의 반복이었고
CNN 첫 레이어가 그 전부를 컨볼루션했다. 스칼라는 스칼라로 넣는다.

심박은 이제 **입력이다**(2026-11-02). 예전에는 "앱에 심박 센서가 없으니 입력에 넣으면
train/serve skew 가 된다"는 이유로 보조 타깃으로만 썼는데, 실측해 보니 스칼라
`hr_var5` 하나가 Deep 0.775 / REM 0.698 (OvR AUC) 로 **모델 전체(0.725 / 0.660)를
이긴다**. 버리기에는 너무 큰 신호다.

skew 는 **결측 마스킹**으로 푼다 — `hr_available` 플래그를 함께 두고, 학습에서
`train.py --hr-dropout` 이 창 단위로 심박을 통째로 꺼 모델이 심박 없이도 동작하게
강제한다. 폰은 세 열을 0 으로 보내는데 그게 드롭아웃된 창과 **정규화 후 값까지 같다**
(실측 확인). 심박이 0% 인 bidsleep 168,695 에포크도 그대로 사전학습에 남는다.
보조 회귀 타깃(`--hr-weight`)은 순환이 되므로 기본 0 으로 껐다.

mne 의존성이 없다(sleep_edf 는 라벨만 쓰므로 기존 y_EDF_*.npy 를 그대로 재사용).
"""
import argparse
import json
import shutil
from collections import deque
from datetime import datetime, timedelta
from pathlib import Path
from zoneinfo import ZoneInfo

import numpy as np
from scipy import signal
from scipy.io import loadmat

from preprocess import (
    BREATH_QUALITY_IDX,
    CLASS_NAMES,
    EPOCH_SEC,
    HR_AVAILABLE_IDX,
    HR_SCALAR_IDX,
    N_BREATH,
    N_CLASSES,
    N_HR_COLUMNS,
    N_PSG_SCALARS,
    N_SCALARS,
    RAW_CHANNELS,
    SAMPLE_RATE,
    SCALAR_NAMES,
    TIME_FEATURE_SPAN_SEC,
    WINDOW,
    activity_magnitude,
    causal_trend_variability,
    epoch_activity,
    LOOKBACK_3MIN,
    LOOKBACK_5MIN,
    accel_breath_features,
    build_breath_features,
    build_epoch_scalars,
    build_hr_scalars,
    build_psg_scalars,
    causal_time_feature,
    compute_tilt,
)

BASE_DIR = Path(__file__).resolve().parent.parent
DATA_DIR = BASE_DIR / "data"

SLEEP_ACCEL_DIR = DATA_DIR / "sleep_accel"
BIDSLEEP_DIR = DATA_DIR / "bidsleep"
WISDM_DIR = DATA_DIR / "wisdm"
EDF_DIR = DATA_DIR / "sleep_edf"
BOAS_DIR = DATA_DIR / "boas"

# 원본 라벨 코드 → 4클래스. Light 는 N1+N2 병합(`시계열 신경망…EEG` 논문과 같은 정의).
SLEEP_ACCEL_LABEL_MAP = {0: 0, 1: 1, 2: 1, 3: 2, 5: 3}
BIDSLEEP_LABEL_MAP = {0: 0, 1: 1, 2: 1, 3: 2, 4: 3}

# ── BOAS (Bitbrain Open Access Sleep, OpenNeuro ds005555) ──────────────────
#
# 왜 넣는가: **호흡 학습이 가능한 유일하게 싼 공개 데이터**다. 흉·복부 호흡벨트
# (PSG_THOR / PSG_ABD)가 256Hz 로 들어 있고 30초 AASM 라벨이 3인 전문가 합의다.
# 보유 sleep_edf 는 호흡이 1Hz(SC) 또는 없음(ST)이라 주기 SD·진폭 CV 를 못 만든다.
# 라이선스 CC0, S3 에서 인증 없이 내려받힌다(PSG 기록당 약 155MB).
#
# ⚠️ 128 기록 중 호흡벨트가 있는 건 **62개**다(top-level channels.tsv 의 PSG_BELTS 열).
# 나머지 66개는 벨트가 없어 호흡 6열이 0 + quality 0 으로 남는다 — 게이트가 지우므로
# 넣어도 해롭지 않고 PSG 분기 학습량은 늘어난다.
#
# 단계 코드는 README 가 정의한다(추측하면 안 된다 — 시퀀스만 보면 틀린다):
#   0=Wake, 1=N1, 2=N2, 3=N3, 4=REM, 8=PSG 연결 끊김(사람 스코어), -2=아티팩트(AI 스코어)
BOAS_STAGE_MAP = {0: 0, 1: 1, 2: 1, 3: 2, 4: 3}
# 원시 4채널로 쓸 PSG 채널. sleep_edf(Fpz-Cz / Pz-Oz / EOG / EMG)와 **같은 역할 순서**로
# 맞춘다 — 같은 psg_ 분기 인코더를 쓰므로 채널 의미가 어긋나면 안 된다.
BOAS_PSG_CHANNELS = ["PSG_C3", "PSG_O1", "PSG_EOG", "PSG_EMG"]
# 호흡벨트. 둘 다 흉곽 변위 계열이라 평균해서 쓴다(한쪽만 있으면 있는 쪽).
BOAS_BELT_CHANNELS = ["PSG_THOR", "PSG_ABD"]

RECSTART_FORMATS = ["%Y-%m-%d %H:%M:%S", "%d-%b-%Y %H:%M:%S", "%Y-%m-%dT%H:%M:%S"]

# WISDM 2019년판 폰 가속도계의 원래 샘플링 주기와 에포크 채택 기준.
WISDM_NATIVE_HZ = 20
MIN_EPOCH_COVERAGE_RATIO = 0.5
# ⚠️ WISDM 은 m/s² 로 저장돼 있다(실측 accel_y mean +7.99, 범위 ±19). sleep_accel/bidsleep 은
# g 단위(±3.9). 변환 없이 사전학습하면 9.8배 스케일 차 때문에 인코더 가중치가 오히려 방해가
# 된다 — 이전 파이프라인에서 누락됐던 부분이다.
MS2_TO_G = 1.0 / 9.80665


# 불규칙 샘플링 신호를 균일 50Hz 에포크 그리드로 선형보간한다.
def resample_to_grid(t_src, values, t_grid):
    if len(t_src) < 2:
        fill = values[0] if len(values) else 0.0
        return np.full(len(t_grid), fill, dtype=np.float32)
    # 불규칙한 센서 타임스탬프를 균일 그리드로 선형보간한다 —
    # 학습은 50Hz 고정 격자를 전제하므로 여기서 맞춰 둔다.
    return np.interp(t_grid, t_src, values).astype(np.float32)


# 컬럼 수가 깨진 행을 건너뛰며 텍스트 수치 파일을 읽는다(Apple Watch 원본에 깨진 줄이 섞여 있다).
def robust_loadtxt(path, ncols, delimiter=None, skiprows=0):
    # ⚠️ np.loadtxt 는 줄 하나만 깨져도 전체가 실패한다. 먼저 빠른 경로로 시도하고,
    # 실패하거나 열 수가 다르면 아래에서 줄 단위로 파싱하며 잘못된 줄만 버린다.
    try:
        arr = np.loadtxt(path, delimiter=delimiter, skiprows=skiprows, ndmin=2)
        if arr.shape[1] == ncols:
            return arr
    except Exception:
        pass

    rows, n_bad = [], 0
    with open(path, "r") as f:
        for i, line in enumerate(f):
            if i < skiprows:
                continue
            line = line.strip()
            if not line:
                continue
            parts = [p for p in (line.split(delimiter) if delimiter else line.split()) if p != ""]
            if len(parts) != ncols:
                n_bad += 1
                continue
            try:
                rows.append([float(p) for p in parts])
            except ValueError:
                n_bad += 1
    if n_bad:
        print(f"  경고: {path.name} 에서 형식이 깨진 행 {n_bad}개를 건너뜀")
    return np.array(rows, dtype=np.float64) if rows else np.empty((0, ncols), dtype=np.float64)


# 한 에포크 구간 [t_start, t_start+30) 의 심박 중앙값을 구한다. 샘플이 없으면 NaN.
def heart_rate_for_epoch(t_hr, bpm, t_start):
    # 이 에포크(30초) 구간에 들어오는 심박 샘플 범위를 이진탐색으로 찾는다.
    lo = int(np.searchsorted(t_hr, t_start, side="left"))
    hi = int(np.searchsorted(t_hr, t_start + EPOCH_SEC, side="right"))
    if hi <= lo:
        return np.nan
    return float(np.median(bpm[lo:hi]))


# 한 에포크의 (1500, 4) 원시 채널과 활동량 평균을 만든다. 모든 로더가 공유하는 조립부.
def build_epoch_raw(t_seg, x_seg, y_seg, z_seg, t_grid):
    xg = resample_to_grid(t_seg, x_seg, t_grid)
    yg = resample_to_grid(t_seg, y_seg, t_grid)
    zg = resample_to_grid(t_seg, z_seg, t_grid)
    # (1500, 4) = x, y, z, tilt. tilt 는 에포크 평균 대비 편차라 자세와 무관하다.
    raw = np.column_stack([xg, yg, zg, compute_tilt(xg, yg, zg)]).astype(np.float32)
    # 반송파는 **리샘플된 격자의 tilt** 에서 뽑는다(preprocess.epoch_activity).
    # 예전에는 원시 구간의 mean(|a|) 였는데 중력에 지배돼 사실상 상수였다.
    return raw, epoch_activity(raw)


# Apple Watch Sleep-Accel 한 명을 읽어 (X, S, y, h) 를 만든다. 주 데이터셋.
def load_sleep_accel_subject(subject_id):
    motion_path = SLEEP_ACCEL_DIR / "motion" / f"{subject_id}_acceleration.txt"
    label_path = SLEEP_ACCEL_DIR / "labels" / f"{subject_id}_labeled_sleep.txt"
    hr_path = SLEEP_ACCEL_DIR / "heart_rate" / f"{subject_id}_heartrate.txt"
    if not (motion_path.exists() and label_path.exists()):
        return None

    motion = robust_loadtxt(motion_path, ncols=4)
    raw_labels = np.loadtxt(label_path, ndmin=2)
    if motion.shape[0] < 2 or len(raw_labels) == 0:
        return None

    # 가속도 타임스탬프는 라벨과 **같은 기준(PSG 시작 = 0초)** 이다. 평행이동하지 않는다.
    #
    # ⚠️ 실측 사고(2026-11-23): 예전엔 가속도 마지막 시각을 라벨 마지막 onset 에 맞춰
    # 평행이동했다. 워치는 PSG 가 끝난 뒤에도 기록하므로 이동량이 피험자마다 0.3~134분
    # (중앙값 약 18분)이었고, 모든 에포크가 그만큼 라벨과 어긋났다. 30초 움직임 표준편차의
    # 피험자별 Wake AUC 가 이동 시 0.52(찬스) → 이동 없음 0.756 이고, ±15초~±600초 지연
    # 스캔에서도 0초가 최대였다. sleep_accel 에서 가속도 분기가 아무것도 배우지 못하고
    # 심박에만 기대던(심박 유/무 0.52/0.42) 원인이 이것이다. 심박은 원래부터 이동 없이
    # onset 으로 매칭해 정렬이 맞았다.
    t_acc = motion[:, 0]
    ax, ay, az = motion[:, 1], motion[:, 2], motion[:, 3]

    t_hr, bpm = np.empty(0), np.empty(0)
    if hr_path.exists():
        hr = robust_loadtxt(hr_path, ncols=2, delimiter=",")
        if hr.shape[0] > 0:
            order = np.argsort(hr[:, 0])
            t_hr, bpm = hr[order, 0], hr[order, 1]

    labels = raw_labels[raw_labels[:, 1] != -1]
    recent_means = deque(maxlen=10)  # 5분(10 에포크)까지 보관 — 3분 창은 그 부분집합
    X, S, y, H = [], [], [], []

    for onset, stage_raw in labels:
        stage_raw = int(stage_raw)
        if stage_raw not in SLEEP_ACCEL_LABEL_MAP:
            continue
        t_grid = np.linspace(onset, onset + EPOCH_SEC, WINDOW, endpoint=False)
        mask = (t_acc >= onset - 0.1) & (t_acc <= onset + EPOCH_SEC + 0.1)
        if mask.sum() < 2:
            continue

        raw, act_mean = build_epoch_raw(
            t_acc[mask], ax[mask], ay[mask], az[mask], t_grid
        )
        X.append(raw)
        S.append(build_epoch_scalars(raw, recent_means, act_mean, onset))
        recent_means.append(act_mean)
        y.append(SLEEP_ACCEL_LABEL_MAP[stage_raw])
        H.append(heart_rate_for_epoch(t_hr, bpm, onset) if len(t_hr) else np.nan)

    if not X:
        return None
    return (np.array(X, dtype=np.float32), np.array(S, dtype=np.float32),
            np.array(y, dtype=np.int32), np.array(H, dtype=np.float32))


# BIDSleep labels.mat 의 recStart(미 동부시간 문자열)를 unix timestamp 로 변환한다.
def parse_rec_start(mat):
    raw = np.squeeze(mat["recStart"])
    raw_str = str(raw.item() if hasattr(raw, "item") else raw).strip()
    last_err = None
    # 기록 시작 시각의 포맷이 데이터셋마다 다르다 — 알려진 포맷을 차례로 시도한다.
    for fmt in RECSTART_FORMATS:
        try:
            return datetime.strptime(raw_str, fmt).replace(
                tzinfo=ZoneInfo("America/New_York")
            ).timestamp()
        except ValueError as e:
            last_err = e
    raise ValueError(f"recStart 형식을 파싱하지 못했습니다: '{raw_str}'") from last_err


# BIDSleep 한 명(여러 night)을 읽어 (X, S, y, h) 를 만든다. 지도 사전학습용.
def load_bidsleep_subject(subject_id):
    subj_dir = BIDSLEEP_DIR / subject_id
    if not subj_dir.exists():
        return None

    X, S, y, H = [], [], [], []
    for motion_path in sorted(subj_dir.rglob("motion.csv")):
        night_dir = motion_path.parent
        label_path = night_dir / "labels.mat"
        if not label_path.exists():
            continue

        motion = robust_loadtxt(motion_path, ncols=4, delimiter=",", skiprows=1)
        if motion.shape[0] < 2:
            print(f"  스킵: {night_dir} motion.csv 유효 데이터 부족")
            continue
        t_acc, ax, ay, az = motion[:, 0], motion[:, 1], motion[:, 2], motion[:, 3]

        mat = loadmat(label_path)
        rec_start = parse_rec_start(mat)
        stage_seq = mat["expert_label"].squeeze().astype(int)

        t_hr, bpm = np.empty(0), np.empty(0)
        hr_path = night_dir / "hr.csv"
        if hr_path.exists():
            hr = robust_loadtxt(hr_path, ncols=2, delimiter=",", skiprows=1)
            if hr.shape[0] > 0:
                order = np.argsort(hr[:, 0])
                t_hr, bpm = hr[order, 0], hr[order, 1]

        # 인과적 버퍼는 밤마다 새로 시작한다 — 다른 밤의 활동량이 섞이면 추세가 거짓이 된다.
        recent_means = deque(maxlen=10)
        for k, stage_raw in enumerate(stage_seq):
            if stage_raw not in BIDSLEEP_LABEL_MAP:
                continue
            t_start = rec_start + EPOCH_SEC * k
            t_grid = np.linspace(t_start, t_start + EPOCH_SEC, WINDOW, endpoint=False)
            mask = (t_acc >= t_start - 1) & (t_acc <= t_start + EPOCH_SEC + 1)
            if mask.sum() < 2:
                continue

            raw, act_mean = build_epoch_raw(
                t_acc[mask], ax[mask], ay[mask], az[mask], t_grid
            )
            X.append(raw)
            S.append(build_epoch_scalars(raw, recent_means, act_mean, t_start - rec_start))
            recent_means.append(act_mean)
            y.append(BIDSLEEP_LABEL_MAP[stage_raw])
            H.append(heart_rate_for_epoch(t_hr, bpm, t_start) if len(t_hr) else np.nan)

    if not X:
        return None
    return (np.array(X, dtype=np.float32), np.array(S, dtype=np.float32),
            np.array(y, dtype=np.int32), np.array(H, dtype=np.float32))


# WISDM 원본(사용자 전체가 한 파일)을 {user_id: (t, x, y, z)} 로 파싱한다. m/s² → g 변환 포함.
def parse_wisdm_raw(path):
    by_user, n_bad = {}, 0
    with open(path, "r", errors="ignore") as f:
        for line in f:
            line = line.strip().rstrip(";")
            if not line:
                continue
            parts = line.split(",")
            if len(parts) != 6:
                n_bad += 1
                continue
            try:
                user_id = int(parts[0])
                row = (float(parts[2]) / 1e9, float(parts[3]), float(parts[4]), float(parts[5]))
            except ValueError:
                n_bad += 1
                continue
            by_user.setdefault(user_id, []).append(row)
    if n_bad:
        print(f"  경고: {path.name} 에서 형식이 깨진 행 {n_bad}개를 건너뜀")

    result = {}
    for user_id, rows in by_user.items():
        rows.sort(key=lambda r: r[0])
        arr = np.array(rows, dtype=np.float64)
        valid = arr[:, 0] > 0
        if valid.sum() < WINDOW:
            continue
        a = arr[valid]
        # 여기서 g 로 변환한다 — 이 변환이 없으면 사전학습 가중치가 9.8배 다른 스케일을 배운다.
        result[user_id] = (a[:, 0], a[:, 1] * MS2_TO_G, a[:, 2] * MS2_TO_G, a[:, 3] * MS2_TO_G)
    return result


# WISDM 한 사용자를 라벨 없는 에포크로 자른다. 인코더 자기지도 사전학습 전용.
def load_wisdm_subject(t, x, y, z):
    recent_means = deque(maxlen=10)
    t0 = t[0]
    n_epochs = int((t[-1] - t0) // EPOCH_SEC)
    min_samples = max(2, int(WISDM_NATIVE_HZ * EPOCH_SEC * MIN_EPOCH_COVERAGE_RATIO))

    X, S = [], []
    prev_epoch = None
    for e in range(n_epochs):
        t_start = t0 + e * EPOCH_SEC
        # 2019년판은 활동 세션 사이에 기기 클럭이 크게 점프한다(최대 14,286분) — 전체 배열에
        # 불리언 마스크를 씌우면 헛도는 연산이 수억 회가 되므로 searchsorted 로 구간만 찾는다.
        lo = int(np.searchsorted(t, t_start - 0.1, side="left"))
        hi = int(np.searchsorted(t, t_start + EPOCH_SEC + 0.1, side="right"))
        if hi - lo < min_samples:
            continue
        # 시간이 끊긴 지점에서는 인과적 버퍼를 비운다(공백 양쪽 값이 섞이지 않게).
        if prev_epoch is not None and e != prev_epoch + 1:
            recent_means.clear()
        prev_epoch = e

        t_grid = np.linspace(t_start, t_start + EPOCH_SEC, WINDOW, endpoint=False)
        raw, act_mean = build_epoch_raw(
            t[lo:hi], x[lo:hi], y[lo:hi], z[lo:hi], t_grid
        )
        X.append(raw)
        # WISDM 은 수면 녹화가 아니므로 "세션 경과시간"이 의미 없다 → 중립값 0.5.
        S.append(build_epoch_scalars(raw, recent_means, act_mean, None))
        recent_means.append(act_mean)

    if not X:
        return None
    return np.array(X, dtype=np.float32), np.array(S, dtype=np.float32)


# 구버전 7채널 X_*.npy 에서 새 포맷 (X 4채널, S) 을 역산한다. 원본 텍스트 재파싱이 불필요하다.
def migrate_legacy_subject(x_path, hr_series=None, epoch_onsets=None, scale_accel=1.0):
    """구버전 레이아웃은 [accel_x, accel_y, accel_z, tilt, act_var_3min, act_trend_3min,
    time_feature] 였다. 앞 4채널이 곧 새 X 이고, 스칼라는 전부 역산 가능하다 —
    활동량 평균은 채널 0~2 에서 다시 구할 수 있으므로 5분 창 특징까지 정확히 복원된다.

    hr_series: (t, bpm) 정렬된 심박 원본. epoch_onsets: 에포크별 onset 초(심박 정렬용).
    둘 중 하나라도 없으면 심박 타깃은 NaN 으로 둔다.

    scale_accel: 가속도 단위 변환 계수. WISDM 구버전 npy 는 m/s² 로 저장돼 있고
    (실측 accel_y 평균 +7.99) 원본 txt 가 이미 삭제돼 `build` 로 다시 만들 수 없으므로,
    여기서 g 로 맞춘다. 채널 0~5(가속도·tilt·활동량 파생)는 가속도에 **선형**이라 같은
    계수로 스케일하면 되고, 채널 6(time_feature)은 무단위라 건드리지 않는다.
    """
    legacy = np.load(x_path).astype(np.float32)
    if legacy.ndim != 3 or legacy.shape[-1] != 7:
        return None
    if scale_accel != 1.0:
        legacy = legacy.copy()
        legacy[:, :, :6] *= scale_accel
    X = np.ascontiguousarray(legacy[:, :, :4])


    recent = deque(maxlen=10)
    S, H = [], []
    for i in range(len(X)):
        act_mean = epoch_activity(X[i])
        tf_val = float(legacy[i, 0, 6])
        scal = build_epoch_scalars(X[i], recent, act_mean, tf_val * TIME_FEATURE_SPAN_SEC)
        # ⚠️ 구버전 채널 4·5 의 3분 창 값을 **더 이상 덮어쓰지 않는다**. 그 값들은
        # 옛 반송파(mean(|a|)) 단위라 tilt 반송파로 바꾼 지금은 단위가 맞지 않는다.
        S.append(scal)
        recent.append(act_mean)
        if hr_series is not None and epoch_onsets is not None and i < len(epoch_onsets):
            H.append(heart_rate_for_epoch(hr_series[0], hr_series[1], epoch_onsets[i]))
        else:
            H.append(np.nan)

    return X, np.array(S, dtype=np.float32), np.array(H, dtype=np.float32)


# sleep_accel 원본 라벨 파일에서 유효 에포크의 onset 목록을 읽는다(심박 정렬에 쓴다).
def sleep_accel_epoch_onsets(subject_id):
    # 라벨 파일의 첫 열이 에포크 시작 초다. migrate 경로에서 심박을 정렬할 때 쓴다.
    label_path = SLEEP_ACCEL_DIR / "labels" / f"{subject_id}_labeled_sleep.txt"
    if not label_path.exists():
        return None
    raw = np.loadtxt(label_path, ndmin=2)
    valid = raw[raw[:, 1] != -1]
    return [float(o) for o, s in valid if int(s) in SLEEP_ACCEL_LABEL_MAP]


# bidsleep 한 명의 에포크 onset 과 그 에포크의 심박을 **다시 계산**한다(X/S/y 는 안 만든다).
#
# 왜 필요한가(실측): `bidsleep` 253개 기록 **전부에 `hr.csv` 가 있다**(5초 간격). 그런데
# 빌드된 `h_BID_*.npy` 41개가 **전부 NaN** 이다 — 168,695 에포크 중 유효 심박 **0개**.
# `load_bidsleep_subject` 는 `hr.csv` 를 읽고 `heart_rate_for_epoch` 를 호출하는데도 그렇다.
# 즉 **데이타가 그 코드보다 먼저 빌드됐고 다시 빌드되지 않은 것**이다. 타임스탬프는 멀쩡하다:
#
#     Bidslab00/1  라벨 1638504685~1638532735 / hr.csv 1638504598~1638532677
#                  겹침 +7.78시간, hr 가 rec_start 보다 87초 앞선다
#
# 전면 재빌드(motion.csv 253개 파싱)는 오래 걸리므로, **필터만 재생**해 onset 을 만들고
# 심박만 다시 뽑는다. 실측 커버리지 97.1%, 7명 중 6명 인덱스 완전 일치.
#
# ⚠️ `load_bidsleep_subject` 의 필터(라벨 맵 미포함 제외, 가속도 샘플 2개 미만 제외)를
# **똑같이** 재생해야 인덱스가 저장된 X/S/y 와 1:1 로 맞는다. 하나라도 다르면 심박이
# 다른 에포크에 붙어 라벨 누수보다 나쁜 오염이 되므로, 호출부가 길이를 꼭 검사한다.
def bidsleep_epoch_onsets(subject_id):
    subj_dir = BIDSLEEP_DIR / subject_id.replace("BID_", "")
    if not subj_dir.exists():
        return None
    onsets, bpms = [], []
    for motion_path in sorted(subj_dir.rglob("motion.csv")):
        night_dir = motion_path.parent
        label_path = night_dir / "labels.mat"
        if not label_path.exists():
            continue
        motion = robust_loadtxt(motion_path, ncols=4, delimiter=",", skiprows=1)
        if motion.shape[0] < 2:
            continue
        t_acc = motion[:, 0]
        mat = loadmat(label_path)
        rec_start = parse_rec_start(mat)
        stage_seq = mat["expert_label"].squeeze().astype(int)

        # 심박은 이 밤의 hr.csv 에서 읽는다(절대 Unix 초, 라벨과 같은 시간축).
        t_hr, bpm = np.empty(0), np.empty(0)
        hr_path = night_dir / "hr.csv"
        if hr_path.exists():
            hr = robust_loadtxt(hr_path, ncols=2, delimiter=",", skiprows=1)
            if hr.shape[0] > 0:
                order = np.argsort(hr[:, 0])
                t_hr, bpm = hr[order, 0], hr[order, 1]

        for k, stage_raw in enumerate(stage_seq):
            if stage_raw not in BIDSLEEP_LABEL_MAP:
                continue
            t_start = rec_start + EPOCH_SEC * k
            if ((t_acc >= t_start - 1) & (t_acc <= t_start + EPOCH_SEC + 1)).sum() < 2:
                continue
            onsets.append(t_start)
            bpms.append(heart_rate_for_epoch(t_hr, bpm, t_start) if len(t_hr) else np.nan)
    if not onsets:
        return None
    return np.asarray(onsets, dtype=np.float64), np.asarray(bpms, dtype=np.float32)


# bidsleep 의 h_*.npy 를 hr.csv 에서 다시 채우고 S 의 심박 열을 갱신한다.
#
# 멱등하다. 인덱스가 어긋난 피험자는 **건너뛴다** — 실측 7명 중 1명(Bidslab07: 저장 y 6149
# vs 재생 5258)이 밤 구성이 달라 어긋났다. 그런 피험자에 억지로 써 넣으면 심박이 엉뚱한
# 에포크에 붙으므로, 심박 없는 상태(플래그 0)로 남기는 쪽이 **반드시** 맞다.
def migrate_bidsleep_hr(save_dir, source_name):
    if not save_dir.exists():
        print(f"{chr(10)}건너뜀: {save_dir} 없음")
        return
    files = sorted(save_dir.glob("y_BID_*.npy"))
    if not files:
        print(f"{chr(10)}건너뜀: {save_dir} 에 y_BID_*.npy 없음")
        return
    done = skipped = mismatch = 0
    total_ep = total_hr = 0
    for yf in files:
        sid = yf.name[2:-4]
        sf = save_dir / f"S_{sid}.npy"
        if not sf.exists():
            skipped += 1
            continue
        y = np.load(yf)
        result = bidsleep_epoch_onsets(sid)
        if result is None:
            print(f"  스킵(원본 없음) {sid}")
            skipped += 1
            continue
        onsets, bpm = result
        # ⚠️ 길이 검사가 이 함수의 핵심 안전장치다.
        if len(onsets) != len(y):
            print(f"  ⚠️ 스킵(인덱스 불일치) {sid}: 저장 y {len(y)} vs 재생 {len(onsets)} "
                  f"— 심박을 쓰지 않는다(엉뚱한 에포크에 붙는 것보다 안전하다)")
            mismatch += 1
            continue
        np.save(save_dir / f"h_{sid}.npy", bpm)
        S = fill_hr_scalars(np.load(sf), bpm)
        np.save(sf, S)
        n_ok = int((S[:, HR_AVAILABLE_IDX] > 0.5).sum())
        total_ep += len(y)
        total_hr += n_ok
        done += 1
        print(f"  {sid}: {len(y):5,} 에포크 / 심박 가용 {n_ok:5,} ({n_ok / len(y):.0%})"
              f"  중앙 {np.nanmedian(bpm[np.isfinite(bpm)]) if n_ok else float('nan'):.0f}bpm")
    print(f"=== {source_name}: {done}개 갱신 / {skipped}개 스킵 / "
          f"{mismatch}개 인덱스 불일치 제외")
    if total_ep:
        print(f"    심박 가용 에포크 {total_hr:,} / {total_ep:,} = {total_hr / total_ep:.1%}")


# sleep_accel 원본 심박 파일을 (t, bpm) 정렬 배열로 읽는다.
def sleep_accel_hr_series(subject_id):
    # (시각, BPM) 2열. 정렬 보장이 없어 아래에서 시각 기준으로 정렬해 돌려준다.
    hr_path = SLEEP_ACCEL_DIR / "heart_rate" / f"{subject_id}_heartrate.txt"
    if not hr_path.exists():
        return None
    hr = robust_loadtxt(hr_path, ncols=2, delimiter=",")
    if hr.shape[0] == 0:
        return None
    order = np.argsort(hr[:, 0])
    return hr[order, 0], hr[order, 1]


# 구버전 npy 가 남아 있는 소스를 새 포맷으로 일괄 변환한다.
# S 배열의 심박 열과 호흡 주기성 열을 채워 돌려준다. 이미 채워져 있어도 그대로 다시 쓴다(멱등).
def fill_hr_scalars(S, h=None):
    S = np.asarray(S, dtype=np.float32)
    if S.ndim != 2:
        return S
    # 심박 블록보다 좁은 구버전이면 **가속도 12열만 남기고** 심박 블록 + 호흡 주기성을 새로 붙인다.
    # 기존 가속도 열은 **다시 계산하지 않는다** — 그 값들은 X 와 onset 에서 나오는데 이미
    # S 안에 들어 있어 재계산할 이유가 없고, 재계산하면 빌드 당시와 미세하게 달라진다.
    #
    # 폭이 여러 번 늘었다(12 → 15 → 18 → 19). 그래서 "현재 폭이 아니면 포기"가 아니라
    # **가속도 폭(N_SCALARS - N_HR_COLUMNS)보다 크거나 같으면** 앞부분만 떼어 다시 붙인다.
    #
    # ⚠️ 18열 → 19열 확장은 **먼저** 해야 한다. 18열에는 이미 심박 6열이 들어 있어
    # n_accel 경로로 가면 심박 데이터가 손실된다.
    if S.shape[1] == N_SCALARS - 1:
        S = np.concatenate(
            [S, np.zeros((len(S), 1), dtype=np.float32)], axis=1)
    # 12열(심박 없음)도 처리한다 — n_accel(13)보다 작지만 가속도 12열이므로 심박 블록을 붙인다
    n_accel = N_SCALARS - N_HR_COLUMNS
    if S.shape[1] < n_accel and S.shape[1] >= 12:
        # 12열은 가속도 전용 구버전. 심박 6열 + 호흡 주기성 1열을 붙인다.
        S = np.concatenate(
            [S, np.zeros((len(S), N_HR_COLUMNS + 1), dtype=np.float32)], axis=1)
    elif S.shape[1] >= n_accel and S.shape[1] != N_SCALARS:
        S = np.concatenate(
            [S[:, :n_accel], np.zeros((len(S), N_HR_COLUMNS), dtype=np.float32)], axis=1)
    if S.shape[1] != N_SCALARS:
        return S
    bpm = (np.full(len(S), np.nan) if h is None
           else np.asarray(h, dtype=np.float64).ravel())
    if len(bpm) < len(S):                    # 길이가 모자라면 뒤를 결측으로
        bpm = np.concatenate([bpm, np.full(len(S) - len(bpm), np.nan)])
    hr_block = build_hr_scalars(bpm[:len(S)])
    # 명시적 인덱스로 심박 열을 채운다 — breath_regularity 가 마지막 열이므로
    # S[:, -N_HR_COLUMNS:] 로는 breath_regularity 도 덮어씌워진다.
    for col_idx, hr_col in zip(HR_SCALAR_IDX, range(len(HR_SCALAR_IDX))):
        S[:, col_idx] = hr_block[:, hr_col]
    S[:, HR_AVAILABLE_IDX] = hr_block[:, len(HR_SCALAR_IDX)]
    return S


# 이미 빌드된 PSG 의 S_*.npy 를 **PSG 전용 스칼라 11열**로 다시 만든다.
#
# X_EDF_*.npy 에 원파형이 그대로 있으므로 EDF 를 다시 읽을 필요가 없다 —
# 전면 재빌드(EDF 197개 파싱)가 수십 분인데 이 경로는 몇 분이면 끝난다.
# 멱등하다: 이미 11열이면 건너뛴다.
# 이미 빌드된 S_*.npy 의 **활동량 5열(idx 0~4)** 을 X_*.npy 에서 다시 계산한다.
#
# ⚠️ 왜 필요한가: 반송파를 `mean(|a|)`(중력 지배, 단계간 동적범위 0.003~0.011) 에서
# **tilt 평균**(1.30~2.13) 으로 바꿨다. 기존에 빌드된 S 는 옛 정의로 계산돼 있다.
#
# **원본 재다운로드가 필요 없다** — tilt 는 X_*.npy 의 4번째 채널로 이미 저장돼 있고,
# time_feature 는 S 의 5번 열에 들어 있어 거기서 되돌린다(가속도 소스는 빌드 시
# 커버리지 부족 에포크를 버리므로 `k * EPOCH_SEC` 로 재구성하면 어긋난다).
#
# 멱등하다 — 입력(X, S[:,5])이 바뀌지 않으므로 몇 번 돌려도 같은 값이 나온다.
#
# ⚠️ 한계: wisdm 빌더는 에포크가 불연속이면 `recent_means` 를 비우는데, 그 불연속
# 정보는 저장돼 있지 않아 재현할 수 없다. wisdm 의 3·5분 창 값은 빌더와 미세하게
# 달라질 수 있다(수면 라벨이 없는 소스라 학습 영향은 없다).
def migrate_activity_scalars(save_dir, source_name):
    if not save_dir.exists():
        print(f"{chr(10)}건너뜀: {save_dir} 없음")
        return
    files = sorted(save_dir.glob("X_*.npy"))
    if not files:
        print(f"{chr(10)}건너뜀: {save_dir} 에 X_*.npy 없음")
        return
    i_tf = SCALAR_NAMES.index("time_feature")
    done = skipped = 0
    for xf in files:
        sid = xf.name[2:-4]
        sf = save_dir / f"S_{sid}.npy"
        if not sf.exists():
            skipped += 1
            continue
        S = np.load(sf)
        if S.ndim != 2 or S.shape[-1] != N_SCALARS:
            # PSG 전용 11열 등은 건드리지 않는다.
            skipped += 1
            continue
        X = np.load(xf, mmap_mode="r")
        if X.ndim != 3 or X.shape[-1] != RAW_CHANNELS:
            skipped += 1
            continue
        n = min(len(X), len(S))
        # tilt 채널만 꺼내 한 번에 계산한다(에포크당 루프보다 훨씬 빠르다).
        tilt = np.asarray(X[:n, :, 3], dtype=np.float64)
        act = tilt.mean(axis=1)
        p95 = np.percentile(tilt, 95, axis=1)
        del tilt
        recent = deque(maxlen=10)
        out = S[:n].copy()
        for i in range(n):
            a = float(act[i])
            trend3, var3 = causal_trend_variability(recent, a, LOOKBACK_3MIN)
            trend5, var5 = causal_trend_variability(recent, a, LOOKBACK_5MIN)
            out[i, 0] = var3
            out[i, 1] = trend3
            out[i, 2] = var5
            out[i, 3] = trend5
            out[i, 4] = float(np.log1p(max(float(p95[i]), 0.0)))
            recent.append(a)
        if n < len(S):
            out = np.concatenate([out, S[n:]], axis=0)
        np.save(sf, out.astype(np.float32))
        done += 1
        if done % 40 == 0:
            print(f"  {done}개 갱신...")
    print(f"=== {source_name}: 활동량 5열 {done}개 갱신 / {skipped}개 스킵")


# 가속도 소스의 B_*.npy(호흡 6열)를 X 원신호에서 만든다 — preprocess.accel_breath_features.
#
# 예전엔 가속도 소스에 B 가 없어 로더가 0 으로 채웠고, 호흡 분기는 PSG 벨트에서만 배웠다.
# 이제 가속도 자체의 호흡 미세움직임을 같은 6열로 넣는다(실측 근거는 함수 주석 참조).
# X 만으로 계산하므로 원본 재다운로드가 없다. 멱등 — 이미 있는 B 는 force 가 아니면 건너뛴다.
def migrate_accel_breath(save_dir, source_name, force=False):
    if not save_dir.exists():
        print(f"{chr(10)}건너뜀: {save_dir} 없음")
        return
    done = skipped = 0
    for xf in sorted(save_dir.glob("X_*.npy")):
        sid = xf.name[2:-4]
        bf = save_dir / f"B_{sid}.npy"
        if bf.exists() and not force:
            skipped += 1
            continue
        X = np.load(xf, mmap_mode="r")
        if X.ndim != 3 or X.shape[-1] != RAW_CHANNELS:
            skipped += 1
            continue
        B = accel_breath_features(X)
        np.save(bf, B)
        done += 1
        good = int((B[:, BREATH_QUALITY_IDX] > 0.1).sum())
        print(f"  {sid}: 에포크 {len(B)} / 호흡 품질>0.1 {good} ({good / max(len(B), 1):.0%})", flush=True)
    print(f"=== {source_name}: 가속도 호흡 6열 {done}개 생성 / {skipped}개 스킵")


def migrate_psg_scalars(save_dir, source_name):
    if not save_dir.exists():
        print(f"{chr(10)}건너뜀: {save_dir} 없음")
        return
    files = sorted(save_dir.glob("X_EDF_*.npy"))
    if not files:
        print(f"{chr(10)}건너뜀: {save_dir} 에 X_EDF_*.npy 없음")
        return
    done = skipped = 0
    for xf in files:
        sid = xf.name[2:-4]
        sf = save_dir / f"S_{sid}.npy"
        if sf.exists() and np.load(sf, mmap_mode="r").shape[-1] == N_PSG_SCALARS:
            skipped += 1
            continue
        X = np.load(xf)
        if X.ndim != 3 or X.shape[-1] != RAW_CHANNELS:
            print(f"  스킵(형식 {X.shape}) {sid}")
            skipped += 1
            continue
        # ⚠️ time_feature 는 빌더와 **같은 기준**(크롭 시작부터 k 에포크)이어야 한다.
        # X 가 이미 크롭된 배열이므로 인덱스가 곧 크롭 시작 기준 경과 에포크다.
        S = np.stack([build_psg_scalars(X[k], causal_time_feature(k * EPOCH_SEC))
                      for k in range(len(X))])
        np.save(sf, S.astype(np.float32))
        done += 1
        if done % 40 == 0:
            print(f"  {done}개 갱신...")
    print(f"=== {source_name}: {done}개 갱신 / {skipped}개 스킵 "
          f"(스칼라 {N_PSG_SCALARS}열)")


# 이미 빌드된 S_*.npy 의 심박 6열을 h_*.npy 에서 다시 채운다 — 전면 재빌드를 피하는 경로.
#
# 왜 이게 되는가: 앞 12열은 X 와 onset 에서 나오고 **이미 S 안에 저장돼 있다**.
# 그리고 심박 두 열은 **h_*.npy(에포크별 BPM 중앙값)만으로** 계산된다 — 그 파일은 이미
# tar.gz 안에 있으므로 Colab 에서 1분이면 끝나고 **데이터 재업로드가 전혀 필요 없다**.
def migrate_hr_scalars(save_dir, source_name):
    if not save_dir.exists():
        print(f"\n건너뜀: {save_dir} 없음")
        return
    files = sorted(save_dir.glob("S_*.npy"))
    if not files:
        print(f"\n건너뜀: {save_dir} 에 S_*.npy 없음")
        return
    done = skipped = with_hr = 0
    for sf in files:
        sid = sf.name.replace("S_", "").replace(".npy", "")
        S = np.load(sf)
        # 멱등: 이미 19열이면 다시 만들 이유가 없다.
        # 12열, 15열, 18열은 각각 구버전(심박 없음 → 심박 3열 → 심박 6열)이므로 다시 채운다.
        if S.ndim != 2 or S.shape[1] not in (N_SCALARS - 6, N_SCALARS - 3, N_SCALARS - 1, N_SCALARS):
            print(f"  스킵(열 {S.shape}) {sid}")
            skipped += 1
            continue
        hf = save_dir / f"h_{sid}.npy"
        h = np.load(hf) if hf.exists() else None
        S2 = fill_hr_scalars(S, h)
        np.save(sf, S2)
        # hr_available 은 breath_regularity(마지막 열) 바로 앞에 있다
        n_ok = int((S2[:, HR_AVAILABLE_IDX] > 0.5).sum())
        with_hr += n_ok
        done += 1
        if n_ok:
            print(f"  {sid}: {len(S2)} 에포크 / 심박 가용 {n_ok} ({n_ok / len(S2):.0%})")
    print(f"=== {source_name}: {done}개 갱신 / {skipped}개 스킵 / 심박 가용 에포크 {with_hr:,}")


def migrate_source(save_dir, source_name, hr_lookup=None, onset_lookup=None, scale_accel=1.0):
    # 구버전 7채널 npy -> 새 포맷(4채널 + 스칼라 12). 원본 txt/csv 가 사라진 데이터셋은
    # 이 경로로만 복구할 수 있다(wisdm 이 그렇다).
    if not save_dir.exists():
        print(f"\n건너뜀: {save_dir} 없음")
        return
    legacy_files = []
    for f in sorted(save_dir.glob("X_*.npy")):
        arr = np.load(f, mmap_mode="r")
        if arr.ndim == 3 and arr.shape[-1] == 7:
            legacy_files.append(f)
        del arr
    print(f"\n=== {source_name} 구버전 → 신규 포맷 변환: {len(legacy_files)}개 ===")
    if scale_accel != 1.0:
        print(f"  가속도 단위 변환 적용: ×{scale_accel:.6f} (m/s² → g)")
    for f in legacy_files:
        sid = f.name.replace("X_", "").replace(".npy", "")
        raw_id = sid.split("_", 1)[1] if "_" in sid else sid
        hr = hr_lookup(raw_id) if hr_lookup else None
        onsets = onset_lookup(raw_id) if onset_lookup else None
        out = migrate_legacy_subject(f, hr, onsets, scale_accel)
        if out is None:
            print(f"  스킵(형식 불일치) {sid}")
            continue
        X, S, H = out
        np.save(save_dir / f"X_{sid}.npy", X)
        np.save(save_dir / f"S_{sid}.npy", S)
        np.save(save_dir / f"h_{sid}.npy", H)
        hr_known = int(np.isfinite(H).sum())
        print(f"  변환 {sid}: 에포크 {len(X)} / 심박 {hr_known}/{len(X)}")


# 이미 **새 포맷으로** 빌드돼 있는지 확인한다. 구버전 7채널 파일을 "있음"으로 오인하면 안 된다.
def already_built(save_dir, sid):
    # X 와 S 가 모두 있어야 '빌드됨'으로 본다.
    xf, sf = save_dir / f"X_{sid}.npy", save_dir / f"S_{sid}.npy"
    if not (xf.exists() and sf.exists()):
        return False
    # ⚠️ 채널 수까지 확인한다 — 구버전 7채널 파일이 남아 있으면 건너뛰고 다시 만들어야 한다.
    # mmap 으로 열어 헤더만 읽고 바로 닫는다(수 GB 를 메모리에 올리지 않는다).
    arr = np.load(xf, mmap_mode="r")
    ok = arr.ndim == 3 and arr.shape[-1] == RAW_CHANNELS
    del arr
    return ok


# 한 피험자의 산출물을 subjects/ 에 저장한다. y/h 가 없는 소스(wisdm)는 그 파일을 만들지 않는다.
def save_subject(save_dir, sid, X, S, y=None, h=None, b=None):
    # y/h 가 없는 소스(wisdm)는 그 파일을 만들지 않는다 — 있는 것만 저장한다.
    save_dir.mkdir(parents=True, exist_ok=True)
    # 심박 열(hr_dbpm / hr_var5 / hr_available)을 여기서 채운다. build_epoch_scalars 는
    # 에포크 하나만 보므로 5에포크 창을 만들 수 없어 자리만 0 으로 잡아 두고 나온다.
    S = fill_hr_scalars(S, h)
    np.save(save_dir / f"X_{sid}.npy", X)
    np.save(save_dir / f"S_{sid}.npy", S)
    if y is not None:
        np.save(save_dir / f"y_{sid}.npy", y)
    if h is not None:
        np.save(save_dir / f"h_{sid}.npy", h)
    # 호흡 6열. **S 와 분리해서** 따로 쓴다 — 이유 두 가지:
    #  1) S 에 섞으면 `fill_hr_scalars` 가 폭을 보고 심박 열을 재배치하므로(:536-549)
    #     PSG(11열)에서 12열이 되는 순간 0 을 7개 붙여 배열을 조용히 망친다.
    #  2) 가속도 19열 / PSG 11열과 달리 호흡 6열은 **두 분기가 폭과 의미를 공유**해야
    #     공유 투영(td_breath)으로 전이된다. 별 파일이 그 공유를 명시한다.
    if b is not None:
        np.save(save_dir / f"B_{sid}.npy", np.asarray(b, dtype=np.float32))
    hr_known = int(np.isfinite(h).sum()) if h is not None else 0
    extra = f" / 심박 {hr_known}/{len(X)}" if h is not None else ""
    if b is not None:
        bq = np.asarray(b)[:, BREATH_QUALITY_IDX]
        extra += f" / 호흡 품질>0.1 {int((bq > 0.1).sum())}/{len(X)}"
    print(f"  저장 {sid}: 에포크 {len(X)}{extra}")


# sleep_accel 전체를 빌드한다(주 데이터셋).
def build_sleep_accel(skip_existing=True):
    save_dir = SLEEP_ACCEL_DIR / "subjects"
    label_dir = SLEEP_ACCEL_DIR / "labels"
    if not label_dir.exists():
        print(f"건너뜀: {label_dir} 없음")
        return
    ids = sorted(p.name.split("_")[0] for p in label_dir.glob("*_labeled_sleep.txt"))
    print(f"\n=== sleep_accel: 피험자 {len(ids)}명 ===")
    for sid_raw in ids:
        sid = f"SA_{sid_raw}"
        # 멱등하게 만든다 — 여러 번 돌려도 이미 만든 피험자는 건너뛴다.
        if skip_existing and already_built(save_dir, sid):
            print(f"  스킵(이미 있음) {sid}")
            continue
        out = load_sleep_accel_subject(sid_raw)
        if out is None:
            print(f"  스킵(원본 부족) {sid}")
            continue
        save_subject(save_dir, sid, *out)


# bidsleep 전체를 빌드한다(지도 사전학습용).
def build_bidsleep(skip_existing=True):
    # 피험자마다 폴더, 그 안에 밤별 하위 폴더(motion.csv / labels.mat / hr.csv)가 있다.
    save_dir = BIDSLEEP_DIR / "subjects"
    if not BIDSLEEP_DIR.exists():
        print(f"건너뜀: {BIDSLEEP_DIR} 없음")
        return
    subj_dirs = sorted(d.name for d in BIDSLEEP_DIR.iterdir()
                       if d.is_dir() and d.name.startswith("Bidslab"))
    print(f"\n=== bidsleep: 피험자 {len(subj_dirs)}명 ===")
    for name in subj_dirs:
        sid = f"BID_{name}"
        if skip_existing and already_built(save_dir, sid):
            print(f"  스킵(이미 있음) {sid}")
            continue
        out = load_bidsleep_subject(name)
        if out is None:
            print(f"  스킵(원본 부족) {sid}")
            continue
        save_subject(save_dir, sid, *out)


# wisdm 전체를 빌드한다(자기지도 사전학습용, 라벨 없음).
def build_wisdm(skip_existing=True):
    # WISDM 원본은 사용자 전체가 한 파일이다. 라벨이 없어 자기지도에만 쓴다.
    save_dir = WISDM_DIR / "subjects"
    raw_path = WISDM_DIR / "raw" / "WISDM_ar_v1.1_raw.txt"
    if not raw_path.exists():
        print(f"\n건너뜀: {raw_path} 없음 (WISDM 원본 미보유)")
        return
    print(f"\n=== wisdm: {raw_path.name} 파싱 ===")
    by_user = parse_wisdm_raw(raw_path)
    print(f"  사용자 {len(by_user)}명")
    for user_id, (t, x, y, z) in sorted(by_user.items()):
        sid = f"WISDM_user{user_id}"
        if skip_existing and already_built(save_dir, sid):
            print(f"  스킵(이미 있음) {sid}")
            continue
        out = load_wisdm_subject(t, x, y, z)
        if out is None:
            print(f"  스킵(에포크 없음) {sid}")
            continue
        save_subject(save_dir, sid, out[0], out[1])


# ============================================================
# sleep_edf PSG 신호 리더 (EEG·EOG·EMG)
# ============================================================
# EDF 는 고정 폭 ASCII 헤더 + int16 데이터라 외부 의존성 없이 읽을 수 있다.
# mne/pyedflib 를 넣으면 Colab 설치 단계가 늘어나므로 직접 읽는다.

# PSG 에서 가져올 4채널. 가속도의 (x,y,z,tilt) 자리에 그대로 대응시킨다.
EDF_PSG_CHANNELS = ["EEG Fpz-Cz", "EEG Pz-Oz", "EOG horizontal", "EMG submental"]
# 수면 구간만 남길 때 앞뒤로 두는 여유(에포크 수). 30분.
EDF_CROP_MARGIN_EPOCHS = 60
# 하이프노그램 주석 텍스트 → 4클래스. 실측으로 ST 파일에 실제로 나오는 문자열만 담았다
# (ST7011JP: W 26 / 1 52 / 2 82 / 3 51 / 4 10 / R 10 건).
# N1+N2 를 Light, N3+N4 를 Deep 으로 묶는 건 가속도 데이터셋과 같은 정의다.
# 여기 없는 텍스트("Sleep stage ?", "Movement time")는 −1 로 남아 학습에서 빠진다.
EDF_STAGE_MAP = {
    "Sleep stage W": 0,
    "Sleep stage 1": 1, "Sleep stage 2": 1,
    "Sleep stage 3": 2, "Sleep stage 4": 2,
    "Sleep stage R": 3,
}


# EDF 헤더를 파싱한다. 신호별 항목이 "항목마다 ns개씩" 연속으로 놓이는 규격이다.
def read_edf_header(path):
    with open(path, "rb") as f:
        # EDF 헤더는 고정 폭 ASCII 다. 앞 256바이트에 레코드 수/길이/신호 수가 들어 있다.
        head = f.read(256)
        txt = lambda b: b.decode("ascii", errors="ignore").strip()
        n_records = int(txt(head[236:244]))
        rec_dur = float(txt(head[244:252]))
        ns = int(txt(head[252:256]))

        def block(width, cast=None):
            # 신호별 항목은 '항목마다 ns개씩' 연속으로 놓인다(신호 단위로 묶이지 않는다).
            vals = [txt(f.read(width)) for _ in range(ns)]
            return [cast(v) for v in vals] if cast else vals

        labels = block(16)
        block(80)                       # transducer — 쓰지 않는다
        block(8)                        # physical dimension
        phys_min, phys_max = block(8, float), block(8, float)
        dig_min, dig_max = block(8, float), block(8, float)
        block(80)                       # prefiltering
        nr_samples = block(8, int)

    return {
        "labels": labels, "nr_samples": nr_samples,
        "phys_min": np.array(phys_min), "phys_max": np.array(phys_max),
        "dig_min": np.array(dig_min), "dig_max": np.array(dig_max),
        "n_records": n_records, "rec_dur": rec_dur, "ns": ns,
        # ⚠️ 0 나누기 가드. Hypnogram 은 **주석 전용 EDF+** 라 rec_dur 가 0 이다
        # (실측: ST7011JP-Hypnogram.edf → n_records=1, rec_dur=0.0, ns=1).
        # 가드가 없으면 하이프노그램을 열자마자 ZeroDivisionError 로 죽는다.
        "rates": ([n / rec_dur for n in nr_samples] if rec_dur > 0
                  else [0.0] * len(nr_samples)),
    }


# EDF+ 주석(TAL)에서 (onset, duration, 텍스트) 목록을 읽는다.
#
# TAL 포맷: 레코드 안에 `+<onset>[\x15<duration>]\x14<설명>\x14...\x00` 이 이어 붙는다.
# 하이프노그램은 신호가 'EDF Annotations' 하나뿐이고 레코드 전체가 이 바이트열이다.
def read_edf_annotations(path):
    header = read_edf_header(path)
    # 주석 채널의 폭(샘플 수 × 2바이트)만큼이 한 레코드의 크기다.
    rec_size = int(sum(header["nr_samples"])) * 2
    out = []
    with open(path, "rb") as f:
        f.seek(256 + 256 * header["ns"])
        blob = f.read(max(rec_size * max(header["n_records"], 1), 0)) or f.read()
    # 널 바이트로 잘라 TAL 하나씩 본다.
    for tal in blob.split(b"\x00"):
        if not tal.strip():
            continue
        parts = tal.split(b"\x14")
        if len(parts) < 2:
            continue
        # 첫 칸은 `+onset` 또는 `+onset\x15duration`.
        stamp = parts[0].split(b"\x15")
        try:
            onset = float(stamp[0].decode("ascii", errors="ignore"))
            dur = float(stamp[1].decode("ascii", errors="ignore")) if len(stamp) > 1 else 0.0
        except ValueError:
            continue
        for note in parts[1:]:
            text = note.decode("ascii", errors="ignore").strip()
            # 빈 설명은 타임키핑 주석이다 — 단계 정보가 없으므로 버린다.
            if text:
                out.append((onset, dur, text))
    return out


# PSG 파일 옆의 하이프노그램을 찾는다. 이름 규칙이 코호트마다 다르다 —
# SC: SC4001E0-PSG.edf ↔ SC4001EC-Hypnogram.edf, ST: ST7011J0-PSG.edf ↔ ST7011JP-Hypnogram.edf.
# 끝 두 글자만 다르므로 **앞부분(6자)으로 glob** 해서 찾는다.
def find_hypnogram(psg_path):
    stem = psg_path.name.replace("-PSG.edf", "")
    matches = sorted(psg_path.parent.glob(f"{stem[:-2]}*-Hypnogram.edf"))
    return matches[0] if matches else None


# 하이프노그램 주석을 기록 전체 길이의 에포크 라벨 배열로 펼친다.
#
# 왜 필요한가: ST(Sleep Telemetry) 44개 중 42개가 `len(labels) != n_expected` 로 걸러져
# 왔다(실측 ST7011J0 라벨 1092 vs 기록 1196, ST7012J0 1040 vs 1044). 하이프노그램이
# 기록 전체를 덮지 않기 때문인데, **주석의 onset 을 읽으면 어디를 덮는지 정확히 알 수 있다.**
# 덮이지 않은 구간은 −1(학습에서 제외)로 둔다.
def hypnogram_to_epochs(hyp_path, n_epochs):
    labels = np.full(n_epochs, -1, dtype=np.int32)
    for onset, dur, text in read_edf_annotations(hyp_path):
        stage = EDF_STAGE_MAP.get(text.strip())
        if stage is None:
            continue
        lo = int(round(onset / EPOCH_SEC))
        hi = int(round((onset + dur) / EPOCH_SEC))
        lo, hi = max(0, lo), min(n_epochs, hi)
        if hi > lo:
            labels[lo:hi] = stage
    return labels


# 원하는 채널만 물리 단위(µV)로 읽는다. 레코드 전체를 한 번에 읽고 열로 슬라이스한다.
def read_edf_signals(path, wanted_labels):
    h = read_edf_header(path)
    idx = {w: h["labels"].index(w) for w in wanted_labels if w in h["labels"]}
    if len(idx) != len(wanted_labels):
        raise KeyError(f"없는 채널 {[w for w in wanted_labels if w not in idx]} "
                       f"(있는 것: {h['labels']})")

    # 레코드 하나의 전체 샘플 수. 데이터부를 한 번에 읽고 열로 슬라이스하기 위해 필요하다.
    rec_size = int(sum(h["nr_samples"]))
    with open(path, "rb") as f:
        f.seek(256 + h["ns"] * 256)
        # EDF 데이터부는 리틀엔디언 int16 이다. 레코드 전체를 한 번에 읽는다.
        raw = np.fromfile(f, dtype="<i2", count=h["n_records"] * rec_size)
    if raw.size < h["n_records"] * rec_size:          # 잘린 파일 → 온전한 레코드까지만
        h["n_records"] = raw.size // rec_size
        raw = raw[: h["n_records"] * rec_size]
    raw = raw.reshape(h["n_records"], rec_size)

    offsets = np.concatenate([[0], np.cumsum(h["nr_samples"])]).astype(int)
    out = {}
    for want, i in idx.items():
        # 레코드별로 흩어진 이 신호의 구간을 모아 시간순으로 편다.
        dig = raw[:, offsets[i]:offsets[i + 1]].astype(np.float32).ravel()
        span = h["dig_max"][i] - h["dig_min"][i]
        # digital -> physical 선형 변환(µV). EDF 규격에 정의된 식이다.
        gain = (h["phys_max"][i] - h["phys_min"][i]) / (span if span else 1.0)
        out[want] = (dig - h["dig_min"][i]) * gain + h["phys_min"][i]
    return out, h


# 어떤 샘플레이트든 SAMPLE_RATE(50Hz)로 맞춘다.
# 내릴 때는 **반드시 안티에일리어싱**을 건다 — EEG 는 50Hz 위에도 에너지(전원 잡음 포함)가
# 있어서 그냥 솎아내면 관심 대역으로 접힌다. 올릴 때(1Hz EMG)는 선형 보간이 맞다 —
# 이미 포락선이라 FIR 을 걸면 링잉만 생긴다.
def resample_to_sample_rate(x, src_hz, n_target):
    # 이미 목표 레이트면 그대로 쓴다.
    if abs(src_hz - SAMPLE_RATE) < 1e-9:
        y = x
    elif src_hz > SAMPLE_RATE:
        from math import gcd
        # 내릴 때는 **반드시 안티에일리어싱**을 건다 — EEG 는 50Hz 위에도 에너지가 있어
        # 그냥 솎아내면 관심 대역으로 접힌다(실측: 30~45Hz 가 0.4~1.3% 로 억제됨).
        g = gcd(int(round(src_hz)), SAMPLE_RATE)
        y = signal.resample_poly(x, SAMPLE_RATE // g, int(round(src_hz)) // g)
    else:
        # 올릴 때(1Hz EMG)는 선형보간이 맞다 — 이미 포락선이라 FIR 은 링잉만 만든다.
        src_t = np.arange(len(x), dtype=np.float64) / src_hz
        dst_t = np.arange(n_target, dtype=np.float64) / SAMPLE_RATE
        y = np.interp(dst_t, src_t, x)
    if len(y) < n_target:
        y = np.concatenate([y, np.full(n_target - len(y), y[-1] if len(y) else 0.0)])
    return np.asarray(y[:n_target], dtype=np.float32)


# PSG 한 기록을 (X, S, y, H) 로 만든다. 가속도 빌더와 같은 계약을 지킨다.
def load_edf_psg_subject(psg_path, labels_dir):
    sid = "EDF_" + psg_path.name.replace("-PSG.edf", "")
    y_path = labels_dir / f"y_{sid}.npy"
    if not y_path.exists():
        return None, f"라벨 없음({y_path.name})"

    header = read_edf_header(psg_path)
    missing = [c for c in EDF_PSG_CHANNELS if c not in header["labels"]]
    if missing:
        return None, f"채널 없음 {missing}"

    y_all = np.load(y_path).astype(np.int32)
    n_expected = int(header["n_records"] * header["rec_dur"] // EPOCH_SEC)
    # ⚠️ 라벨 길이가 기록 길이와 다르면 에포크 인덱스를 신호 오프셋으로 환산할 수 없다.
    # ST(Sleep Telemetry) 44개 중 42개가 여기 걸렸었다 — hypnogram 이 기록 전체를 덮지
    # 않기 때문이다(실측 ST7011J0 라벨 1092 vs 기록 1196). 이제 그런 경우에는
    # **하이프노그램 주석을 직접 읽어** 기록 길이에 맞는 배열을 다시 만든다.
    if len(y_all) != n_expected:
        hyp = find_hypnogram(psg_path)
        if hyp is None:
            return None, f"라벨 {len(y_all)} vs 기록 {n_expected} 불일치 + 하이프노그램 없음"
        y_all = hypnogram_to_epochs(hyp, n_expected)
        covered = int((y_all >= 0).sum())
        if covered == 0:
            return None, f"하이프노그램이 기록을 전혀 덮지 않음({hyp.name})"
        print(f"    하이프노그램 재구성 {hyp.name}: {covered}/{n_expected} 에포크 덮음")

    # 수면 구간만 남긴다. 안 하면 Wake 가 63.5% 가 된다(SC 는 주간 포함 ~22시간 기록).
    awake = np.nonzero((y_all != 0) & (y_all >= 0) & (y_all < N_CLASSES))[0]
    if len(awake) == 0:
        return None, "수면 에포크 없음"
    lo = max(0, int(awake[0]) - EDF_CROP_MARGIN_EPOCHS)
    hi = min(len(y_all), int(awake[-1]) + 1 + EDF_CROP_MARGIN_EPOCHS)

    sig, header = read_edf_signals(psg_path, EDF_PSG_CHANNELS)
    n_samples = (hi - lo) * WINDOW
    chans = []
    for c in EDF_PSG_CHANNELS:
        rate = header["rates"][header["labels"].index(c)]
        start = int(round(lo * EPOCH_SEC * rate))
        stop = int(round(hi * EPOCH_SEC * rate))
        chans.append(resample_to_sample_rate(sig[c][start:stop], rate, n_samples))
    raw_all = np.stack(chans, axis=1)                      # (n_samples, 4)

    X, S, y = [], [], []
    for k in range(hi - lo):
        stage = int(y_all[lo + k])
        if not 0 <= stage < N_CLASSES:
            continue
        epoch = raw_all[k * WINDOW:(k + 1) * WINDOW]
        if len(epoch) < WINDOW:
            break
        # ⚠️ time_feature 는 **크롭 시작 기준** 경과시간이어야 한다. 기록 시작 기준으로
        # 주면 SC 는 16시대에 시작해 수면 구간이 이미 8시간을 넘어 전부 1.0 으로 포화된다
        # (실측). 시간 prior 가 이 값으로 색인되므로 포화되면 세션 최대 개선폭(+0.102)이
        # 통째로 죽는다. 크롭 시작은 첫 수면 30분 전이라 가속도 데이터셋의 '취침 시각'에 대응한다.
        #
        # 스칼라는 **PSG 전용 11개**다. 예전에는 가속도용 build_epoch_scalars 를 그대로
        # 써서 gravity_x/y/z 자리에 EEG 채널 평균이, act_mean_log 자리에 EMG 진폭이
        # 들어갔다 — 의미가 맞지 않았다. 이제 대역 전력 비율·안구 운동량·근긴장도로 채운다.
        X.append(epoch)
        S.append(build_psg_scalars(epoch, causal_time_feature(k * EPOCH_SEC)))
        y.append(stage)

    if not X:
        return None, "유효 에포크 없음"
    return (sid, np.asarray(X, dtype=np.float32), np.asarray(S, dtype=np.float32),
            np.asarray(y, dtype=np.int32),
            np.full(len(X), np.nan, dtype=np.float32)), None   # PSG 에 심박 없음


# sleep_edf PSG 전체를 빌드한다(공유 시퀀스 모델 학습용).
def build_edf_psg(skip_existing=True):
    save_dir = EDF_DIR / "subjects"
    # PSG 원본과 라벨(y_EDF_*.npy)은 같은 폴더에 있다.
    psg_files = sorted(save_dir.glob("*-PSG.edf"))
    print()
    print(f"=== sleep_edf PSG 빌드 ({len(psg_files)}개) ===")
    if not psg_files:
        print(f"  {save_dir} 에 *-PSG.edf 가 없습니다.")
        return
    built, skipped, failed = 0, 0, {}
    total_epochs = 0
    for path in psg_files:
        sid = "EDF_" + path.name.replace("-PSG.edf", "")
        if skip_existing and already_built(save_dir, sid):
            skipped += 1
            continue
        result, reason = load_edf_psg_subject(path, save_dir)
        if result is None:
            key = reason.split("(")[0].split(" vs ")[0]
            failed[key] = failed.get(key, 0) + 1
            continue
        sid, X, S, y, H = result
        save_subject(save_dir, sid, X, S, y, H)
        built += 1
        total_epochs += len(X)
    print(f"  생성 {built}개 / 건너뜀 {skipped}개 / 제외 {sum(failed.values())}개"
          f" / 에포크 {total_epochs:,}")
    for reason, n in sorted(failed.items(), key=lambda kv: -kv[1]):
        print(f"    제외 사유 — {reason}: {n}개")



# ── BOAS 로더 ──────────────────────────────────────────────────────────────
# BIDS 레이아웃: boas/sub-<N>/eeg/sub-<N>_task-Sleep_acq-psg_eeg.edf + ..._events.tsv
def boas_records(root=None):
    root = root or BOAS_DIR
    out = []
    for d in sorted((root).glob("sub-*"), key=lambda p: (len(p.name), p.name)):
        edf = d / "eeg" / f"{d.name}_task-Sleep_acq-psg_eeg.edf"
        ev = d / "eeg" / f"{d.name}_task-Sleep_acq-psg_events.tsv"
        if edf.exists() and ev.exists():
            out.append((d.name, edf, ev))
    return out


# events.tsv 의 30초 에포크 라벨을 4클래스 배열로 읽는다.
def read_boas_events(path):
    rows = []
    with open(path, "r", encoding="utf-8") as f:
        header = f.readline().rstrip("\n").split("\t")
        if "stage_hum" not in header:
            raise KeyError(f"stage_hum 열이 없다: {header}")
        # 사람 합의 라벨을 쓴다. stage_ai 는 Bitbrain 자동 스코어라 학습 타깃으로 쓰면
        # 그 모델을 베끼는 셈이 된다.
        i_on, i_st = header.index("onset"), header.index("stage_hum")
        for line in f:
            parts = line.rstrip("\n").split("\t")
            if len(parts) <= max(i_on, i_st):
                continue
            rows.append((float(parts[i_on]), parts[i_st]))
    if not rows:
        return np.empty(0, dtype=np.int32)
    rows.sort()
    n = int(round(rows[-1][0] / EPOCH_SEC)) + 1
    y = np.full(n, -1, dtype=np.int32)
    for onset, raw in rows:
        k = int(round(onset / EPOCH_SEC))
        try:
            code = int(float(raw))
        except ValueError:
            continue                      # 'n/a' 등
        if 0 <= k < n:
            y[k] = BOAS_STAGE_MAP.get(code, -1)
    return y


# BOAS 한 기록을 (sid, X, S, y, H, B) 로 만든다. PSG 빌더와 같은 계약 + 호흡 6열.
def load_boas_subject(edf_path, events_path, rec_name):
    sid = "BOAS_" + rec_name.replace("sub-", "")
    header = read_edf_header(edf_path)
    missing = [c for c in BOAS_PSG_CHANNELS if c not in header["labels"]]
    if missing:
        return None, f"채널 없음 {missing}"

    y_all = read_boas_events(events_path)
    if y_all.size == 0:
        return None, "라벨 없음"
    n_rec = int(header["n_records"] * header["rec_dur"] // EPOCH_SEC)
    n_ep = min(len(y_all), n_rec)
    if n_ep < 10:
        return None, f"에포크 부족(라벨 {len(y_all)} / 기록 {n_rec})"

    # 수면 구간만 남긴다(sleep_edf 와 같은 규칙). BOAS 는 야간 기록이라 크롭 폭이 작다.
    asleep = np.nonzero((y_all[:n_ep] > 0) & (y_all[:n_ep] < N_CLASSES))[0]
    if len(asleep) == 0:
        return None, "수면 에포크 없음"
    lo = max(0, int(asleep[0]) - EDF_CROP_MARGIN_EPOCHS)
    hi = min(n_ep, int(asleep[-1]) + 1 + EDF_CROP_MARGIN_EPOCHS)

    belts = [c for c in BOAS_BELT_CHANNELS if c in header["labels"]]
    sig, header = read_edf_signals(edf_path, BOAS_PSG_CHANNELS + belts)

    n_samples = (hi - lo) * WINDOW
    chans = []
    for c in BOAS_PSG_CHANNELS:
        rate = header["rates"][header["labels"].index(c)]
        start, stop = int(round(lo * EPOCH_SEC * rate)), int(round(hi * EPOCH_SEC * rate))
        chans.append(resample_to_sample_rate(sig[c][start:stop], rate, n_samples))
    raw_all = np.stack(chans, axis=1)

    # 호흡 6열. **원래 샘플레이트(256Hz)에서** 계산한다 — 50Hz 로 내린 뒤 계산하면
    # 안티에일리어싱 필터를 두 번 통과한 신호를 보게 되고, 무엇보다 배포 경로
    # (초음파 원시 → build_breath_features)와 전처리가 달라진다.
    if belts:
        rate = header["rates"][header["labels"].index(belts[0])]
        start, stop = int(round(lo * EPOCH_SEC * rate)), int(round(hi * EPOCH_SEC * rate))
        belt = np.mean([sig[c][start:stop] for c in belts], axis=0)
        B_all = build_breath_features(belt, rate, hi - lo)
    else:
        B_all = np.zeros((hi - lo, N_BREATH), dtype=np.float32)

    X, S, y, B = [], [], [], []
    for k in range(hi - lo):
        stage = int(y_all[lo + k])
        if not 0 <= stage < N_CLASSES:
            continue
        epoch = raw_all[k * WINDOW:(k + 1) * WINDOW]
        if len(epoch) < WINDOW:
            break
        X.append(epoch)
        S.append(build_psg_scalars(epoch, causal_time_feature(k * EPOCH_SEC)))
        B.append(B_all[k])
        y.append(stage)

    if not X:
        return None, "유효 에포크 없음"
    return (sid, np.asarray(X, dtype=np.float32), np.asarray(S, dtype=np.float32),
            np.asarray(y, dtype=np.int32),
            np.full(len(X), np.nan, dtype=np.float32),   # BOAS 에 심박 열은 쓰지 않는다
            np.asarray(B, dtype=np.float32)), None


BOAS_S3 = "https://s3.amazonaws.com/openneuro.org/ds005555"
BOAS_RAW = "https://raw.githubusercontent.com/OpenNeuroDatasets/ds005555/main"


# BOAS 를 S3 에서 내려받는다. 인증이 없고 기록당 약 155MB 다.
#
# ⚠️ 기본으로 **호흡벨트가 있는 기록만** 받는다. top-level channels.tsv 의 PSG_BELTS 열이
# 1 인 62개가 호흡 학습에 쓸 수 있는 전부이고, 나머지 66개는 벨트가 없어 155MB 를 받아도
# 호흡 6열이 0 으로 남는다(PSG 분기 보강용으로만 쓰려면 --boas-all).
def download_boas(belts_only=True, limit=None):
    import urllib.request

    dest = BOAS_DIR
    # ⚠️ 이미 빌드돼 있으면 **받지 않는다**. tar.gz 를 전개한 세션에서 이 셀이 다시 돌면
    # 9.4GB 를 통째로 재다운로드한다 — 그걸 구조적으로 막는다.
    n_built = built_subject_count(dest / "subjects")
    if n_built:
        print(f"=== BOAS 내려받기 건너뜀 — 이미 빌드됨 {n_built}명 "
              f"(tar.gz 전개 상태). 원본부터 다시 받으려면 subjects/ 를 비우세요.")
        return
    dest.mkdir(parents=True, exist_ok=True)
    idx_path = dest / "channels.tsv"
    if not idx_path.exists():
        urllib.request.urlretrieve(f"{BOAS_RAW}/channels.tsv", idx_path)
    rows = [l.split("\t") for l in
            idx_path.read_text(encoding="utf-8").strip().splitlines()]
    head, body = rows[0], rows[1:]
    i_rec, i_belt = head.index("REC"), head.index("PSG_BELTS")
    recs = [r[i_rec] for r in body if not belts_only or r[i_belt] == "1"]
    if limit:
        recs = recs[:limit]
    print(f"=== BOAS 내려받기 ({len(recs)}개 기록"
          + (", 호흡벨트 보유만)" if belts_only else ")") + " ===")

    done, failed = 0, 0
    for n, rec in enumerate(recs, 1):
        out_dir = dest / rec / "eeg"
        out_dir.mkdir(parents=True, exist_ok=True)
        base = f"{rec}_task-Sleep_acq-psg"
        edf, ev = out_dir / f"{base}_eeg.edf", out_dir / f"{base}_events.tsv"
        try:
            # events.tsv 는 git-annex 포인터가 아니라 실제 파일이라 GitHub raw 에서 받는다.
            if not ev.exists():
                urllib.request.urlretrieve(f"{BOAS_RAW}/{rec}/eeg/{base}_events.tsv", ev)
            # EDF 본체는 S3 에만 있다. 이미 **완전히** 받은 것만 건너뛴다 — 중간에 끊긴
            # 파일을 '있음'으로 보면 헤더만 맞고 뒤가 잘린 EDF 를 학습에 넣게 된다.
            need = True
            if edf.exists():
                with urllib.request.urlopen(
                        urllib.request.Request(f"{BOAS_S3}/{rec}/eeg/{base}_eeg.edf",
                                               method="HEAD")) as r:
                    need = edf.stat().st_size != int(r.headers["Content-Length"])
            if need:
                urllib.request.urlretrieve(f"{BOAS_S3}/{rec}/eeg/{base}_eeg.edf", edf)
            done += 1
            print(f"  [{n}/{len(recs)}] {rec}  {edf.stat().st_size / 1e6:.0f}MB", flush=True)
        except Exception as ex:                      # 네트워크 오류는 건너뛰고 계속한다
            failed += 1
            print(f"  [{n}/{len(recs)}] {rec} 실패: {type(ex).__name__} {ex}", flush=True)
    print(f"  완료 {done}개 / 실패 {failed}개 → {dest}")


# BOAS 전체를 빌드한다(호흡 학습 + PSG 분기 보강).
def build_boas(skip_existing=True):
    save_dir = BOAS_DIR / "subjects"
    recs = boas_records()
    print()
    print(f"=== BOAS 빌드 ({len(recs)}개 기록) ===")
    if not recs:
        if report_already_built("boas", save_dir):
            return
        print(f"  {BOAS_DIR} 에 sub-*/eeg/*_acq-psg_eeg.edf 가 없습니다."
              + chr(10) + "  내려받기: python make_dataset.py build --source boas_download")
        return
    built, skipped, failed, total = 0, 0, {}, 0
    with_belt = 0
    for rec_name, edf, ev in recs:
        sid = "BOAS_" + rec_name.replace("sub-", "")
        if skip_existing and already_built(save_dir, sid):
            skipped += 1
            continue
        result, reason = load_boas_subject(edf, ev, rec_name)
        if result is None:
            key = reason.split("(")[0]
            failed[key] = failed.get(key, 0) + 1
            continue
        sid, X, S, y, H, B = result
        save_subject(save_dir, sid, X, S, y, H, B)
        built += 1
        total += len(X)
        if float(B[:, BREATH_QUALITY_IDX].max()) > 0.1:
            with_belt += 1
    print(f"  생성 {built}개(호흡 유효 {with_belt}개) / 건너뜀 {skipped}개 "
          f"/ 제외 {sum(failed.values())}개 / 에포크 {total:,}")
    for reason, n in sorted(failed.items(), key=lambda kv: -kv[1]):
        print(f"    제외 사유 — {reason}: {n}개")


# ── Newcastle (Zenodo 1160410) ───────────────────────────────────────────────
#
# 왜 넣는가: **raw 가속도 + 동시 PSG 30초 라벨**이 붙은, 심사 없이 받을 수 있는 공개
# 데이터다(CC-BY, 962MB). 피험자 28명 → 라벨된 가속도 피험자가 sleep_accel 31명 대비
# +90% 늘어난다. fold당 학습 18~19명에서 학습 loss 0.70 / 검증 1.80 이던 과적합을
# 직접 완화하는 용도다.
#
# ⚠️ 손목 착용이라 **도메인 갭(손목→매트리스 폰)은 줄지 않는다.** 기대 이득은 세 데이터셋
# 중 가장 작다(+0.01~0.03, 과적합 완화분). BOAS·Challenge 2018 의 호흡이 본체다.
#
# ⚠️ 피험자당 양손목 2파일이지만 **한쪽(왼손)만 쓴다.** 두 손목을 별 피험자로 넣으면
# 같은 밤·같은 라벨이 train/test 양쪽에 들어가 지표가 부풀려진다(split_subjects 가
# 피험자 단위로 나누는 이유와 같은 문제다). 참가자 10번은 오른손이 없어 55파일이다.
NEWCASTLE_DIR = DATA_DIR / "newcastle"
NEWCASTLE_URL = ("https://zenodo.org/records/1160410/files/"
                 "dataset_psgnewcastle2015_v1.0.zip?download=1")
NEWCASTLE_ROOT = "dataset_psgnewcastle2015_v1.0"
# RemLogic 내보내기의 단계 문자열 → 4클래스. 'Unscored' 는 매핑에 없어 −1 로 빠진다.
NEWCASTLE_STAGE_MAP = {"W": 0, "N1": 1, "N2": 1, "N3": 2, "R": 3}
# GENEActiv .bin 한 페이지는 300 샘플이고 16진수 3600자로 저장된다(샘플당 48비트).
GENEACTIV_PAGE_SAMPLES = 300


# GENEActiv .bin 을 읽어 (xyz in g, 시작시각, 샘플레이트) 를 돌려준다.
#
# 포맷(제조사 매뉴얼 p.27): ASCII 헤더 뒤에 10줄짜리 페이지가 반복된다 — 메타 9줄 +
# 16진수 1줄(3600자 = 300샘플 × 12자). 한 샘플 48비트는
#   x:12 y:12 z:12 light:10 button:1 reserved:1 (전부 big-endian 비트순)
# 이고 x/y/z 는 **부호 있는 12비트**다. 물리값은 `(raw*100 - offset) / gain`.
# 검증(실측): 첫 샘플이 (-0.050, 0.932, -0.379) g → 합성 크기 1.007 g ≈ 중력. 맞다.
def read_geneactiv(path):
    with open(path, "r", encoding="ascii", errors="replace") as f:
        text = f.read()
    lines = text.splitlines()
    meta = {}
    for line in lines[:60]:
        if ":" in line:
            k, _, v = line.partition(":")
            meta.setdefault(k.strip(), v.strip())
    try:
        gains = np.array([float(meta[f"{a} gain"]) for a in "xyz"], dtype=np.float64)
        offsets = np.array([float(meta[f"{a} offset"]) for a in "xyz"], dtype=np.float64)
        fs = float(meta["Measurement Frequency"].split()[0])
        start = datetime.strptime(meta["Start Time"][:19], "%Y-%m-%d %H:%M:%S")
    except (KeyError, ValueError) as ex:
        raise ValueError(f"GENEActiv 헤더를 읽을 수 없다({path.name}): {ex}")

    # 16진수 데이터 줄만 모은다 — 길이 3600 이고 전부 16진수인 줄이 그것이다.
    hex_lines = [l for l in lines if len(l) == GENEACTIV_PAGE_SAMPLES * 12
                 and not l.strip(" 0123456789abcdefABCDEF")]
    if not hex_lines:
        raise ValueError(f"데이터 페이지가 없다({path.name})")
    buf = np.frombuffer(bytes.fromhex("".join(hex_lines)), dtype=np.uint8).reshape(-1, 6)
    b = buf.astype(np.int32)
    raw = np.stack([
        (b[:, 0] << 4) | (b[:, 1] >> 4),
        ((b[:, 1] & 0x0F) << 8) | b[:, 2],
        (b[:, 3] << 4) | (b[:, 4] >> 4),
    ], axis=1)
    raw = np.where(raw >= 2048, raw - 4096, raw)          # 부호 있는 12비트
    xyz = (raw.astype(np.float64) * 100.0 - offsets) / gains
    return xyz.astype(np.float32), start, fs


# RemLogic 내보내기(.txt)에서 (절대시각, 4클래스) 목록을 읽는다.
def read_newcastle_labels(path):
    lines = path.read_text(encoding="utf-8", errors="replace").splitlines()
    # 'Recording Date:\t10/06/2013' — 유럽식 dd/mm/yyyy 다.
    date = None
    for line in lines:
        if line.startswith("Recording Date:"):
            raw = line.split("\t")[-1].strip()
            for fmt in ("%d/%m/%Y", "%Y-%m-%d", "%m/%d/%Y"):
                try:
                    date = datetime.strptime(raw, fmt)
                    break
                except ValueError:
                    continue
            break
    if date is None:
        raise ValueError(f"Recording Date 를 읽을 수 없다({path.name})")
    # 표 시작: 'Sleep Stage\tPosition\tTime [hh:mm:ss]\tEvent\tDuration[s]'
    hdr = next((i for i, l in enumerate(lines) if l.startswith("Sleep Stage\t")), None)
    if hdr is None:
        raise ValueError(f"단계 표 헤더가 없다({path.name})")

    out, prev, day = [], None, 0
    for line in lines[hdr + 1:]:
        parts = line.split("\t")
        if len(parts) < 3:
            continue
        stage = NEWCASTLE_STAGE_MAP.get(parts[0].strip(), -1)
        try:
            t = datetime.strptime(parts[2].strip(), "%H:%M:%S").time()
        except ValueError:
            continue
        # 자정을 넘기면 날짜를 하루 올린다 — 파일에 날짜가 행마다 없다.
        if prev is not None and t < prev:
            day += 1
        prev = t
        out.append((datetime.combine(date.date(), t) + timedelta(days=day), stage))
    return out


# Newcastle 한 명을 (X, S, y, h) 로 만든다. 가속도 빌더와 같은 계약이다.
def load_newcastle_subject(bin_path, psg_path):
    xyz, start, fs = read_geneactiv(bin_path)
    labels = read_newcastle_labels(psg_path)
    if not labels:
        return None
    t_grid = np.arange(WINDOW, dtype=np.float64) / SAMPLE_RATE

    X, S, y, hist = [], [], [], deque(maxlen=10)
    onset0 = labels[0][0]
    n_short = 0
    for k, (t_epoch, stage) in enumerate(labels):
        if stage < 0:
            continue
        # 가속도 스트림에서 이 에포크의 샘플 구간을 찾는다(벽시계 기준 정렬).
        off = (t_epoch - start).total_seconds()
        lo = int(round(off * fs))
        hi = int(round((off + EPOCH_SEC) * fs))
        if lo < 0 or hi > len(xyz):
            n_short += 1
            continue
        seg = xyz[lo:hi]
        if len(seg) < fs * EPOCH_SEC * MIN_EPOCH_COVERAGE_RATIO:
            n_short += 1
            continue
        t_seg = np.arange(len(seg), dtype=np.float64) / fs
        raw, act_mean = build_epoch_raw(t_seg, seg[:, 0], seg[:, 1], seg[:, 2],
                                        t_grid)
        # ⚠️ 스칼라를 먼저 만들고 **그 뒤에** 이력에 넣는다 — 3·5분 창은 인과적이어야
        # 하므로 현재 에포크가 자기 이력에 들어가면 안 된다(다른 로더도 같은 순서다).
        X.append(raw)
        S.append(build_epoch_scalars(raw, hist, act_mean,
                                     (t_epoch - onset0).total_seconds()))
        hist.append(act_mean)
        y.append(stage)
    if not X:
        return None
    if n_short:
        print(f"    가속도 구간 밖/부족으로 제외한 에포크 {n_short}개")
    return (np.asarray(X, dtype=np.float32), np.asarray(S, dtype=np.float32),
            np.asarray(y, dtype=np.int32),
            np.full(len(X), np.nan, dtype=np.float32))   # Newcastle 에 심박 없음


# Newcastle zip 을 받아 풀어 둔다(멱등).
def download_newcastle():
    import urllib.request
    import zipfile

    # 이미 빌드돼 있으면 962MB 를 다시 받지 않는다(BOAS 와 같은 이유).
    n_built = built_subject_count(NEWCASTLE_DIR / "subjects")
    if n_built:
        print(f"=== Newcastle 내려받기 건너뜀 — 이미 빌드됨 {n_built}명 (tar.gz 전개 상태)")
        return
    NEWCASTLE_DIR.mkdir(parents=True, exist_ok=True)
    zpath = NEWCASTLE_DIR / "newcastle.zip"
    if not zpath.exists() or zpath.stat().st_size < 900_000_000:
        print(f"=== Newcastle 내려받기(약 962MB) === → {zpath}")
        urllib.request.urlretrieve(NEWCASTLE_URL, zpath)
    root = NEWCASTLE_DIR / NEWCASTLE_ROOT
    if not root.exists():
        print("압축 해제 중...")
        with zipfile.ZipFile(zpath) as z:
            z.extractall(NEWCASTLE_DIR)
    print(f"준비 완료: acc {len(list((root / 'acc').glob('*.bin')))}개 / "
          f"psg {len(list((root / 'psg').glob('*_psg.txt')))}개")


# Newcastle 전체를 빌드한다(가속도 분기 피험자 보강).
def build_newcastle(skip_existing=True, wrist="left"):
    save_dir = NEWCASTLE_DIR / "subjects"
    root = NEWCASTLE_DIR / NEWCASTLE_ROOT
    psg_files = sorted((root / "psg").glob("*_psg.txt")) if root.exists() else []
    print()
    print(f"=== Newcastle 빌드 ({len(psg_files)}명, {wrist} 손목) ===")
    if not psg_files:
        if report_already_built("newcastle", save_dir):
            return
        print(f"  {root} 가 없습니다 — 먼저: "
              f"python make_dataset.py build --source newcastle_download")
        return
    built, skipped, failed = 0, 0, {}
    total = 0
    for psg in psg_files:
        num = psg.name.split("_")[0].replace("mecsleep", "")
        sid = f"NCL_{num}"
        if skip_existing and already_built(save_dir, sid):
            skipped += 1
            continue
        # 파일명: 'MECSLEEP01_left wrist_012870_2013-06-12 11-40-37.bin'
        cand = sorted((root / "acc").glob(f"MECSLEEP{num}_{wrist} wrist_*.bin"))
        if not cand:
            failed["가속도 파일 없음"] = failed.get("가속도 파일 없음", 0) + 1
            continue
        try:
            out = load_newcastle_subject(cand[0], psg)
        except Exception as ex:
            failed[type(ex).__name__] = failed.get(type(ex).__name__, 0) + 1
            print(f"  {sid} 실패: {type(ex).__name__} {ex}")
            continue
        if out is None:
            failed["유효 에포크 없음"] = failed.get("유효 에포크 없음", 0) + 1
            continue
        save_subject(save_dir, sid, *out)
        built += 1
        total += len(out[0])
    print(f"  생성 {built}명 / 건너뜀 {skipped}명 / 제외 {sum(failed.values())}명 "
          f"/ 에포크 {total:,}")
    for reason, n in sorted(failed.items(), key=lambda kv: -kv[1]):
        print(f"    제외 사유 — {reason}: {n}명")


# ── PhysioNet/CinC Challenge 2018 ────────────────────────────────────────────
#
# 왜 넣는가: 호흡벨트(ABD/CHEST) **200Hz** + 30초 AASM 라벨이 학습셋 994명 전원에
# 붙어 있다. BOAS(호흡 62개)로 호흡 분기가 효과가 있다고 확인된 뒤 규모를 키우는 용도다.
# 라이선스 ODC-BY, 인증 없이 레코드 단위로 받을 수 있다.
#
# ⚠️ 학습셋 전체가 **약 135GB**(레코드당 약 136MB)다. 다 받지 않는다 — 필요한 건
# 에포크당 스칼라 몇 개뿐이므로 `--limit` 로 받을 레코드 수를 정하고, `--stream-delete`
# 로 추출 직후 원본 .mat 을 지우면 디스크 피크가 레코드 하나 크기로 유지된다.
C18_DIR = DATA_DIR / "challenge2018"
C18_BASE = "https://physionet.org/files/challenge-2018/1.0.0/training"
# 원시 4채널로 쓸 채널. sleep_edf / BOAS 와 **같은 역할 순서**(중앙·후두 EEG, EOG, EMG).
C18_PSG_CHANNELS = ["C3-M2", "O1-M2", "E1-M2", "Chin1-Chin2"]
C18_BELT_CHANNELS = ["ABD", "CHEST"]
# 단계 주석 문자열 → 4클래스. 'R' 이 REM 이다(BOAS 의 숫자 코드와 달리 문자열이다).
C18_STAGE_MAP = {"W": 0, "N1": 1, "N2": 1, "N3": 2, "R": 3}


# WFDB 헤더(.hea)를 읽는다. 첫 줄이 `<이름> <신호수> <샘플레이트> <샘플수>` 다.
def read_c18_header(hea_path):
    lines = [l.strip() for l in hea_path.read_text(encoding="utf-8").splitlines()
             if l.strip() and not l.startswith("#")]
    name, ns, fs, n_samples = lines[0].split()[:4]
    sigs = []
    for line in lines[1:1 + int(ns)]:
        f = line.split()
        # 필드: 파일 포맷 gain/단위 해상도 ADC영점 초기값 체크섬 블록 설명
        gain = float(f[2].split("/")[0].split("(")[0])
        sigs.append({"gain": gain or 1.0, "baseline": float(f[4]), "label": f[-1]})
    return {"name": name, "fs": float(fs), "n_samples": int(n_samples), "signals": sigs,
            "labels": [s["label"] for s in sigs]}


# 단계 주석을 에포크 배열로 펼친다. Challenge 2018 은 **변경점**만 기록한다 —
# 한 주석이 다음 주석까지 유효하므로 forward-fill 해야 한다(실측 간격이 6000샘플=30초의 배수).
def c18_stages_to_epochs(record_dir, name, n_epochs, fs):
    try:
        import wfdb
    except ImportError:
        raise SystemExit(
            "challenge2018 라벨을 읽으려면 wfdb 가 필요합니다: pip install wfdb" + chr(10) +
            "(빌드 전용 의존성이다 — 학습·추론에는 쓰지 않는다. WFDB 주석은 SKIP/AUX "
            "가변 길이 레코드라 손으로 파싱하면 조용히 틀릴 위험이 크다.)")
    ann = wfdb.rdann(str(record_dir / name), "arousal")
    per_epoch_samples = int(round(EPOCH_SEC * fs))
    marks = []
    for s, aux in zip(ann.sample, ann.aux_note):
        code = C18_STAGE_MAP.get((aux or "").strip().strip("\x00"))
        if code is not None:
            marks.append((int(s) // per_epoch_samples, code))
    y = np.full(n_epochs, -1, dtype=np.int32)
    for k, (start, code) in enumerate(marks):
        end = marks[k + 1][0] if k + 1 < len(marks) else n_epochs
        y[max(0, start):min(n_epochs, end)] = code
    return y


# Challenge 2018 한 레코드를 (sid, X, S, y, H, B) 로 만든다.
def load_c18_subject(record_dir):
    name = record_dir.name
    sid = "C18_" + name
    hea = record_dir / f"{name}.hea"
    mat = record_dir / f"{name}.mat"
    if not (hea.exists() and mat.exists()):
        return None, "원본 없음"
    h = read_c18_header(hea)
    missing = [c for c in C18_PSG_CHANNELS + C18_BELT_CHANNELS if c not in h["labels"]]
    if missing:
        return None, f"채널 없음 {missing}"

    fs = h["fs"]
    n_epochs = h["n_samples"] // int(round(EPOCH_SEC * fs))
    y_all = c18_stages_to_epochs(record_dir, name, n_epochs, fs)
    if not np.any(y_all >= 0):
        return None, "단계 주석 없음"

    # (13, N) int16. 물리 단위 변환은 (digital - baseline) / gain 이다.
    val = loadmat(mat)["val"]
    def channel(label):
        i = h["labels"].index(label)
        s = h["signals"][i]
        return (val[i].astype(np.float32) - s["baseline"]) / s["gain"]

    asleep = np.nonzero((y_all > 0) & (y_all < N_CLASSES))[0]
    if len(asleep) == 0:
        return None, "수면 에포크 없음"
    lo = max(0, int(asleep[0]) - EDF_CROP_MARGIN_EPOCHS)
    hi = min(n_epochs, int(asleep[-1]) + 1 + EDF_CROP_MARGIN_EPOCHS)

    n_samples = (hi - lo) * WINDOW
    start, stop = int(round(lo * EPOCH_SEC * fs)), int(round(hi * EPOCH_SEC * fs))
    raw_all = np.stack(
        [resample_to_sample_rate(channel(c)[start:stop], fs, n_samples)
         for c in C18_PSG_CHANNELS], axis=1)
    belt = np.mean([channel(c)[start:stop] for c in C18_BELT_CHANNELS], axis=0)
    B_all = build_breath_features(belt, fs, hi - lo)

    X, S, y, B = [], [], [], []
    for k in range(hi - lo):
        stage = int(y_all[lo + k])
        if not 0 <= stage < N_CLASSES:
            continue
        epoch = raw_all[k * WINDOW:(k + 1) * WINDOW]
        if len(epoch) < WINDOW:
            break
        X.append(epoch)
        S.append(build_psg_scalars(epoch, causal_time_feature(k * EPOCH_SEC)))
        B.append(B_all[k])
        y.append(stage)
    if not X:
        return None, "유효 에포크 없음"
    return (sid, np.asarray(X, dtype=np.float32), np.asarray(S, dtype=np.float32),
            np.asarray(y, dtype=np.int32),
            np.full(len(X), np.nan, dtype=np.float32),
            np.asarray(B, dtype=np.float32)), None


# Challenge 2018 을 레코드 단위로 받아 빌드한다. 기본으로 추출 직후 원본을 지운다.
def build_c18(skip_existing=True, limit=None, keep_raw=False):
    import urllib.request

    save_dir = C18_DIR / "subjects"
    C18_DIR.mkdir(parents=True, exist_ok=True)
    records_file = C18_DIR / "RECORDS"
    if not records_file.exists():
        urllib.request.urlretrieve(f"{C18_BASE}/RECORDS", records_file)
    names = [l.strip().strip("/") for l in
             records_file.read_text(encoding="utf-8").split() if l.strip()]
    if limit:
        names = names[:limit]
    print()
    print(f"=== Challenge 2018 빌드 ({len(names)}개 레코드"
          + ("" if keep_raw else ", 추출 후 원본 삭제") + ") ===")

    built, skipped, failed, total, belt_ok = 0, 0, {}, 0, 0
    for n, name in enumerate(names, 1):
        sid = "C18_" + name
        if skip_existing and already_built(save_dir, sid):
            skipped += 1
            continue
        rec_dir = C18_DIR / "raw" / name
        rec_dir.mkdir(parents=True, exist_ok=True)
        try:
            for ext in (".hea", ".arousal", ".mat"):
                f = rec_dir / f"{name}{ext}"
                if not f.exists() or f.stat().st_size == 0:
                    urllib.request.urlretrieve(f"{C18_BASE}/{name}/{name}{ext}", f)
            result, reason = load_c18_subject(rec_dir)
        except Exception as ex:
            result, reason = None, f"{type(ex).__name__}"
            print(f"  [{n}/{len(names)}] {name} 실패: {type(ex).__name__} {ex}", flush=True)
        if result is not None:
            sid, X, S, y, H, Bf = result
            save_subject(save_dir, sid, X, S, y, H, Bf)
            built += 1
            total += len(X)
            if float(Bf[:, BREATH_QUALITY_IDX].max()) > 0.1:
                belt_ok += 1
        else:
            failed[reason] = failed.get(reason, 0) + 1
        # 디스크 피크를 레코드 하나로 묶는다 — 135GB 를 다 들고 있을 수는 없다.
        # ⚠️ `ignore_errors=True` 로 조용히 넘기면 안 된다. 삭제가 실패하면 레코드당
        # 약 130MB 가 쌓여 150개면 19GB 가 되고, 스트리밍 설계가 통째로 무의미해진다
        # (실측: OneDrive 가 동기화하는 경로에서 **빈 디렉터리 삭제만** 실패했다 —
        # 큰 .mat 은 지워졌으므로 경고만 하고 계속한다. 파일이 남으면 멈춰야 한다).
        if not keep_raw:
            for f in sorted(rec_dir.glob("*")) if rec_dir.exists() else []:
                try:
                    f.unlink()
                except OSError as ex:
                    print(f"  ⚠️ 원본 삭제 실패 {f.name}: {ex}", flush=True)
            left = [f for f in rec_dir.glob("*") if f.is_file()] if rec_dir.exists() else []
            if left:
                total_mb = sum(f.stat().st_size for f in left) / 1e6
                raise SystemExit(
                    f"원본 파일을 지우지 못했습니다({total_mb:.0f}MB 남음): "
                    f"{[f.name for f in left]}" + chr(10) +
                    "이대로 계속하면 레코드마다 쌓여 디스크가 찬다. 다른 프로세스가 "
                    "파일을 열고 있는지 확인하거나 --keep-raw 로 의도를 명시하고 "
                    "직접 관리하세요.")
            try:
                rec_dir.rmdir()
            except OSError:
                pass            # 빈 디렉터리만 남는 건 무해하다(파일은 위에서 확인했다)
    if built == 0 and skipped and not failed:
        print(f"  이미 빌드됨 {skipped}개 — 원본 없이 tar.gz 에서 전개된 상태일 수 있습니다"
              f"(내려받기를 전부 건너뜀).")
    print(f"  생성 {built}개(호흡 유효 {belt_ok}개) / 건너뜀 {skipped}개 "
          f"/ 제외 {sum(failed.values())}개 / 에포크 {total:,}")
    for reason, cnt in sorted(failed.items(), key=lambda kv: -kv[1]):
        print(f"    제외 사유 — {reason}: {cnt}개")


# tar.gz 만 전개된 상태(원본 없음, `subjects/` 에 빌드 결과만 있음)인지 본다.
#
# 왜 필요한가: Drive 에서 `<source>.tar.gz` 를 풀면 `subjects/*.npy` 만 생기고 원본은 없다.
# 그 상태에서 `build --source boas` 를 부르면 예전에는 "원본이 없습니다 — 내려받기:…" 를
# 출력했다 — 데이터가 멀쩡히 있는데 없다고 말하는 셈이고, 9.4GB 를 다시 받게 유도한다.
def built_subject_count(save_dir):
    if not save_dir.exists():
        return 0
    return sum(1 for xf in save_dir.glob("X_*.npy")
               if (save_dir / xf.name.replace("X_", "S_", 1)).exists())


def report_already_built(label, save_dir):
    """빌드 결과가 있으면 그 사실을 알리고 True 를 돌려준다(호출부는 정상 종료한다)."""
    n = built_subject_count(save_dir)
    if n:
        print(f"  이미 빌드됨 {n}명 — 원본 없이 tar.gz 에서 전개된 상태입니다. "
              f"다시 만들려면 --force 와 원본이 필요합니다.")
        return True
    return False


# ── Drive 배포용 tar.gz 묶기 ─────────────────────────────────────────────────
#
# 왜 필요한가: Colab 은 세션마다 초기화된다. 새 3개(boas/challenge2018/newcastle)는
# 매 세션 원본 **30GB** 를 다시 내려받고 있었다. 기존 5개처럼 Drive 의 `<source>.tar.gz`
# 를 전개만 하게 만들려면 같은 규약으로 묶어야 한다.
#
# 규약은 `ml/TRAINING_GUIDE.md` 에 문서화돼 있다:
#     GZIP=-1 tar -czf "$d.tar.gz" -C "$d" subjects norm_stats.npy
# 두 가지가 핵심이다.
#   1) 아카이브 **루트가 `<source>/` 의 내용**이다(최상위에 소스 디렉터리 이름이 없다) —
#      노트북 ②셀이 `tarfile.extractall(ROOT / name)` 로 풀기 때문이다. 루트에
#      `boas/` 같은 디렉터리가 생기면 `/content/data/boas/boas/subjects` 가 되어 깨진다.
#   2) 압축 **레벨 1**. float32 는 레벨 6 보다 작고 훨씬 빠르다(실측 83.5% vs 83.8%).
# 셸 `GZIP=-1` 대신 파이썬 tarfile 로 같은 결과를 내 Colab·Windows 양쪽에서 동일하게 돈다.
#
# ⚠️ **원본은 담지 않는다**(가이드: "원본 47GB 는 로컬에만"). `subjects/` 와, 있으면
# `norm_stats.npy` 만 담는다 — 새 3개는 통계가 코호트 합동이라(sleep_edf / bidsleep 경로)
# 자기 폴더에 `norm_stats.npy` 가 없고, 그게 정상이다.
PACK_MEMBERS = ("subjects", "norm_stats.npy")
# OneDrive 가 뿌리는 파일. 기존 아카이브에는 섞여 있지만 전파하지 않는다.
PACK_EXCLUDE_NAMES = {"desktop.ini", "Thumbs.db", ".DS_Store"}


def pack_source(name, out_dir=None, level=1):
    """`ml/data/<name>/` 의 빌드 산출물을 `<out_dir>/<name>.tar.gz` 로 묶는다."""
    import tarfile

    src_dir = DATA_DIR / name
    if not src_dir.exists():
        print(f"{name:14s} 건너뜀 — {src_dir} 없음")
        return None
    subjects = src_dir / "subjects"
    npys = sorted(subjects.glob("*.npy")) if subjects.exists() else []
    if not npys:
        print(f"{name:14s} 건너뜀 — {subjects} 에 .npy 가 없다(빌드를 먼저 하세요)")
        return None

    out_dir = Path(out_dir) if out_dir else DATA_DIR
    out_dir.mkdir(parents=True, exist_ok=True)
    out = out_dir / f"{name}.tar.gz"
    raw_bytes = 0
    added = 0

    def keep(info):
        # 제외 대상은 None 을 돌려주면 tarfile 이 담지 않는다.
        if Path(info.name).name in PACK_EXCLUDE_NAMES:
            return None
        # 재현 가능한 아카이브 — 소유자/시간 메타데이터를 고정한다.
        info.uid = info.gid = 0
        info.uname = info.gname = ""
        return info

    tmp = out.with_suffix(".tar.gz.part")
    with tarfile.open(tmp, "w:gz", compresslevel=level) as tar:
        for member in PACK_MEMBERS:
            path = src_dir / member
            if not path.exists():
                continue
            # arcname=member 라 루트가 `subjects/...` 가 된다(= `-C "$d" subjects`).
            tar.add(path, arcname=member, filter=keep)
    tmp.replace(out)

    for f in npys:
        raw_bytes += f.stat().st_size
    with tarfile.open(out) as tar:
        members = tar.getnames()
    in_tar = [m for m in members if m.endswith(".npy") and m.startswith("subjects/")]
    roots = {m.split("/")[0] for m in members}
    has_stats = "norm_stats.npy" in members

    # ⚠️ 쓴 직후 바로 검증한다. 레이아웃이 어긋난 아카이브를 Drive 에 올리면
    # 다음 세션 ②셀이 조용히 "건너뜀(없음)" 처럼 보이거나 경로가 겹쳐 깨진다.
    bad_roots = roots - {"subjects", "norm_stats.npy"}
    if bad_roots:
        raise SystemExit(f"{name}: 아카이브 루트에 예상 밖 항목이 있다 {sorted(bad_roots)} — "
                         f"②셀의 extractall 경로와 맞지 않는다")
    if len(in_tar) != len(npys):
        raise SystemExit(f"{name}: 담긴 .npy {len(in_tar)}개 != 디스크 {len(npys)}개")
    size = out.stat().st_size
    print(f"{name:14s} {len(in_tar):4d}개 .npy / 비압축 {raw_bytes / 1e9:5.2f}GB "
          f"→ {size / 1e9:5.2f}GB ({size / max(raw_bytes, 1):.1%})"
          f"{' / norm_stats 포함' if has_stats else ''}  → {out}")
    return out


def pack_sources(names, out_dir=None, level=1):
    print()
    print(f"=== tar.gz 묶기 (압축 레벨 {level}) ===")
    made = [pack_source(n, out_dir, level) for n in names]
    made = [m for m in made if m]
    print(f"  완료 {len(made)}개 / 합계 "
          f"{sum(m.stat().st_size for m in made) / 1e9:.2f}GB")
    if made:
        print("  Drive 로 옮기세요: MyDrive/sleep/ (노트북 ②셀이 거기서 읽는다)")
    return made


# sleep_edf 의 **라벨만** 모아 수면 단계 시퀀스 prior 를 만든다(EEG 원본은 건드리지 않는다).
def build_edf_label_prior():
    # sleep_edf 라벨만 모아 '밤이 흘러가는 순서'를 prior 로 저장한다.
    # EEG 신호 자체는 여기서 읽지 않는다 — 그건 --source edf_psg 가 담당한다.
    out_path = EDF_DIR / "label_sequences.npz"
    subjects = EDF_DIR / "subjects"
    if not subjects.exists():
        print(f"\n건너뜀: {subjects} 없음")
        return
    files = sorted(subjects.glob("y_EDF_*.npy"))
    if not files:
        print(f"\n건너뜀: {subjects} 에 y_EDF_*.npy 없음")
        return
    seqs = {f.name.replace("y_", "").replace(".npy", ""): np.load(f).astype(np.int32)
            for f in files}
    np.savez_compressed(out_path, **seqs)
    total = sum(len(v) for v in seqs.values())
    print(f"\n=== sleep_edf 라벨 prior ===")
    print(f"  {len(seqs)}명 / {total:,} 에포크 → {out_path}")
    print("  (EEG 원본 27GB 는 읽지 않는다 — 인코더 전이가 불가능한 모달리티라 "
          "'밤이 흘러가는 순서'만 가져온다)")


# 증류용 에포크 정렬 키 — PSG(교사)와 가속도(학생) 에포크를 짝지을 때 기준이 된다.
def build_alignment_index(subjects_dir, source):
    """`subjects/` 안의 `y_*.npy` 를 모아 `alignment_index.json` 을 남긴다.

    증류는 같은 에포크를 짝지어야 하는데, PSG 와 가속도는 **피험자가 서로 달라**
    1:1 대응이 없다. 그래서 정렬 키를 `(subject_id, epoch_index)` 로 명시해 남기고,
    실제 짝짓기는 `model.latent_alignment_loss` 가 하는 **클래스 조건부 프로토타입**
    매칭으로 대체한다. 이 파일은 그 매칭이 보는 클래스 분포와 에포크 수를
    학습 전에 확인할 수 있게 해 준다.
    """
    subjects_dir = Path(subjects_dir)
    if not subjects_dir.exists():
        print(f"\n건너뜀: {subjects_dir} 없음")
        return None
    files = sorted(subjects_dir.glob("y_*.npy"))
    if not files:
        print(f"\n건너뜀: {subjects_dir} 에 y_*.npy 없음")
        return None

    subjects, total, counts = {}, 0, [0] * N_CLASSES
    for f in files:
        sid = f.name[len("y_"):-len(".npy")]
        y = np.load(f).astype(np.int32)
        per = [int((y == c).sum()) for c in range(N_CLASSES)]
        for c in range(N_CLASSES):
            counts[c] += per[c]
        total += len(y)
        # 에포크 인덱스는 0..n_epochs-1 로 암묵적이다 — 길이만 남기면 복원된다.
        subjects[sid] = {"n_epochs": int(len(y)), "class_counts": per}

    out_path = subjects_dir.parent / "alignment_index.json"
    doc = {
        "source": source,
        "key": ["subject_id", "epoch_index"],
        "class_names": CLASS_NAMES,
        "n_subjects": len(subjects),
        "n_epochs": total,
        "class_counts": counts,
        "subjects": subjects,
    }
    out_path.write_text(json.dumps(doc, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"\n=== {source} 정렬 인덱스 ===")
    print(f"  {len(subjects)}명 / {total:,} 에포크 → {out_path}")
    print("  클래스별 — " + "  ".join(f"{n} {c:,}" for n, c in zip(CLASS_NAMES, counts)))
    return doc


# CLI — build(원본에서 새로 만들기) / migrate(이미 만든 npy 에 열만 덧붙이기) 두 축이다.
# migrate 가 따로 있는 이유: 스칼라 열이 늘어날 때마다 전면 재빌드를 하면 Colab 에서
# 수십 GB 를 다시 올려야 한다. 덧붙이는 열이 기존 파일만으로 계산되면 migrate 로 끝난다.
SOURCE_CHOICES = [
    "all", "sleep_accel", "bidsleep", "wisdm",
    "edf_prior", "edf_psg", "hr_scalars", "psg_scalars",
    "bidsleep_hr", "align_index", "activity_scalars", "accel_breath",
    "boas_download", "boas", "challenge2018",
    "newcastle_download", "newcastle",
]


def main():
    p = argparse.ArgumentParser(
        description="원본 데이터 → 학습용 .npy 생성",
        epilog="권장 순서: migrate(빠름, 구버전 npy 재활용) → build(원본에서 누락분만)",
    )
    p.add_argument("command", choices=["migrate", "build", "pack"],
                   help="migrate=구버전 7채널 npy 를 새 포맷으로 변환 / build=원본에서 생성 / "
                        "pack=빌드 산출물을 Drive 배포용 <source>.tar.gz 로 묶는다")
    # ⚠️ argparse `choices` 를 쓰지 않는다 — `pack` 은 `--source boas,newcastle` 처럼
    # **콤마 목록**을 받고(디스패치가 split(",") 한다), choices 는 그걸 그 앞에서
    # "invalid choice: 'boas,newcastle'" 로 거부한다(실측). 파싱 뒤에 직접 검사한다.
    p.add_argument("--source", default="all",
                   metavar="{" + ",".join(SOURCE_CHOICES) + "}",
                   help="hr_scalars 는 migrate 전용 — 이미 빌드된 S_*.npy 에 "
                        "심박 6열(dbpm/var5/rel/var15/rmssd/플래그)을 h_*.npy 에서 "
                        "다시 채운다(멱등). "
                        "전면 재빌드 없이 12열 → 15열로 올리는 경로다. "
                        "psg_scalars 는 PSG 의 S 를 **전용 11열**로 다시 만든다"
                        "(X_EDF_*.npy 의 원파형에서 재계산하므로 EDF 재파싱이 없다). "
                        "bidsleep_hr 는 bidsleep 의 비어 있던 심박을 밤별 hr.csv 에서 "
                        "복구한다 — 빌드된 h_BID_*.npy 가 전부 NaN 이었다(168,695 에포크 중 "
                        "유효 0개)인데 hr.csv 는 253개 기록 전부에 있다. 실측 커버리지 97.1%%. "
                        "boas_download 는 BOAS(OpenNeuro ds005555)를 S3 에서 받고, "
                        "boas 는 그걸 빌드해 **호흡 6열(B_*.npy)** 까지 만든다 — "
                        "호흡 학습이 가능한 유일한 공개 소스다")
    p.add_argument("--force", action="store_true", help="이미 있는 .npy 도 다시 만든다")
    p.add_argument("--boas-all", action="store_true",
                   help="boas_download 에서 호흡벨트가 없는 기록(66개)까지 받는다. "
                        "호흡 6열은 0 으로 남고 PSG 분기 학습량만 늘어난다")
    p.add_argument("--limit", type=int, default=None,
                   help="boas_download / challenge2018 에서 받을 기록 수 상한. "
                        "challenge2018 은 학습셋 전체가 약 135GB 라 **반드시** 쓰는 게 좋다 "
                        "— 호흡 매핑은 저차원이라 150개면 포화한다")
    p.add_argument("--wrist", choices=["left", "right"], default="left",
                   help="newcastle 은 피험자당 양손목 2파일이지만 **한쪽만** 쓴다 — "
                        "둘을 별 피험자로 넣으면 같은 밤·같은 라벨이 train/test 양쪽에 "
                        "들어가 지표가 부풀려진다. 기본 left(28명 전원 보유)")
    p.add_argument("--out",
                   help="pack 전용. tar.gz 를 쓸 디렉터리(기본 ml/data). Colab 에서는 "
                        "/content 에 만든 뒤 Drive 로 복사하는 쪽이 FUSE 직접 쓰기보다 안전하다")
    p.add_argument("--keep-raw", action="store_true",
                   help="challenge2018 에서 추출 후 원본 .mat 을 지우지 않는다. "
                        "기본은 삭제 — 디스크 피크를 레코드 하나(136MB)로 묶는다")
    args = p.parse_args()

    # --source 검사(choices 대체). 콤마 목록은 pack 전용이다 — migrate/build 의
    # 디스패치는 `args.source in ("all", "boas")` 같은 **동등 비교**라, 콤마를 주면
    # 어느 분기도 타지 않고 **아무 일도 없이 종료코드 0** 으로 끝난다. 그게 더 나쁘다.
    _names = [n.strip() for n in args.source.split(",") if n.strip()]
    _bad = [n for n in _names if n not in SOURCE_CHOICES]
    if _bad or not _names:
        p.error("--source 값이 잘못됐습니다: "
                + (", ".join(_bad) or "(빈 값)")
                + " / 가능한 값: " + ", ".join(SOURCE_CHOICES))
    if len(_names) > 1 and args.command != "pack":
        p.error(f"--source 콤마 목록은 pack 전용입니다 ({args.command} 는 하나씩). "
                + " ".join(f"{args.command} --source {n}" for n in _names) + " 처럼 나눠 실행하세요")

    if args.command == "pack":
        # 기본은 **새로 추가한 3개**다. 기존 5개는 이미 Drive 에 있고 원본이 로컬에만
        # 있어서(가이드 2절) 다시 묶을 이유가 없다 — 필요하면 --source 로 명시한다.
        names = ["boas", "challenge2018", "newcastle"] if args.source == "all" else _names
        pack_sources(names, out_dir=args.out)
        return

    if args.command == "migrate":
        if args.source in ("all", "sleep_accel"):
            migrate_source(SLEEP_ACCEL_DIR / "subjects", "sleep_accel",
                           hr_lookup=sleep_accel_hr_series,
                           onset_lookup=sleep_accel_epoch_onsets)
        if args.source in ("all", "bidsleep"):
            # bidsleep 심박은 밤별 hr.csv 에 흩어져 있어 구버전 npy 만으로는 정렬할 수 없다 →
            # 심박 타깃이 필요하면 `build --source bidsleep --force` 로 원본에서 다시 만든다.
            migrate_source(BIDSLEEP_DIR / "subjects", "bidsleep")
        if args.source in ("all", "wisdm"):
            # wisdm 구버전 npy 는 m/s² 다(원본 txt 가 없어 build 로 다시 만들 수 없다).
            migrate_source(WISDM_DIR / "subjects", "wisdm", scale_accel=MS2_TO_G)
        if args.source in ("all", "edf_prior"):
            build_edf_label_prior()
        if args.source in ("all", "hr_scalars"):
            # 이미 빌드된 S 의 심박 6열을 h_*.npy 에서 채운다. 5개 소스를 전부 훑되,
            # 실제 값이 들어가는 건 심박이 있는 sleep_accel 뿐이고 나머지는 플래그 0 이다.
            # ⚠️ 그래도 전부 돌려야 한다 — 열 수가 같아야 한 모델에 들어간다.
            migrate_hr_scalars(SLEEP_ACCEL_DIR / "subjects", "sleep_accel")
            migrate_hr_scalars(BIDSLEEP_DIR / "subjects", "bidsleep")
            migrate_hr_scalars(WISDM_DIR / "subjects", "wisdm")
            migrate_hr_scalars(DATA_DIR / "apsaa" / "subjects", "apsaa")
            # ⚠️ sleep_edf 는 제외한다 — PSG 분기는 **전용 스칼라 11열**을 쓰므로
            #    심박 6열을 덧붙이면 폭이 깨진다. `--source psg_scalars` 가 담당한다.
        if args.source in ("all", "activity_scalars"):
            # 활동량 5열(idx 0~4) 재계산. 가속도 소스만 — PSG 는 11열이라 자동 스킵된다.
            for d, nm in ((SLEEP_ACCEL_DIR, "sleep_accel"), (BIDSLEEP_DIR, "bidsleep"),
                          (WISDM_DIR, "wisdm"), (NEWCASTLE_DIR, "newcastle")):
                migrate_activity_scalars(d / "subjects", nm)
        if args.source in ("all", "accel_breath"):
            # 가속도 소스만. PSG 의 B 는 호흡벨트에서 빌드 때 만들어지므로 건드리지 않는다.
            for d, nm in ((SLEEP_ACCEL_DIR, "sleep_accel"), (BIDSLEEP_DIR, "bidsleep"),
                          (WISDM_DIR, "wisdm"), (NEWCASTLE_DIR, "newcastle")):
                migrate_accel_breath(d / "subjects", nm, force=args.force)
        if args.source in ("all", "psg_scalars"):
            migrate_psg_scalars(EDF_DIR / "subjects", "sleep_edf")
        if args.source in ("all", "bidsleep_hr"):
            # ⚠️ hr_scalars **뒤에** 와야 한다. hr_scalars 가 먼저 폭을 15열로 올리고,
            # 여기서 bidsleep 의 심박 값을 실제로 채운다(hr_scalars 는 h_*.npy 가
            # 전부 NaN 이라 플래그 0 으로만 채워 놓는다).
            migrate_bidsleep_hr(BIDSLEEP_DIR / "subjects", "bidsleep")
        if args.source in ("all", "align_index"):
            # 증류가 짝지을 에포크 키 — 교사(PSG)와 학생(가속도) 양쪽에 남긴다.
            for directory, name in ((SLEEP_ACCEL_DIR / "subjects", "sleep_accel"),
                                    (BIDSLEEP_DIR / "subjects", "bidsleep"),
                                    (EDF_DIR / "subjects", "sleep_edf")):
                build_alignment_index(directory, name)
    else:
        skip = not args.force
        if args.source in ("all", "sleep_accel"):
            build_sleep_accel(skip)
        if args.source in ("all", "bidsleep"):
            build_bidsleep(skip)
        if args.source in ("all", "wisdm"):
            build_wisdm(skip)
        if args.source in ("all", "edf_prior"):
            build_edf_label_prior()
        if args.source in ("all", "edf_psg"):
            build_edf_psg(skip)
        # 내려받기는 `all` 에 넣지 않는다 — 수 GB 네트워크 작업이라 명시적으로 불러야 한다.
        if args.source == "boas_download":
            download_boas(belts_only=not args.boas_all, limit=args.limit)
        if args.source in ("all", "boas"):
            build_boas(skip)
        # Challenge 2018 도 `all` 에 넣지 않는다 — 레코드당 136MB 를 내려받는다.
        if args.source == "challenge2018":
            build_c18(skip, limit=args.limit, keep_raw=args.keep_raw)
        # Newcastle 도 `all` 에 넣지 않는다 — 962MB 를 내려받는다.
        if args.source == "newcastle_download":
            download_newcastle()
        if args.source in ("all", "newcastle"):
            build_newcastle(skip, wrist=args.wrist)

    print(f"\n완료. 원시 채널 {RAW_CHANNELS}개 / 스칼라 특징 {N_SCALARS}개 "
          f"/ 호흡 특징 {N_BREATH}개")


if __name__ == "__main__":
    main()
