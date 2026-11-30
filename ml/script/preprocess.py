"""채널 레이아웃 · 에포크 특징 · 자세 보정 · 정규화 통계 · Kotlin parity.

numpy/scipy 만 쓴다(tensorflow·mne 없음). 이 파일의 계산 상당수는 Kotlin
(`SleepFeatureBuilder.kt`)에 **같은 식으로** 구현돼야 하므로 한 곳에 모아 두고,
parity fixture 로 양쪽을 대조한다.

입력 설계(이전과 달라진 점):
  분기 A `X` = (에포크, 1500, 4)  원시 가속도 x/y/z + tilt       → Multi-Scale CNN
  분기 B `S` = (에포크, 19)       에포크당 상수인 스칼라 특징     → Dense
이전에는 스칼라 3개를 1500번 복제해 7채널에 섞어 넣었다(실측: 에포크 내 상수 비율 100%,
입력 텐서의 43%가 중복). 스칼라는 스칼라로 넣는다.

모든 스칼라 특징은 **인과적(causal)** 이다 — 과거 에포크만 본다. 앱은 스트리밍으로 현재
에포크를 예측하므로 미래 창을 쓰면 학습/서빙이 어긋난다. (`심장 박동 변동성` 논문 p.32 는
"이후 창"의 변동성(A_STD)이 중요도 1위라고 보고하지만, 그 값은 실시간으로 존재하지 않는다.)
"""
import argparse
import re
from pathlib import Path

import numpy as np

BASE_DIR = Path(__file__).resolve().parent.parent
DATA_DIR = BASE_DIR / "data"
REPO_ROOT = BASE_DIR.parent
CLASSIFIER_KT = (
    REPO_ROOT / "shared" / "src" / "androidMain" / "kotlin" / "com" / "soundsleeper" / "app"
    / "platform" / "SleepStageClassifier.kt"
)
PARITY_FIXTURE_OUT = (
    REPO_ROOT / "shared" / "src" / "commonTest" / "kotlin" / "com" / "soundsleeper" / "app"
    / "util" / "ParityFixture.kt"
)

SA_SUBJECTS = DATA_DIR / "sleep_accel" / "subjects"
BID_SUBJECTS = DATA_DIR / "bidsleep" / "subjects"
NEWCASTLE_SUBJECTS = DATA_DIR / "newcastle" / "subjects"
# 지도 **사전학습 풀**. 한 split 으로 같이 학습하므로 정규화 통계도 합동이어야 한다.
# sleep_accel 은 여기 넣지 않는다 — 파인튜닝·평가 전용으로 남겨 보고 수치의
# 비교 가능성을 유지한다(기존 0.30~0.42 와 같은 평가셋이어야 한다).
PRETRAIN_POOL = (BID_SUBJECTS, NEWCASTLE_SUBJECTS)
WISDM_SUBJECTS = DATA_DIR / "wisdm" / "subjects"
PSG_SUBJECTS = DATA_DIR / "sleep_edf" / "subjects"
BOAS_SUBJECTS = DATA_DIR / "boas" / "subjects"
C18_SUBJECTS = DATA_DIR / "challenge2018" / "subjects"
# PSG 분기가 쓰는 코호트 전부. sleep_edf 는 호흡이 1Hz(SC)/없음(ST)이라 호흡 학습이
# 불가능하고, 호흡 6열을 **실제로 채우는 건 BOAS·Challenge 2018 뿐**이다.
# 셋 다 PSG 전용 스칼라 11열 · 원시 4채널로 같은 계약을 지키므로 한 모집단으로 쓴다.
PSG_COHORTS = (PSG_SUBJECTS, BOAS_SUBJECTS, C18_SUBJECTS)
# 정규화 통계는 데이터셋 번들과 함께 보관한다. APSAA 는 오디오 전용이라
# 현재 가속도/PSG 정규화 파이프라인에는 포함하지 않는다.
# ⚠️ 새 소스를 추가할 때 **여기도** 넣어야 한다. 2026-11-14 실측 사고: newcastle 을
# `stats` 의 소스 표에만 넣고 이 목록에서 빠뜨려, ④셀이 sleep_accel/bidsleep/wisdm 을
# 다 끝낸 뒤 `norm_stats_path("newcastle")` 에서 "알 수 없는 데이터셋 소스" 로 죽었다.
# boas/challenge2018 은 합동 통계를 sleep_edf 경로에 쓰므로 자기 파일이 생기지는
# 않지만, 목록에 있어야 같은 종류의 사고가 나지 않는다.
DATASET_SOURCES = ("apsaa", "bidsleep", "sleep_accel", "sleep_edf", "wisdm",
                   "boas", "challenge2018", "newcastle")
LEGACY_ACCEL_NORM_STATS_PATH = DATA_DIR / "bidsleep" / "norm_stats_aggregate.npy"


# 데이터셋 소스 이름 → 그 소스의 정규화 통계 경로.
#
# 왜 소스별로 두는가: 도메인마다 스케일이 완전히 다르다(EEG 는 µV, 가속도는 g 로
# 표준편차가 두 자릿수 차이난다). 한 통계로 묶으면 양쪽 다 망가진다. 번들(tar.gz)에
# 함께 담아 Colab 에서 데이터와 통계가 **같이** 움직이게 한다 — 따로 두면 데이터만
# 새로 올리고 통계는 구버전이 남는 조용한 불일치가 생긴다.
def norm_stats_path(source: str) -> Path:
    source = source.strip().lower()
    if source not in DATASET_SOURCES:
        raise ValueError(f"알 수 없는 데이터셋 소스: {source}")
    return DATA_DIR / source / "norm_stats.npy"


# PSG 4채널은 가속도 (x,y,z,tilt) 자리에 그대로 대응한다.
PSG_CHANNEL_NAMES = ["eeg_fpz_cz", "eeg_pz_oz", "eog_horizontal", "emg_submental"]
DEFAULT_ACCEL_SOURCES = "sleep_accel,bidsleep,wisdm"

# ============================================================
# 1. 채널 레이아웃
# ============================================================
SAMPLE_RATE = 50
WINDOW = 1500  # 50Hz × 30s. BCG(심탄도) 대역이 7~16Hz 라 다운샘플하지 않는다.
EPOCH_SEC = 30
N_CLASSES = 4
CLASS_NAMES = ["Wake", "Light", "Deep", "REM"]

# 모델 입력 계약 버전 — meta.json 과 Kotlin 이 함께 검증한다.
# 1: 초기(스칼라 15열), 2: 심박 6열 + 플래그(스칼라 18열)
# 3: 호흡 주기성(breath_regularity) 추가(스칼라 19열)
# 4: 호흡 6열을 **별 입력 텐서**(breath_input)로 분리 — 입력이 3개가 됐다.
#    스칼라 19열은 그대로다(breath_regularity 는 자리만 남아 0 이다. 지우면 Kotlin
#    상수·fixture·정규화 통계가 전부 다시 바뀌므로, 호흡을 쓰는 쪽은 breath_input 이다).
CONTRACT_VERSION = 5

RAW_CHANNELS = 4
RAW_CHANNEL_NAMES = ["accel_x", "accel_y", "accel_z", "tilt"]

# 스칼라 특징 — 에포크 안에서 상수인 값들. 순서는 Kotlin 과 반드시 일치해야 한다.
SCALAR_NAMES = [
    "act_var_3min", "act_trend_3min",    # 최근 6 에포크(3분) 변동성/추세
    "act_var_5min", "act_trend_5min",    # 최근 10 에포크(5분) — 논문 3 의 3·5분 창 근거
    "act_mean_log",                      # 에포크 tilt 의 p95(log1p) — 이름은 계약상 유지
    "time_feature",                      # 세션 경과시간 / 8시간
    "cycle_sin", "cycle_cos",            # 수면주기(90분) 위상
    "gravity_x", "gravity_y", "gravity_z",  # 에포크 평균 가속도 = 폰 자세
    "tilt_mean",                         # 에포크 평균 tilt = 움직임 양(자세 무관)
    # --- 심박(PPG) 파생 자율신경계 특징. 없는 데이터셋/기기에서는 0 + 플래그 0 이다 ---
    "hr_dbpm",                           # 직전 에포크 대비 BPM 절대 변화(단기 요동)
    "hr_var5",                           # 최근 5 에포크 BPM 중앙값의 표준편차(2.5분 변이)
    "hr_rel",                            # bpm ÷ 누적 중앙값 bpm — 개인차 제거
    "hr_var15",                          # 최근 15 에포크(7.5분) bpm 표준편차
    "hr_rmssd",                           # 최근 11 에포크 bpm 차분의 RMS — RMSSD 대리
    "hr_available",                      # 위 다섯이 실제 값이면 1.0, 결측이면 0.0
    # --- 호흡 주기성. 초음파/마이크에서 추출한 호흡 파형의 규칙성(0~1) ---
    "breath_regularity",                 # 호흡 파형의 자기상관 주기성(0=무작위, 1=완전 주기)
]
N_SCALARS = len(SCALAR_NAMES)

# 심박 **값** 열의 인덱스(플래그 제외). migrate·정규화·학습 드롭아웃이 공유한다.
# ⚠️ 심박 블록은 **연속**이어야 한다. breath_regularity 가 마지막 열이므로 심박 블록은
# 그 앞에 위치한다. `fill_hr_scalars` 가 명시적 인덱스로 채운다.
HR_SCALAR_IDX = (SCALAR_NAMES.index("hr_dbpm"),
                 SCALAR_NAMES.index("hr_var5"),
                 SCALAR_NAMES.index("hr_rel"),
                 SCALAR_NAMES.index("hr_var15"),
                 SCALAR_NAMES.index("hr_rmssd"))
HR_AVAILABLE_IDX = SCALAR_NAMES.index("hr_available")
# 심박 블록의 폭(값 5 + 플래그 1). breath_regularity 가 마지막 열이므로
# 심박 블록은 그 앞에 위치한다.
N_HR_COLUMNS = len(HR_SCALAR_IDX) + 1
# hr_var5 를 만드는 창(에포크). 5 에포크 = 2.5분.
HR_VAR_LOOKBACK = 5
# hr_var15 / hr_rmssd 의 창(에포크). 15 = 7.5분, 11 = 5.5분.
#
# 왜 이 셋을 다 두는가 — 창 길이가 서로 다른 것을 잡는다(인과적 창, 피험자 단위 분할 실측):
#
#                   bidsleep 40명 162,546 에포크      sleep_accel 31명 24,899
#                   Wake   Light   Deep    REM        Wake   Light   Deep    REM
#     hr_var5      0.718   0.554  0.730  0.657       0.640  0.559  0.772  0.681
#     hr_var15     0.765   0.509  0.792  0.630       0.641  0.538  0.829  0.685
#     hr_rmssd     0.732   0.508  0.784  0.637       0.625  0.530  0.832  0.683
#     hr_rel       0.641   0.593  0.504  0.551       0.518  0.651  0.571  0.660
#
# hr_var15·hr_rmssd 가 Deep 에서 hr_var5 를 **넘고**, hr_rel 은 두 데이타셋 모두에서
# **Light 최고 특징**이다(Light 는 가속도만으로는 AUC 0.625 로 가장 정보가 없던 클래스다).
# 다섯을 합치면 GBDT macro F1 이 0.2963 → **0.4533**(bidsleep) / 0.2703 → **0.4112**
# (sleep_accel). 2열만 쓰던 것 대비 +0.157 / +0.141 이라 전부 남긴다.
#
# ⚠️ hr_trend15(15에포크 선형추세)는 두 데이타셋 모두 AUC 0.504~0.589 로 무의미해 **뺐다**.
# ⚠️ hr_quality(표본 밀도 신뢰도)도 **아직 넣지 않는다** — 학습 데이타에는 에포크당 bpm
#    중앙값 하나뿐이라 심박이 있으면 항상 1.0 이 되고, 그러면 모델이 그 열에서 배울 것이
#    없으면서 추론 때 낮은 값이 들어오면 학습에서 본 적 없는 입력이 된다. MESA 의 RR 을
#    워치 해상도로 열화시키는 단계에서 **실제 변동이 생길 때** 함께 넣는다.
HR_VAR15_LOOKBACK = 15
HR_RMSSD_LOOKBACK = 11

# 호흡 주기성 스칼라의 인덱스 — 맨 마지막 열이다.
BREATH_REGULARITY_IDX = SCALAR_NAMES.index("breath_regularity")


# ── 호흡 피처 ──────────────────────────────────────────────────────────────
#
# 왜 호흡인가: 호흡 주기의 **규칙성**이 Deep(규칙적)과 REM(불규칙)을 가르는 생리 신호다.
# 실측에서 REM F1 이 raw 0.03~0.28 로 무너지는데, 가속도만으로는 둘을 가를 정보가 없다.
#
# 왜 학습이 가능한가(이게 설계의 핵심): 배포 기기의 **초음파 도플러**가 재는 양은
# 흉곽 변위이고, 공개 PSG 의 **흉·복부 호흡벨트(RIP)** 가 재는 양도 흉곽 변위다 —
# 물리량이 같다. 반면 둘 다 단위가 임의이므로, **스케일 불변 피처만** 전이된다.
# 아래 6열은 전부 스케일 불변이다(신호에 임의 상수를 곱해도 값이 바뀌지 않는다):
# 주파수(Hz)·시간(초)·비율. 절대 진폭은 쓰지 않는다.
#
# ⚠️ 보유 sleep_edf 로는 계산할 수 없다(실측): 197개 EDF 헤더를 직접 파싱한 결과
# 153개(SC)가 `Resp oro-nasal @ 1Hz`, 44개(ST)는 호흡 채널이 아예 없다. 호흡은
# 0.1~0.6Hz 대역이라 1Hz(에포크당 30샘플)로는 주기 SD·진폭 CV 계산이 불가능하다.
# 그래서 BOAS(PSG_THOR/PSG_ABD @ 256Hz)와 Challenge 2018(ABD/CHEST @ 200Hz)을 쓴다.
#
# ⚠️ 창은 **추적(trailing) 창**이다 — 앱은 밤이 진행되는 동안 단계를 내보내야 하므로
# 미래를 보면 안 된다. 대역통과도 양방향(filtfilt)이 아니라 **인과적 sosfilt** 를 쓴다.
# 아래 6열은 전부 크기·간격 통계라 위상 왜곡의 영향을 받지 않으므로, 인과 필터를 쓰는
# 쪽이 학습과 배포가 같은 값을 내는 유일한 선택이다.
BREATH_LO_HZ = 0.1               # 6 회/분
BREATH_HI_HZ = 0.6               # 36 회/분
BREATH_FS = 8.0                  # 데시메이션 목표. 0.6Hz 호흡을 13샘플/주기로 담는다.
BREATH_WINDOW_SEC = 60           # 추적 창. 호흡 6~36 주기가 들어가 통계가 안정된다.

BREATH_FEATURE_NAMES = [
    "breath_rate",        # 주 피크 주파수(Hz). 0.1~0.6
    "breath_cycle_sd",    # 호흡 간격의 표준편차(초) — 불규칙할수록 크다
    "breath_cycle_cv",    # 간격 변동계수(SD/평균) — 호흡수와 무관한 불규칙성
    "breath_amp_cv",      # 피크-트로프 진폭의 변동계수 — 진폭 요동
    "breath_regularity",  # 스펙트럼 집중도: 주피크±0.05Hz 전력 / 대역 전력 (0~1)
    "breath_quality",     # 대역 SNR: 호흡 대역 전력 / 전체 전력 (0~1). 게이트로 쓴다
]
N_BREATH = len(BREATH_FEATURE_NAMES)
BREATH_QUALITY_IDX = BREATH_FEATURE_NAMES.index("breath_quality")


def _decimate_to(sig, fs, target_fs=BREATH_FS):
    """호흡 대역만 남기려고 샘플레이트를 낮춘다.

    왜 먼저 내리는가: 256Hz 에서 0.1Hz 고역차단은 정규화 주파수가 0.00078 이라
    IIR 설계가 수치적으로 불안정하다. 8Hz 로 내리면 0.025 가 되어 안정된다.
    """
    from fractions import Fraction

    from scipy import signal as sps

    sig = np.asarray(sig, dtype=np.float64)
    if fs <= target_fs * 1.01:
        return sig, float(fs)
    frac = Fraction(target_fs / fs).limit_denominator(200)
    if frac.numerator < 1:
        return sig, float(fs)
    return (sps.resample_poly(sig, frac.numerator, frac.denominator),
            float(fs) * frac.numerator / frac.denominator)


def build_breath_features(breath_signal, fs, n_epochs, epoch_sec=EPOCH_SEC):
    """호흡 파형에서 에포크별 호흡 피처 6열을 만든다.

    breath_signal: (N,) 호흡 파형. RIP 벨트 / 초음파 도플러 복조 신호 / 마이크 추출.
                   단위는 임의여도 된다(아래 6열이 전부 스케일 불변이다).
    fs: breath_signal 의 샘플레이트(Hz).
    n_epochs: 만들 에포크 수. 신호가 짧으면 뒤쪽 에포크는 quality 0 으로 남는다.

    돌려주는 값: (n_epochs, 6) float32. 열 순서는 BREATH_FEATURE_NAMES.
    """
    from scipy import signal as sps

    out = np.zeros((n_epochs, N_BREATH), dtype=np.float32)
    sig = np.asarray(breath_signal, dtype=np.float64).ravel()
    if sig.size < 2 or not np.any(np.isfinite(sig)):
        return out
    sig = np.nan_to_num(sig, nan=0.0, posinf=0.0, neginf=0.0)
    # 신호가 완전히 평평하면(벨트 미착용 등) 계산할 게 없다.
    if float(np.std(sig)) < 1e-12:
        return out
    # ⚠️ 데시메이션 **전에** 평균을 뺀다. resample_poly 는 양 끝을 0 으로 패딩하므로
    # DC 오프셋이 크면 그 자리에서 거대한 계단이 생겨 링잉이 신호 전체로 번진다 —
    # 즉 오프셋만 다른 두 신호가 다른 값을 내게 된다(실측: +1000 오프셋에 최대 3.2 차이).
    # 여기서 한 번 빼면 이후 전 단계가 오프셋 불변이 된다.
    sig = sig - float(np.mean(sig))

    x, fs_d = _decimate_to(sig, fs)
    nyq = fs_d / 2.0
    hi = min(BREATH_HI_HZ, nyq * 0.95)
    if hi <= BREATH_LO_HZ:
        return out
    # 인과 대역통과. 전체 전력(quality 분모)은 필터 **전** 신호에서 재야 의미가 있다.
    sos = sps.butter(4, [BREATH_LO_HZ / nyq, hi / nyq], btype="band", output="sos")
    band = sps.sosfilt(sos, x - x.mean())

    win = int(round(BREATH_WINDOW_SEC * fs_d))
    step = epoch_sec * fs_d
    min_dist = max(1, int(round(fs_d / BREATH_HI_HZ)))  # 0.6Hz 보다 빠른 피크는 호흡이 아니다

    for i in range(n_epochs):
        end = int(round((i + 1) * step))
        if end > len(band):
            break
        seg_b = band[max(0, end - win):end]
        seg_r = x[max(0, end - win):end]
        if len(seg_b) < min_dist * 3:
            continue

        # quality — 호흡 대역 전력이 **변동 전력(AC)** 에서 차지하는 비율.
        # ⚠️ 분모에서 평균을 반드시 뺀다. DC 오프셋은 센서·증폭기의 임의 속성이고,
        # 그걸 분모에 넣으면 오프셋이 큰 기록의 품질이 통째로 0 이 된다 — BOAS sub-5 가
        # 정확히 그랬다(실측: mean -15.5 / AC std 0.94 → 분모가 270배 부풀어 품질
        # 0.00038, AC 기준으로는 0.105). 그 결과 호흡벨트가 멀쩡한 피험자가 "벨트 없음"
        # 으로 버려졌다. 6열 전부가 스케일 **및 오프셋** 불변이어야 RIP↔초음파가 전이된다
        # (나머지 5열은 대역통과를 거친 seg_b 만 쓰므로 이미 오프셋 불변이다).
        seg_ac = seg_r - float(np.mean(seg_r))
        tot = float(np.sum(seg_ac ** 2))
        bnd = float(np.sum(seg_b ** 2))
        if tot <= 1e-20:
            continue
        quality = float(np.clip(bnd / tot, 0.0, 1.0))
        out[i, BREATH_QUALITY_IDX] = quality

        # 스펙트럼: 주 피크 주파수와 그 주변 집중도
        nper = min(len(seg_b), 256)
        freqs, psd = sps.welch(seg_b, fs=fs_d, nperseg=nper)
        mask = (freqs >= BREATH_LO_HZ) & (freqs <= hi)
        if not np.any(mask) or float(psd[mask].sum()) <= 1e-20:
            continue
        band_freqs, band_psd = freqs[mask], psd[mask]
        peak_f = float(band_freqs[int(np.argmax(band_psd))])
        near = np.abs(band_freqs - peak_f) <= 0.05
        out[i, 0] = peak_f                                        # breath_rate
        out[i, 4] = float(band_psd[near].sum() / band_psd.sum())  # regularity

        # 주기·진폭 통계 — 필터된 신호의 피크 간격과 피크-트로프 진폭
        prom = 0.25 * float(np.std(seg_b))
        if prom <= 0:
            continue
        peaks, _ = sps.find_peaks(seg_b, distance=min_dist, prominence=prom)
        if len(peaks) < 3:
            continue
        intervals = np.diff(peaks) / fs_d                         # 초
        mean_iv = float(np.mean(intervals))
        out[i, 1] = float(np.std(intervals))                      # cycle_sd
        if mean_iv > 1e-6:
            out[i, 2] = float(np.std(intervals) / mean_iv)        # cycle_cv
        # 연속 피크 사이의 최저점을 트로프로 보고 진폭을 잰다(강건).
        amps = [seg_b[peaks[k]] - float(np.min(seg_b[peaks[k]:peaks[k + 1]]))
                for k in range(len(peaks) - 1)]
        amps = np.asarray(amps, dtype=np.float64)
        mean_amp = float(np.mean(amps))
        if mean_amp > 1e-12:
            out[i, 3] = float(np.std(amps) / mean_amp)            # amp_cv

    return out


# 가속도 원신호(X, 에포크 × WINDOW × 4)에서 호흡 6열을 만든다 — 매트리스 폰·손목 공통.
#
# 정지 구간의 가속도는 흉곽 변위에서 오는 0.1–0.6Hz 미세움직임을 담는다. x/y/z 각 축에
# build_breath_features 를 돌리고 **에포크마다 quality 가 가장 높은 축**의 6열을 고른다
# (폰이 놓인 방향에 따라 호흡이 실리는 축이 다르다). 6열이 전부 스케일·오프셋 불변이라
# PSG 호흡벨트와 같은 td_breath 투영을 공유할 수 있다.
#
# 실측(2026-11-24, sleep_accel 4-fold = train.py fold 0/2/3/4, GBDT 게이트
# ml/experiments/accel_breath_gate.py): 심박 없는 macro F1 0.470 → 0.503,
# REM 0.280 → 0.371. 대역 스펙트럼 엔트로피를 7번째로 더하면 0.510 이지만 6열과 정보가
# 겹쳐(+0.007) 입력 계약은 6열로 유지한다.
def accel_breath_features(X, fs=None):
    X = np.asarray(X)
    n = len(X)
    if n == 0:
        return np.zeros((0, N_BREATH), dtype=np.float32)
    fs = float(fs) if fs else X.shape[1] / float(EPOCH_SEC)
    per_axis = np.stack([
        build_breath_features(np.asarray(X[:, :, ax], dtype=np.float64).ravel(), fs, n)
        for ax in range(3)
    ])                                                    # (3, n, N_BREATH)
    best = per_axis[:, :, BREATH_QUALITY_IDX].argmax(axis=0)
    return per_axis[best, np.arange(n)].astype(np.float32)


# ── PSG 분기 전용 스칼라 ────────────────────────────────────────────────────
#
# 왜 따로 두는가: PSG 분기의 스칼라 자리에는 그동안 **가속도용 특징을 흉내 낸 값**이
# 들어갔다 — gravity_x/y/z 가 EEG 채널 평균이고 act_mean_log 가 EMG 진폭이었다.
# 의미가 맞지 않는다. 그 자리를 수면다원검사의 실제 판정 지표로 채운다.
#
# 폭이 가속도(19)와 다르므로 model.py 가 PSG 쪽에만 psg_td_scalar 를 따로 만든다.
# 덕분에 PSG 스칼라를 늘려도 배포 입력(scalar_input 19)은 **그대로**다.
#
# 실측 근거 (sleep_edf 24개 기록 31,474 에포크, OvR AUC / 방향 무관):
#
#     피처          Wake   Light    Deep     REM
#     eeg_beta     0.731   0.620   0.964   0.623
#     eeg_delta    0.518   0.542   0.917   0.648
#     eeg_theta    0.565   0.568   0.891   0.736
#     eog_std      0.786   0.800   0.504   0.607
#     emg_rms      0.722   0.606   0.536   0.676
#     (가속도 모델) 0.686  0.536   0.725   0.660
#
# 피험자 분할 로지스틱 회귀로 8개를 합치면 macro F1 **0.5760** / kappa **0.5083** 이다.
# ⚠️ 여기 적혀 있던 비교값 '가속도 모델 0.4231' 은 **파인튜닝을 건너뛴(--eval-only)**
# 수치여서 뺐다. 같은 조건으로 비교하려면 평가셋·심박 조건을 맞춰야 하고, 그 수치는
# TRAINING_GUIDE.md 1절 표에 있다(폰 조건 bidsleep 홀드아웃 macro F1 0.4955 등).
# 밴드끼리 상관이 크지만
# (delta~alpha r = -0.832) **가지치기하면 손해다** — 5개로 줄이면 0.4787 로 떨어진다.
PSG_SCALAR_NAMES = [
    "time_feature",                      # 밤 경과 위치 — 두 모달리티에 공통으로 의미 있다
    "cycle_sin", "cycle_cos",            # 수면주기(90분) 위상
    "eeg_delta", "eeg_theta", "eeg_alpha", "eeg_sigma", "eeg_beta",   # Fpz-Cz 대역 비율
    "eeg2_delta",                        # Pz-Oz 델타 비율 — 두 번째 유도
    "eog_std",                           # 안구 움직임 세기
    "emg_rms",                           # 턱밑 근긴장
]
N_PSG_SCALARS = len(PSG_SCALAR_NAMES)

# 대역 경계(Hz). 총 전력은 0.5~30Hz 로 잡는다 — 그 밖은 대부분 잡음·전원선이다.
PSG_BANDS = ((0.5, 4.0), (4.0, 8.0), (8.0, 12.0), (12.0, 16.0), (16.0, 30.0))
PSG_TOTAL_BAND = (0.5, 30.0)

TIME_FEATURE_SPAN_SEC = 8 * 60 * 60.0
SLEEP_CYCLE_SEC = 90 * 60.0
LOOKBACK_3MIN = 6    # 30초 × 6 = 3분
LOOKBACK_5MIN = 10   # 30초 × 10 = 5분
N_TIME_BUCKETS = 8


# 가속도 벡터 크기. 추세/변동성 특징의 기반 신호.
def activity_magnitude(x, y, z):
    # 3축을 제곱합의 제곱근으로 합친다 — 자세(어느 축이 중력인지)와 무관한 움직임 크기.
    return np.sqrt(
        np.asarray(x, dtype=np.float64) ** 2
        + np.asarray(y, dtype=np.float64) ** 2
        + np.asarray(z, dtype=np.float64) ** 2
    )


# 에포크 평균에서 각 축이 벗어난 정도의 L1 합. 움직임 양의 대리 지표.
def compute_tilt(x, y, z):
    # 각 축이 **이 에포크 평균**에서 벗어난 정도의 L1 합.
    # 평균을 빼므로 폰이 어떤 자세로 놓였든 '얼마나 움직였나'만 남는다.
    return np.abs(x - x.mean()) + np.abs(y - y.mean()) + np.abs(z - z.mean())


# 에포크 활동량 **반송파**. idx 0~3(3·5분 창 std/기울기)과 idx 4 가 모두 이 값에서 나온다.
#
# ⚠️ 2026-11-16: `activity_magnitude`(= sqrt(x^2+y^2+z^2)) 에서 **tilt 평균**으로 바꿨다.
# 전자는 중력에 지배돼 사실상 상수였다 — 배포 상수가 그 증거다(`act_mean_log` 평균
# 0.692425 = log1p(1.0), 표준편차 0.003325). 정규화하면 상수를 0.0033 으로 나눈
# 증폭된 노이즈 채널이 된다.
#
# 실측(피험자 단위, Wake vs 수면 AUC / 단계간 동적범위):
#     mean(|a|)  newcastle 0.357 / bidsleep 0.565   동적범위 0.011 / 0.003
#     mean(tilt) newcastle 0.768 / bidsleep 0.730   동적범위 1.30  / 2.13
# tilt 는 **에포크 평균을 뺀 L1 편차**(compute_tilt)라 중력 DC 가 정의상 제거되고,
# 원시 4번째 채널로 이미 저장돼 있으며 Kotlin 쪽 구현·parity 테스트도 이미 있다.
def epoch_activity(raw_epoch):
    return float(np.mean(np.asarray(raw_epoch, dtype=np.float64)[:, 3]))


# 세션 시작 이후 경과 초를 8시간 기준 0~1 램프로 만든다(미래 정보를 쓰지 않는다).
def causal_time_feature(elapsed_sec):
    # 0~1 램프. 8시간을 넘으면 1.0 에서 포화한다.
    # ⚠️ 미래 정보를 쓰지 않는다(밤 전체 길이로 나누면 라벨 누수가 된다).
    return float(min(max(float(elapsed_sec), 0.0) / TIME_FEATURE_SPAN_SEC, 1.0))


# time_feature 를 FiLM 조건화용 정수 버킷(0~n-1)으로 양자화한다.
def time_feature_bucket(time_feature, n_buckets=N_TIME_BUCKETS):
    # 0~1 을 n_buckets 등분한 정수 버킷으로 양자화한다.
    idx = int(float(time_feature) * n_buckets)
    return int(min(max(idx, 0), n_buckets - 1))


# time_feature 에서 수면주기(90분) 위상을 sin/cos 쌍으로 만든다.
def circadian_channels(time_feature):
    # time_feature(0~1)를 실제 경과 초로 되돌린다.
    elapsed = float(time_feature) * TIME_FEATURE_SPAN_SEC
    # 90분 수면주기를 한 바퀴로 보는 위상. sin/cos 둘 다 주는 이유는
    # 단일 값이면 주기 경계(0 과 1)가 멀리 떨어진 것처럼 보이기 때문이다.
    phase = 2.0 * np.pi * elapsed / SLEEP_CYCLE_SEC
    return float(np.sin(phase)), float(np.cos(phase))


# 과거 활동량 평균 목록에 현재 값을 포함해 선형추세(기울기)와 변동성(표준편차)을 구한다.
def causal_trend_variability(recent_means, current_mean, lookback):
    # 과거 (lookback-1) 개 + 현재 1개로 창을 만든다 — **인과적**이다(미래를 안 본다).
    window = list(recent_means)[-(lookback - 1):] + [current_mean] if lookback > 1 else [current_mean]
    # 점이 3개 미만이면 기울기가 의미 없다(세션 시작 직후). 0 으로 돌려준다.
    if len(window) < 3:
        return 0.0, 0.0
    v = np.asarray(window, dtype=np.float64)
    t = np.arange(len(v), dtype=np.float64)
    # 시간축을 중심화하면 최소제곱 기울기가 단순한 내적 비율로 떨어진다.
    t_c = t - t.mean()
    denom = float(np.sum(t_c ** 2))
    trend = float(np.sum(t_c * (v - v.mean())) / denom) if denom > 0 else 0.0
    return trend, float(np.std(v))


# 한 에포크의 스칼라 특징 벡터 (N_SCALARS,) 를 만든다. onset=None 이면 수면 세션이 아님(WISDM).
def build_epoch_scalars(raw_epoch, recent_means, act_mean, onset_sec):
    # 3분·5분 두 창을 모두 쓴다 — 논문 3 의 이중 창 근거.
    trend3, var3 = causal_trend_variability(recent_means, act_mean, LOOKBACK_3MIN)
    trend5, var5 = causal_trend_variability(recent_means, act_mean, LOOKBACK_5MIN)
    # onset 이 없으면 수면 세션이 아니다(WISDM). 중간값 0.5 로 둔다.
    tf_val = 0.5 if onset_sec is None else causal_time_feature(onset_sec)
    cyc_sin, cyc_cos = circadian_channels(tf_val)
    # 에포크 평균 가속도 = 폰이 놓인 자세(중력 방향).
    gravity = np.asarray(raw_epoch[:, :3], dtype=np.float64).mean(axis=0)
    return np.array([
        var3, trend3, var5, trend5,
        # ⚠️ idx 4 는 반송파의 log1p 가 아니다. 반송파가 tilt 평균이 되면서
        # idx 11 `tilt_mean` 과 **완전히 중복**되기 때문이다. 대신 에포크 안의
        # **p95 tilt** 를 쓴다 — 평균이 지워 버리는 짧은 체동을 잡고, 임계값 같은
        # 파라미터가 없어 기기별로 깨지지 않는다(실측 Wake AUC 0.766/0.728 로
        # mean(tilt) 와 사실상 동급, 동적범위 1.33/2.05).
        float(np.log1p(max(float(np.percentile(
            np.asarray(raw_epoch, dtype=np.float64)[:, 3], 95)), 0.0))),
        tf_val, cyc_sin, cyc_cos,
        gravity[0], gravity[1], gravity[2],
        float(np.asarray(raw_epoch[:, 3], dtype=np.float64).mean()),
        # 심박 열은 여기서 **채우지 않는다**. 에포크 하나만 보고는 hr_var5(5에포크 창)를
        # 만들 수 없고, 직전 에포크와의 차이도 이웃이 있어야 한다. 녹화 전체를 본 뒤
        # `build_hr_scalars()` 가 한 번에 채운다. 여기서는 자리만 0 으로 잡아 둔다.
        # breath_regularity 도 녹화 전체를 본 뒤 `build_breath_regularity()` 가 채운다.
        0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0,
    ], dtype=np.float32)


# FFT 창과 대역 마스크는 에포크마다 같다 — 238,234 에포크를 도는 동안 매번 만들면
# 그것만으로 수십 초가 날아간다. 모듈 수준에서 한 번만 만들어 재사용한다.
_PSG_WINDOW = np.hanning(WINDOW)
_PSG_FREQS = np.fft.rfftfreq(WINDOW, 1.0 / SAMPLE_RATE)
_PSG_BAND_MASKS = tuple((_PSG_FREQS >= lo) & (_PSG_FREQS < hi) for lo, hi in PSG_BANDS)
_PSG_TOTAL_MASK = (_PSG_FREQS >= PSG_TOTAL_BAND[0]) & (_PSG_FREQS < PSG_TOTAL_BAND[1])


# 한 EEG 채널의 대역 전력 비율 5개를 구한다(총 전력 대비).
#
# 절대 전력이 아니라 **비율**을 쓰는 이유: 전극 임피던스·피험자·증폭기에 따라 절대값이
# 몇 배씩 달라지는데 비율은 그 영향을 거의 받지 않는다. 수면 판정 기준 자체도
# "델타가 에포크의 20% 이상" 처럼 비율로 쓰여 있다.
def psg_band_ratios(signal_1d):
    # 해닝 창을 씌워 누설(spectral leakage)을 줄인 뒤 전력 스펙트럼을 만든다.
    power = np.abs(np.fft.rfft(np.asarray(signal_1d, dtype=np.float64) * _PSG_WINDOW)) ** 2
    # 총 전력이 0 이면(채널이 죽은 구간) 0 으로 나누지 않도록 바닥값을 깐다.
    total = max(float(power[_PSG_TOTAL_MASK].sum()), 1e-12)
    return [float(power[mask].sum()) / total for mask in _PSG_BAND_MASKS]


# PSG 에포크 하나의 스칼라 벡터 (N_PSG_SCALARS,) 를 만든다.
#
# epoch_raw 의 채널 순서는 PSG_CHANNEL_NAMES 와 같다:
#   0 = EEG Fpz-Cz, 1 = EEG Pz-Oz, 2 = EOG horizontal, 3 = EMG submental
#
# 심박 스칼라와 달리 **에포크 하나로 완결된다** — 대역 비율도 안구·근긴장 세기도
# 이웃 에포크를 보지 않는다. 그래서 녹화 전체를 쥘 필요 없이 빌더 루프 안에서 끝난다.
def build_psg_scalars(epoch_raw, time_feature):
    raw = np.asarray(epoch_raw, dtype=np.float64)
    cyc_sin, cyc_cos = circadian_channels(time_feature)
    # EEG 1유도(Fpz-Cz)는 5개 대역 전부, 2유도(Pz-Oz)는 델타만 쓴다 — 나머지 대역은
    # 1유도와 상관이 높아 열만 늘리고 정보를 더하지 않는다.
    d1, t1, a1, s1, b1 = psg_band_ratios(raw[:, 0])
    d2 = psg_band_ratios(raw[:, 1])[0]
    return np.array([
        float(time_feature), cyc_sin, cyc_cos,
        d1, t1, a1, s1, b1, d2,
        # EOG 는 진폭의 흩어짐이 곧 안구 운동량이다(평균은 기준선 표류라 의미가 없다).
        float(raw[:, 2].std()),
        # EMG 는 RMS 가 근긴장도다. REM 의 근긴장 소실이 여기서 드러난다.
        float(np.sqrt((raw[:, 3] ** 2).mean())),
    ], dtype=np.float32)


# 녹화 한 건의 에포크별 BPM 에서 hr_dbpm / hr_var5 / hr_available 열을 만든다.
#
# 왜 에포크 루프 밖인가: 두 특징 모두 **이웃 에포크**를 봐야 한다(dbpm 은 직전 1개,
# var5 는 최근 5개). 에포크 하나만 들고는 정의되지 않으므로 녹화 전체를 쥔 뒤 만든다.
#
# 실측 근거 (sleep_accel 24,899 에포크 전수, OvR AUC / 방향 무관):
#
#     피처         Wake   Light    Deep     REM   유효율
#     hr_var5     0.679   0.571   0.775   0.698   99.8%
#     hr_dbpm     0.617   0.551   0.661   0.625   99.7%
#     (모델 전체) 0.686   0.536   0.725   0.660
#
# **hr_var5 스칼라 하나가 177k 파라미터 모델의 Deep·REM 을 이긴다.**
# 둘의 상관은 r=0.587 로 서로 겹치지 않는다 — dbpm 은 단기 요동, var5 는 2.5분 변이다.
#
# ⚠️ 왜 진짜 HRV RMSSD 가 아닌가: 원본 심박 샘플 간격 중앙값이 5초라 30초 에포크당 약
# 6개뿐이고, 이는 RR 간격(박동당 1개, 에포크당 60~100개)이 아니다. 에포크 내 연속차
# RMS 도 재 봤으나 (a) Deep 0.647 / REM 0.608 로 var5 보다 약하고 (b) 31명 중 16명에서
# 에포크 정렬이 어긋났으며 (c) 원본 txt(피험자당 57~71MB)가 Colab tar.gz 에 없어
# 학습 환경에서 아예 만들 수 없다. 그래서 **에포크 해상도의 dbpm 으로 대체**했다.
def build_hr_scalars(bpm_per_epoch):
    """bpm_per_epoch: (N,) 에포크별 BPM 중앙값(없으면 NaN) — `h_<sid>.npy` 그 자체.

    돌려주는 값: (N, 6) = [hr_dbpm, hr_var5, hr_rel, hr_var15, hr_rmssd, hr_available].
    결측은 값 전부 0 이고 그 에포크의 플래그가 0 이 된다 — 학습이 "심박 없음"을
    **값이 아니라 플래그로** 보게 한다.

    ⚠️ 모든 창이 **인과적**이다(과거만 본다). 앱은 스트리밍으로 현재 에포크를 예측하므로
    미래 창을 쓰면 학습/서빙이 어긋난다. `hr_rel` 의 분모도 "그 밤의 중앙값"이 아니라
    **누적 중앙값**인 이유가 그것이다 — 밤 전체 중앙값은 밤이 끝나야 알 수 있다.
    """
    bpm = np.asarray(bpm_per_epoch, dtype=np.float64).ravel()
    n = len(bpm)
    out = np.zeros((n, N_HR_COLUMNS), dtype=np.float32)
    if n == 0:
        return out

    dbpm = np.full(n, np.nan)
    var5 = np.full(n, np.nan)
    rel = np.full(n, np.nan)
    var15 = np.full(n, np.nan)
    rmssd = np.full(n, np.nan)
    # 에포크 간 차분(결측이 끼면 그 자리도 결측). hr_rmssd 의 입력이다.
    diff = np.full(n, np.nan)
    if n > 1:
        both = np.isfinite(bpm[1:]) & np.isfinite(bpm[:-1])
        diff[1:][both] = bpm[1:][both] - bpm[:-1][both]

    for i in range(n):
        # ⚠️ 창은 **녹화 경계를 넘지 않는다** — 앞쪽 에포크는 창이 짧아지고,
        # 유효 샘플이 2개 미만이면 결측으로 둔다.
        w5 = bpm[max(0, i - HR_VAR_LOOKBACK + 1):i + 1]
        w5 = w5[np.isfinite(w5)]
        if len(w5) >= 2:
            var5[i] = float(np.std(w5))
        # hr_var15: 7.5분 변이. var5 보다 느린 자율신경 변동을 잡는다
        # (실측 Deep AUC 0.792 vs var5 0.730).
        w15 = bpm[max(0, i - HR_VAR15_LOOKBACK + 1):i + 1]
        w15 = w15[np.isfinite(w15)]
        if len(w15) >= 2:
            var15[i] = float(np.std(w15))
        # hr_rmssd: 최근 11 에포크 차분의 RMS — RR 간격 RMSSD 의 에포크 해상도 대리.
        wd = diff[max(0, i - HR_RMSSD_LOOKBACK + 1):i + 1]
        wd = wd[np.isfinite(wd)]
        if len(wd) >= 2:
            rmssd[i] = float(np.sqrt(np.mean(wd ** 2)))
        # hr_rel: 지금까지 본 bpm 의 **누적 중앙값** 대비 비율. 피험자 평균 심박을
        # 나눠 없애므로 개인차가 사라진다 — 절대 bpm 은 피험자 지문이 된다.
        past = bpm[:i + 1]
        past = past[np.isfinite(past)]
        if len(past) >= 1 and np.isfinite(bpm[i]):
            med = float(np.median(past))
            if med > 0:
                rel[i] = float(bpm[i]) / med
        # hr_dbpm: 직전 에포크 대비 절대 변화. 둘 다 유효할 때만 만든다.
        if np.isfinite(diff[i]):
            dbpm[i] = abs(float(diff[i]))

    # 가용 판정은 **hr_var5 기준**이다. dbpm 은 첫 에포크에서 반드시 결측이라
    # 그걸 기준으로 삼으면 녹화마다 첫 에포크를 통째로 버리게 된다.
    # 나머지 열은 그 에포크가 가용일 때 결측이면 0 으로 둔다(플래그가 이미 1 이므로
    # 값 0 은 "이 창에서는 정의되지 않음"을 뜻하고, 정규화 통계도 그렇게 본다).
    ok = np.isfinite(var5)
    for col, src in enumerate((dbpm, var5, rel, var15, rmssd)):
        out[ok, col] = np.nan_to_num(src[ok], nan=0.0)
    out[ok, N_HR_COLUMNS - 1] = 1.0
    return out


# ============================================================
# 2. 자세 보정 (매트리스 재질·폰 위치 의존 완화)
# ============================================================
# 중력벡터를 +z 로 보내는 회전행렬을 만든다(Rodrigues). 자세 보정의 핵심.
def rotation_to_align_gravity(gravity_vec):
    g = np.asarray(gravity_vec, dtype=np.float64)
    norm = np.linalg.norm(g)
    if norm < 1e-8:
        return np.eye(3)
    src = g / norm
    dst = np.array([0.0, 0.0, 1.0])
    v = np.cross(src, dst)
    s = np.linalg.norm(v)
    c = float(np.dot(src, dst))
    if s < 1e-8:
        # 이미 정렬됐거나 정반대 방향. 정반대면 x축 180도 회전.
        return np.eye(3) if c > 0 else np.diag([1.0, -1.0, -1.0])
    vx = np.array([[0, -v[2], v[1]], [v[2], 0, -v[0]], [-v[1], v[0], 0]])
    return np.eye(3) + vx + vx @ vx * ((1 - c) / (s ** 2))


# 녹화 전체의 중력 방향을 +z 로 맞춰 X 를 회전한다. tilt 는 회전 의존이라 다시 계산한다.
def canonicalize_orientation(X):
    """X: (N, WINDOW, 4). 피험자/녹화 단위로 **하나의** 회전만 적용한다 —
    에포크마다 따로 돌리면 자세 추정 지터가 그대로 신호에 섞여 에포크 간 연속성이 깨진다."""
    X = np.asarray(X, dtype=np.float32)
    if len(X) == 0:
        return X
    # ⚠️ 회전은 **기록당 한 번만** 구한다. 에포크마다 다시 맞추면 자세 변화(뒤척임)가
    # 지워져 움직임 정보 자체가 사라진다. 중앙값을 쓰는 이유는 큰 움직임 구간에
    # 끌려가지 않기 위해서다.
    gravity = np.median(X[:, :, :3].reshape(-1, 3).astype(np.float64), axis=0)
    R = rotation_to_align_gravity(gravity)
    rotated = X[:, :, :3].astype(np.float64) @ R.T
    # tilt 는 회전 **후** 좌표에서 다시 계산한다 — 평균 대비 편차라 회전 불변이지만,
    # 앞 3채널이 바뀌었으므로 같은 기준으로 다시 뽑아야 일관된다.
    tilt = np.abs(rotated - rotated.mean(axis=1, keepdims=True)).sum(axis=-1)
    return np.concatenate(
        [rotated.astype(np.float32), tilt[..., None].astype(np.float32)], axis=-1
    )


# ============================================================
# 3. 정규화 통계
# ============================================================
# 여러 소스의 X_*.npy / S_*.npy 를 한 모집단으로 보고 Welford 병합으로 mean/std 를 구한다.
def compute_norm_stats(directories, canonicalize=True, save_path=None,
                       n_scalars=N_SCALARS, scalar_names=None, label=None):
    # PSG 도메인은 스칼라 폭이 다르다(가속도 15 / PSG 11). 같은 함수를 쓰되 폭만 바꾼다.
    scalar_names = scalar_names or SCALAR_NAMES
    # 심박 열은 가속도 도메인에만 있다. PSG 에는 없으므로 마스킹 집계를 건너뛴다.
    hr_idx = HR_SCALAR_IDX if n_scalars == N_SCALARS else ()
    hr_flag = HR_AVAILABLE_IDX if n_scalars == N_SCALARS else None
    x_files = []
    for d in directories:
        if d.exists():
            x_files.extend(sorted(d.glob("X_*.npy")))
    if not x_files:
        print(f"경고: {[str(d) for d in directories]} 에 X_*.npy 가 없습니다.")
        return None

    def welford(n_total, mean, m2, batch):
        # Welford 온라인 병합 — 전체를 메모리에 올리지 않고 평균/분산을 누적한다
        # (bidsleep 만으로도 float32 4GB 라 한 번에 못 올린다).
        n_b = batch.shape[0]
        if n_b == 0:
            return n_total, mean, m2
        mean_b, m2_b = batch.mean(axis=0), batch.var(axis=0) * n_b
        n_new = n_total + n_b
        delta = mean_b - mean
        mean = mean + delta * (n_b / n_new)
        m2 = m2 + m2_b + delta ** 2 * (n_total * n_b / n_new)
        return n_new, mean, m2

    nx, x_mean, x_m2 = 0, np.zeros(RAW_CHANNELS), np.zeros(RAW_CHANNELS)
    ns, s_mean, s_m2 = 0, np.zeros(n_scalars), np.zeros(n_scalars)
    # 심박 열은 **가용 에포크만** 따로 누적한다. 결측을 0 으로 채운 채 전체 평균을 내면
    # bidsleep(심박 0%)이 섞이는 순간 평균이 0 쪽으로 끌려가고, 정작 심박이 있는
    # sleep_accel 에포크가 전부 양의 큰 z 값이 되어 버린다.
    n_hr, hr_mean, hr_m2 = 0, np.zeros(max(len(hr_idx), 1)), np.zeros(max(len(hr_idx), 1))
    hr_vals = []
    used = 0

    for xf in x_files:
        sf = xf.with_name(xf.name.replace("X_", "S_", 1))
        if not sf.exists():
            print(f"  ⚠️ 스칼라 파일 없음, 제외: {xf.name}")
            continue
        X = np.load(xf, mmap_mode="r")
        # 구버전 채널 수의 파일이 섞이면 조용히 틀린 통계가 나온다 — 건너뛴다.
        if X.shape[-1] != RAW_CHANNELS:
            print(f"  ⚠️ 채널 {X.shape[-1]}개(기대 {RAW_CHANNELS}), 제외: {xf.name}")
            continue
        Xa = canonicalize_orientation(np.asarray(X)) if canonicalize else np.asarray(X)
        nx, x_mean, x_m2 = welford(nx, x_mean, x_m2, Xa.reshape(-1, RAW_CHANNELS).astype(np.float64))
        S = np.load(sf).astype(np.float64)
        # X 와 같은 이유로 열 수도 검사한다 — 구버전 12열 S 가 섞이면 통계가 조용히 틀린다.
        if S.shape[-1] != n_scalars:
            hint = ("hr_scalars" if n_scalars == N_SCALARS else "psg_scalars")
            print(f"  ⚠️ 스칼라 {S.shape[-1]}개(기대 {n_scalars}), 제외: {sf.name}"
                  f"  → `make_dataset.py migrate --source {hint}` 를 먼저 돌리세요")
            continue
        ns, s_mean, s_m2 = welford(ns, s_mean, s_m2, S)
        if hr_flag is not None:
            avail = S[:, hr_flag] > 0.5
            if avail.any():
                n_hr, hr_mean, hr_m2 = welford(
                    n_hr, hr_mean, hr_m2, S[np.ix_(avail, list(hr_idx))])
        hf = xf.with_name(xf.name.replace("X_", "h_", 1))
        if hf.exists():
            h = np.load(hf).astype(np.float64)
            hr_vals.append(h[np.isfinite(h)])
        used += 1
        del X, Xa, S

    # ⚠️ "파일이 한 개도 없다" 와 "파일은 있는데 폭이 다르다" 는 **다른 사고**다.
    # 전자는 빌드/전개가 안 된 것이고 후자는 migrate 가 안 돈 것이다. 구분해 말한다.
    _who = f" [{label}]" if label else ""
    if nx == 0:
        if not x_files:
            raise ValueError(
                f"통계를 계산할 X_*.npy 가 없습니다{_who} — 그 소스는 **빌드/전개되지 "
                f"않았습니다**. 디렉터리만 있고 비어 있는 상태라면 통계 소스 목록에서 "
                f"빼거나 빌드를 먼저 끝내세요.")
        raise ValueError(f"통계를 계산할 원시 샘플이 없습니다{_who}.")
    # ⚠️ `ns`(스칼라 에포크)를 따로 검사한다. 예전에는 `nx`(원시 샘플)만 봤는데,
    # 스칼라 폭이 전부 어긋나 한 파일도 통과하지 못하면 ns=0 이 되어
    # `sqrt(s_m2 / 0)` → **NaN 통계가 "성공"으로 저장**됐다(실측: bidsleep 18열 S 를
    # 19열 기대로 돌렸을 때 s_std 에 NaN 13개). 그 통계로 학습하면 입력이 전부 NaN 이다.
    if ns == 0:
        raise ValueError(
            f"스칼라 통계를 계산할 에포크가 없습니다{_who} — 모든 S_*.npy 의 열 수가 "
            f"기대({n_scalars})와 다릅니다. 위 '스칼라 N개(기대 M개), 제외' 경고를 "
            f"확인하고 해당 소스를 다시 빌드하세요.")

    # m2(제곱합)를 표본 수로 나눠 분산 → 표준편차.
    x_std = np.sqrt(x_m2 / nx)
    s_std = np.sqrt(s_m2 / ns)

    # 심박 열을 가용 에포크 통계로 덮어쓴다. 심박이 있는 에포크가 하나도 없으면
    # 평균 0 / 표준편차 1 로 둬서 정규화가 항등이 되게 한다(열이 통째로 0 이므로 무해).
    for k, idx in enumerate(hr_idx):
        if n_hr > 1:
            s_mean[idx] = hr_mean[k]
            s_std[idx] = np.sqrt(hr_m2[k] / n_hr)
        else:
            s_mean[idx], s_std[idx] = 0.0, 1.0
    # ⚠️ 가용 플래그는 **정규화하지 않는다**. 0/1 그대로 모델에 들어가야
    # "심박이 없다"는 신호가 보존된다. 정규화하면 결측이 음수 상수가 되어
    # 다른 특징과 구분이 흐려진다.
    if hr_flag is not None:
        s_mean[hr_flag], s_std[hr_flag] = 0.0, 1.0
        print(f"  심박 가용 에포크 {n_hr:,} / 전체 {ns:,} = {n_hr / max(ns, 1):.1%}"
              f"  (hr_dbpm {s_mean[hr_idx[0]]:.2f}±{s_std[hr_idx[0]]:.2f},"
              f" hr_var5 {s_mean[hr_idx[1]]:.2f}±{s_std[hr_idx[1]]:.2f})")
    hr = np.concatenate(hr_vals) if hr_vals else np.array([])
    stats = {
        "x_mean": x_mean.astype(np.float32),
        # std 가 0 에 가까우면 정규화에서 0 으로 나눈다 — 1.0 으로 바꿔 막는다.
        "x_std": np.where(x_std < 1e-6, 1.0, x_std).astype(np.float32),
        "s_mean": s_mean.astype(np.float32),
        "s_std": np.where(s_std < 1e-6, 1.0, s_std).astype(np.float32),
        "hr_mean": np.float32(hr.mean() if len(hr) else 70.0),
        "hr_std": np.float32(hr.std() if len(hr) else 10.0),
        "raw_channel_names": RAW_CHANNEL_NAMES,
        "scalar_names": scalar_names,
        "canonicalized": bool(canonicalize),
    }
    save_path = save_path or norm_stats_path("bidsleep")
    save_path.parent.mkdir(parents=True, exist_ok=True)
    np.save(save_path, stats)
    print(f"성공: {save_path}")
    print(f"  파일 {used}개 / 원시 샘플 {nx:,} / 에포크 {ns:,} / 심박 유효 {len(hr):,}")
    print(f"  자세 보정(canonicalize) = {canonicalize}")
    print(f"  심박 평균 {stats['hr_mean']:.1f} ± {stats['hr_std']:.1f} BPM")
    return stats


# 정규화 통계의 스칼라 폭이 실제 S 배열과 같은지 검사한다. 다르면 **즉시 멈춘다**.
def check_scalar_stats_width(stats, n_cols, hint=""):
    """왜 조용히 패딩하면 안 되는가(실측):

    스칼라를 18→19열로 늘린 뒤 디스크의 norm_stats 는 18열로 남아 있었다.
    train/postprocess 양쪽에 mean 0 / std 1 패딩이 들어 있어 학습·평가가 그대로
    돌았고, 같은 불일치가 `load_weights` 에서는 스칼라 투영층(td_scalar)을 통째로
    건너뛰게 만들었다 — 즉 **사전학습 표현 없이** 학습한 결과를 성능으로 보고했다.
    패딩은 결함을 감추는 코드였으므로 지웠다. 폭이 다르면 통계를 다시 만들어야 한다.
    """
    n_stats = len(np.asarray(stats["s_mean"]))
    if n_stats == n_cols:
        return
    where = f" ({hint})" if hint else ""
    raise SystemExit(
        f"정규화 통계의 스칼라 폭이 데이터와 다릅니다{where}: "
        f"통계 {n_stats}열 != 데이터 {n_cols}열" + chr(10) +
        "해결 — 해당 소스의 통계를 다시 만드세요:" + chr(10) +
        "  python preprocess.py stats --domain accel "
        "--sources sleep_accel,bidsleep,wisdm" + chr(10) +
        "  python preprocess.py stats --domain psg --sources sleep_edf")


# ============================================================
# 5. 디코딩 파리티 fixture 상수
# ============================================================
# ⚠️ 아래 네 값은 Kotlin `SleepStageTransitions` 의 기본값과 **같아야** 한다.
# fixture 가 이 값들을 함께 내보내고 테스트가 그걸로 디코더를 구성하므로,
# 한쪽이 바뀌면 테스트가 바로 깨진다(그게 의도다).
DECODE_FIXTURE_TRANSITION = np.array([
    [0.700000, 0.280000, 0.010000, 0.010000],   # Wake  ->
    [0.050000, 0.800000, 0.080000, 0.070000],   # Light ->
    [0.010101, 0.151515, 0.838384, 0.000000],   # Deep  -> (Deep->REM 금지)
    [0.050505, 0.202020, 0.000000, 0.747475],   # REM   -> (REM->Deep 금지)
], dtype=np.float64)

# 8버킷(1시간 단위) × 4클래스 배수. 초반부는 Deep 이 흔하고 REM 이 거의 없다.
# ⚠️ Kotlin `SleepStageTransitions.DEFAULT_TIME_PRIOR` 와 **같은 값**이어야 한다 —
# fixture 가 실제로 배포되는 상수를 검사하게 하려는 것이다. 한쪽만 바꾸면 테스트가
# 엉뚱한 값으로 통과해 버린다(배포 표를 손으로 적은 폴백에서 실측값으로 바꿀 때 겪었다).
DECODE_FIXTURE_TIME_PRIOR = np.array([
    [3.847340, 0.480492, 1.990591, 0.050492],
    [0.776238, 0.841062, 1.989324, 0.705225],
    [0.559359, 0.844297, 1.595750, 1.041362],
    [0.390027, 1.223391, 0.724736, 1.064466],
    [0.311996, 1.288540, 0.295384, 1.268783],
    [0.382786, 1.220747, 0.174040, 1.427468],
    [0.615940, 1.107699, 0.111826, 1.555356],
    [0.719037, 1.170280, 0.069628, 1.440956],
], dtype=np.float64)

DECODE_FIXTURE_STRENGTH = 0.5
# 바이어스를 **0 이 아닌 값**으로 둔다 — 전부 0 이면 그 단계를 건너뛰어 검사가 안 된다.
DECODE_FIXTURE_CLASS_BIAS = np.array([0.0, 0.0, 0.25, 0.60], dtype=np.float64)
DECODE_FIXTURE_TEMPERATURE = 1.0
# fixture 는 Viterbi **켠** 경로를 대조한다. 배포 기본값(USE_VITERBI)은 측정에 따라
# 바뀌지만(현재 false), fixture 가 그 값을 따라가면 Viterbi 구현이 깨져도
# 테스트가 조용히 통과한다. 그래서 fixture 는 켠 쪽으로 고정하고, Kotlin 테스트는
# 이 상수를 디코더 생성자에 **명시적으로** 넘긴다.
DECODE_FIXTURE_USE_VITERBI = True


# ============================================================
# 4. Kotlin parity
# ============================================================
# float 배열을 Kotlin floatArrayOf 리터럴로 포맷한다.
def to_kotlin_array(name, values):
    # Kotlin 은 float 리터럴에 f 접미사가 필요하다. 소수 6자리면 parity 허용치(1e-5)에 충분하다.
    body = ", ".join(f"{v:.6f}f" for v in np.asarray(values).ravel())
    return f"actual val {name} = floatArrayOf({body})"


# SleepStageClassifier.kt 에서 `val <name> = floatArrayOf(...)` 값을 읽는다.
def parse_kotlin_array(source, name):
    # Kotlin 을 파싱하지 않고 상수 선언만 정규식으로 긁는다 — 값 비교에는 이걸로 충분하다.
    #
    # ⚠️ 줄 주석을 **먼저 지운다**. 리터럴 안에 설명 주석을 달 수 있는데, 그 주석에
    # 괄호가 하나라도 들어 있으면 아래 `[^)]*` 가 거기서 끊겨 값이 잘린다(실제로
    # "(mean 0 / std 1)" 때문에 터졌다). 주석을 지우면 그 두 가지가 한 번에 사라진다.
    cleaned = re.sub(r"//[^\n]*", "", source)
    m = re.search(rf"val\s+{re.escape(name)}\s*=\s*floatArrayOf\(([^)]*)\)", cleaned)
    if not m:
        return None
    # Kotlin float 리터럴의 f 접미사를 떼고 숫자로 바꾼다.
    return np.array([float(v.strip().rstrip("fF")) for v in m.group(1).split(",") if v.strip()],
                     dtype=np.float32)


# 앱의 정규화 상수가 방금 계산한 통계와 같은지 검사하고, 다르면 붙여넣을 리터럴을 출력한다.
def check_kotlin_parity(stats):
    expected = {
        "RAW_CHANNEL_MEAN": stats["x_mean"], "RAW_CHANNEL_STD": stats["x_std"],
        "SCALAR_MEAN": stats["s_mean"], "SCALAR_STD": stats["s_std"],
    }
    # 앱 상수는 손으로 유지하는 값이라 드리프트가 생긴다. 파일을 직접 읽어 대조한다.
    if not CLASSIFIER_KT.exists():
        print(f"\n⚠️ Kotlin 파일을 찾지 못해 비교를 건너뜁니다: {CLASSIFIER_KT}")
        ok = False
    else:
        source = CLASSIFIER_KT.read_text(encoding="utf-8")
        ok = True
        for name, exp in expected.items():
            actual = parse_kotlin_array(source, name)
            if actual is None:
                print(f"❌ {name} 을(를) {CLASSIFIER_KT.name} 에서 찾지 못했습니다.")
                ok = False
            elif len(actual) != len(exp):
                print(f"❌ {name} 길이 불일치: 앱 {len(actual)} != 계산값 {len(exp)}")
                ok = False
            elif not np.allclose(actual, exp, atol=1e-6):
                worst = int(np.argmax(np.abs(actual - exp)))
                print(f"❌ {name} 값 불일치. 최대 차이 인덱스 {worst}: "
                      f"앱 {actual[worst]:.6f} != 계산값 {exp[worst]:.6f}")
                ok = False
            else:
                print(f"✅ {name}: 앱 상수가 계산값과 일치")

    if not ok:
        print(f"\n→ {CLASSIFIER_KT.name} 의 상수를 아래로 교체하세요:\n")
        for name, exp in expected.items():
            print("        " + to_kotlin_array(name, exp))
    return ok


# 합성 에포크로 Kotlin 테스트용 parity fixture 를 생성한다(양쪽 특징 계산식 대조용).
# 기기 디코더(Kotlin)와 파이썬 디코딩 체인이 같은 경로를 내는지 대조할 fixture 를 만든다.
#
# 왜 필요한가: 두 구현은 **서로 다른 파일·다른 언어**라 조용히 갈라진다. 실제로
# `SleepHypnogramDecoder` 에는 클래스 바이어스·시간 prior·다수결 롤백이 통째로 빠져
# 있었고(= 시간 prior 0 설정, 실측상 최악), 그걸 잡아낼 장치가 없었다.
#
# fixture 는 **디코더를 구성하는 상수까지 전부** 싣는다. 테스트가 그 값으로 디코더를
# 만들기 때문에, 한쪽 기본값만 바뀌어도 대조가 무의미해지는 일이 없다.
def build_decode_fixture(n_epochs=48, seed=20260102):
    # 순환 임포트를 피하려고 함수 안에서 가져온다(postprocess 가 preprocess 를 임포트한다).
    from postprocess import decode_full

    rng = np.random.default_rng(seed)
    # 그럴듯한 하룻밤을 만든다 — 입면 Wake, 전반부 Deep 우세, 후반부 REM 우세.
    # 디코딩 체인의 모든 단계(짧은 구간 흡수·REM 잠복·다수결)가 실제로 발동하도록
    # 1에포크짜리 잡음 구간을 일부러 섞는다.
    # ⚠️ **밤 초반에 REM 블록을 일부러 넣는다.** 시간 prior 는 0~1h 의 REM 배수가
    # 0.05(20배 억제)라 그 구간의 REM 을 눌러야 한다 — 그래야 fixture 가 "prior 가
    # 실제로 결정을 바꾸는가"를 검사할 수 있다. 초반 REM 이 없으면 prior 가 방출확률과
    # 같은 방향이라 켜나 끄나 결과가 같아지고, 망가진 prior 를 영영 못 잡는다(실측으로 겪었다).
    truth = ([0] * 3 + [3] * 4 + [1] * 3 + [2] * 7 + [1] * 3 + [3] * 2 + [1] * 5
             + [2] * 5 + [1] * 4 + [3] * 6 + [1] * 3 + [0] * 3)
    truth = (truth * ((n_epochs // len(truth)) + 1))[:n_epochs]
    probs = np.full((n_epochs, N_CLASSES), 0.12, dtype=np.float64)
    for i, c in enumerate(truth):
        probs[i, c] += 0.42
    # 확신을 일부러 약하게 둔다. 확률이 또렷하면 어떤 체인을 쓰든 같은 답이 나와
    # 파리티 검사가 아무것도 걸러내지 못한다.
    probs += rng.normal(0.0, 0.11, probs.shape)
    probs = np.clip(probs, 1e-4, None)
    probs /= probs.sum(axis=1, keepdims=True)

    # 밤 경과시간 비율(0~1). 8시간 기준이라 48 에포크(24분)면 아주 앞부분만 쓰게 되므로,
    # 버킷 8개를 모두 밟도록 밤 전체에 고르게 퍼뜨린다.
    time_features = np.linspace(0.0, 0.99, n_epochs, dtype=np.float64)

    decoded, _ = decode_full(
        probs, DECODE_FIXTURE_TRANSITION,
        use_night_prior=True, use_majority=True,
        decode_temperature=DECODE_FIXTURE_TEMPERATURE,
        use_viterbi=DECODE_FIXTURE_USE_VITERBI,
        time_features=time_features,
        time_prior=DECODE_FIXTURE_TIME_PRIOR,
        time_prior_strength=DECODE_FIXTURE_STRENGTH,
        class_bias=DECODE_FIXTURE_CLASS_BIAS,
    )
    return probs, time_features, np.asarray(decoded, dtype=np.int32)


# Kotlin 테스트용 fixture 를 생성한다 — 에포크 특징과 디코딩 경로를 양쪽에서 대조하기 위한 것.
# 두 묶음을 싣는다: (1) 합성 가속도 신호에서 뽑은 원시 head + 스칼라 18개,
# (2) 48 에포크 확률열과 파이썬 `decode_full` 이 낸 기대 경로 + 그걸 만든 상수 전부.
# 상수까지 싣는 이유: 테스트가 기본값으로 디코더를 만들면 한쪽 기본값이 바뀌었을 때
# 무엇이 틀렸는지 알 수 없다.
def export_parity_fixture(n_epochs=4):
    from collections import deque

    rng = np.random.default_rng(20260101)
    raw_epochs, scalars, act_means = [], [], []
    recent_means = deque(maxlen=LOOKBACK_5MIN)
    t = np.linspace(0, EPOCH_SEC, WINDOW, endpoint=False)
    for e in range(n_epochs):
        # 재현 가능한 합성 신호: 저주파 호흡 + BCG 대역 + 잡음 + 축별 중력 오프셋.
        base = 0.02 * np.sin(2 * np.pi * 0.25 * t) + 0.01 * np.sin(2 * np.pi * 9.0 * t)
        x = (base + 0.1 + 0.002 * rng.standard_normal(WINDOW)).astype(np.float32)
        y = (base * 0.5 - 0.2 + 0.002 * rng.standard_normal(WINDOW)).astype(np.float32)
        z = (base * 0.3 - 0.95 + 0.002 * rng.standard_normal(WINDOW)).astype(np.float32)
        raw = np.column_stack([x, y, z, compute_tilt(x, y, z)]).astype(np.float32)
        act_mean = epoch_activity(raw)
        raw_epochs.append(raw)
        act_means.append(act_mean)
        scalars.append(build_epoch_scalars(raw, recent_means, act_mean, e * EPOCH_SEC))
        recent_means.append(act_mean)

    newline_join = ",\n".join

    def kt_rows(arr, indent="        "):
        # 2차원 배열을 Kotlin floatArrayOf 행들로 편다.
        return newline_join(
            f"{indent}floatArrayOf({', '.join(f'{v:.8f}f' for v in row)})" for row in arr
        )

    # 원시 에포크는 1500×4 라 그대로 싣기엔 너무 크다 → 앞 16샘플만 fixture 로 쓴다.
    head = np.array([r[:16] for r in raw_epochs], dtype=np.float32)
    names_literal = ", ".join(f'"{n}"' for n in SCALAR_NAMES)
    raw_literal = newline_join(
        "        arrayOf(\n" + kt_rows(ep, "            ") + "\n        )" for ep in head
    )
    scalars_literal = kt_rows(np.array(scalars))
    # ⚠️ 반송파를 **명시적으로** 싣는다. 예전에는 Kotlin 테스트가 act_mean_log 열을
    # exp(x)-1 로 역산했는데, idx 4 가 p95(tilt) 로 바뀌면서 그 역산이 성립하지 않는다.
    act_means_literal = "        " + ", ".join(f"{v:.8f}f" for v in act_means)

    # 디코딩 파리티 — 확률·시간·기대 경로와 **그걸 만든 상수들**을 함께 싣는다.
    dec_probs_arr, dec_tf_arr, dec_expected_arr = build_decode_fixture()
    dec_probs = kt_rows(dec_probs_arr)
    dec_transition = kt_rows(DECODE_FIXTURE_TRANSITION)
    dec_prior = kt_rows(DECODE_FIXTURE_TIME_PRIOR)
    dec_bias = ', '.join(f'{v:.8f}f' for v in DECODE_FIXTURE_CLASS_BIAS)
    dec_strength = f'{DECODE_FIXTURE_STRENGTH:.8f}'
    dec_temp = f'{DECODE_FIXTURE_TEMPERATURE:.8f}'
    dec_use_viterbi = 'true' if DECODE_FIXTURE_USE_VITERBI else 'false'
    dec_tf = '        ' + ', '.join(f'{v:.8f}f' for v in dec_tf_arr)
    dec_expected = ', '.join(str(int(v)) for v in dec_expected_arr)
    body = f'''package com.soundsleeper.app.util

/**
 * `ml/script/preprocess.py export-fixture` 가 생성한 파일 — 직접 수정하지 마세요.
 *
 * Python 과 Kotlin 의 에포크 특징 계산식이 같은지 대조하는 fixture 입니다.
 * RAW_HEAD: 에포크별 원시 채널 앞 16샘플 (x, y, z, tilt)
 * SCALARS : 에포크별 스칼라 특징 {N_SCALARS}개 — 순서는 {SCALAR_NAMES}
 * DECODE_*: 기기 디코더가 파이썬 `decode_full` 과 같은 경로를 내는지 대조하는 fixture
 */
object ParityFixture {{
    const val WINDOW = {WINDOW}
    const val RAW_CHANNELS = {RAW_CHANNELS}
    const val N_SCALARS = {N_SCALARS}
    const val EPOCH_SEC = {EPOCH_SEC}

    val SCALAR_NAMES = arrayOf({names_literal})

    val RAW_HEAD: Array<Array<FloatArray>> = arrayOf(
{raw_literal}
    )

    val SCALARS: Array<FloatArray> = arrayOf(
{scalars_literal}
    )

    /** 에포크별 활동량 반송파(= tilt 평균). 3·5분 창 특징의 입력입니다. */
    val ACT_MEANS = floatArrayOf(
{act_means_literal}
    )

    // ── 디코딩 파리티 ──────────────────────────────────────────────
    // 테스트는 **아래 상수로 디코더를 구성해야** 한다. 기본값을 쓰면
    // 한쪽이 바뀌었을 때 무엇이 틀렸는지 알 수 없다.
    val DECODE_TRANSITION: Array<FloatArray> = arrayOf(
{dec_transition}
    )

    val DECODE_TIME_PRIOR: Array<FloatArray> = arrayOf(
{dec_prior}
    )

    val DECODE_CLASS_BIAS = floatArrayOf({dec_bias})
    const val DECODE_TIME_PRIOR_STRENGTH = {dec_strength}f
    const val DECODE_TEMPERATURE = {dec_temp}f
    /** 이 fixture 가 전제하는 Viterbi 설정. 테스트가 생성자에 명시적으로 넘긴다. */
    const val DECODE_USE_VITERBI = {dec_use_viterbi}

    /** 에포크별 클래스 확률 (디코딩 입력). */
    val DECODE_PROBS: Array<FloatArray> = arrayOf(
{dec_probs}
    )

    /** 같은 길이의 밤 경과시간 비율(0~1). 시간 prior 버킷 색인에 쓴다. */
    val DECODE_TIME_FEATURES = floatArrayOf(
{dec_tf}
    )

    /** 파이썬 `decode_full` 이 낸 최종 경로. Kotlin 결과가 이것과 같아야 한다. */
    val DECODE_EXPECTED = intArrayOf({dec_expected})
}}
'''
    PARITY_FIXTURE_OUT.parent.mkdir(parents=True, exist_ok=True)
    PARITY_FIXTURE_OUT.write_text(body, encoding="utf-8")
    print(f"생성: {PARITY_FIXTURE_OUT}")
    print(f"  에포크 {n_epochs}개 / 원시 head 16샘플 × {RAW_CHANNELS}채널 / 스칼라 {N_SCALARS}개")
    print(f"  디코딩 fixture {len(dec_expected_arr)} 에포크 (클래스 바이어스·시간 prior·Viterbi·규칙·다수결 전부 적용)")


# CLI — 정규화 통계 계산(stats), 앱 상수 일치 검사, fixture 생성.
def main():
    p = argparse.ArgumentParser(description="정규화 통계 · Kotlin parity · fixture")
    sub = p.add_subparsers(dest="cmd", required=True)

    st = sub.add_parser("stats", help="정규화 통계 계산 + Kotlin parity 검사")
    st.add_argument("--domain", choices=["accel", "psg"], default="accel",
                    help="accel=가속도 소스별 통계(소스마다 따로) / psg=PSG 코호트 **합동** 통계 1개(sleep_edf 경로에 저장)")
    st.add_argument("--sources", default=DEFAULT_ACCEL_SOURCES,
                    help="쉼표 구분. 가속도: sleep_accel, bidsleep, wisdm. "
                         "PSG: sleep_edf, boas, challenge2018 — **합동으로 한 번에** "
                         "내야 한다(모델의 psg_ 분기가 통계 하나를 쓴다). "
                         "예: --domain psg --sources sleep_edf,boas")
    st.add_argument("--no-canonicalize", action="store_true",
                    help="자세 보정을 끄고 통계를 낸다(ablation)")

    sub.add_parser("export-fixture", help="Kotlin parity fixture 생성")
    args = p.parse_args()

    if args.cmd == "stats":
        table = {"sleep_accel": SA_SUBJECTS, "bidsleep": BID_SUBJECTS,
                 "wisdm": WISDM_SUBJECTS, "sleep_edf": PSG_SUBJECTS,
                 "boas": BOAS_SUBJECTS, "challenge2018": C18_SUBJECTS,
                 "newcastle": NEWCASTLE_SUBJECTS}
        sources = args.sources
        if args.domain == "psg" and sources == DEFAULT_ACCEL_SOURCES:
            # 기본은 **빌드된 PSG 코호트 전부**다 — BOAS 를 빌드했는데 통계에서
            # 빠지면 호흡 분기가 엉뚱한 스케일로 학습된다.
            sources = ",".join(n for n, d in (("sleep_edf", PSG_SUBJECTS),
                                              ("boas", BOAS_SUBJECTS),
                                              ("challenge2018", C18_SUBJECTS))
                               if d.exists())
        source_names = [source.strip().lower() for source in sources.split(",") if source.strip()]
        unknown = sorted(set(source_names) - set(table))
        if unknown:
            raise SystemExit(f"통계를 지원하지 않는 소스: {', '.join(unknown)}")
        psg_ok = {"sleep_edf", "boas", "challenge2018"}
        if args.domain == "psg" and not set(source_names) <= psg_ok:
            raise SystemExit(f"PSG 통계 소스는 {sorted(psg_ok)} 만 지원합니다.")
        if args.domain == "accel" and set(source_names) & psg_ok:
            raise SystemExit(f"{sorted(set(source_names) & psg_ok)} 는 "
                             f"`--domain psg` 로 별도 계산해야 합니다.")

        # ⚠️ PSG 통계는 **코호트 합동**으로 한 번만 낸다. 모델의 psg_ 분기는 통계
        # 하나를 쓰므로(train.run_cotrain 이 norm_stats_path("sleep_edf") 를 읽는다),
        # sleep_edf·BOAS·Challenge 2018 을 한 모집단으로 보고 평균/표준편차를 구해야
        # 세 코호트가 같은 스케일로 들어간다. 소스별로 따로 내면 어느 한쪽이 어긋난다.
        if args.domain == "psg":
            dirs = [table[s] for s in source_names]
            print(f"PSG 합동 통계: {', '.join(source_names)}")
            stats = compute_norm_stats(
                dirs, canonicalize=False,
                save_path=norm_stats_path("sleep_edf"),
                n_scalars=N_PSG_SCALARS, scalar_names=PSG_SCALAR_NAMES,
                label="PSG 합동: " + ", ".join(source_names),
            )
            if stats is None:
                raise SystemExit("PSG 통계를 만들지 못했습니다 — 빌드된 데이터가 없습니다.")
            print(f"  스칼라 {len(stats['s_mean'])}열 → {norm_stats_path('sleep_edf')}")
            return

        # ⚠️ 디렉터리만 있고 S_*.npy 가 없는 소스를 그대로 넣으면 ValueError 로
        # 전체가 죽는다(실측: ③-c 가 중단돼 /content/data/newcastle 만 남은 상태에서
        # ④셀이 그걸 소스에 넣어 통계가 통째로 실패했다). 먼저 걸러 내고 알린다.
        empty = [s for s in source_names
                 if not list(table[s].glob("S_*.npy"))] if args.domain == "accel" else []
        if empty:
            print(f"⚠️ S_*.npy 가 없어 통계에서 제외: {', '.join(empty)} "
                  f"(빌드/전개가 끝나지 않은 소스다)")
            source_names = [s for s in source_names if s not in empty]
            if not source_names:
                raise SystemExit("통계를 낼 소스가 하나도 없습니다 — 빌드를 먼저 끝내세요.")

        for source in source_names:
            is_psg = False
            stats = compute_norm_stats(
                [table[source]],
                canonicalize=not args.no_canonicalize,
                save_path=norm_stats_path(source),
                n_scalars=N_SCALARS,
                scalar_names=SCALAR_NAMES,
                label=source,
            )
            if stats is None:
                continue
            if is_psg:
                print()
                print("sleep_edf PSG 통계 — Kotlin parity 검사는 건너뜁니다")
                for n, m, s in zip(PSG_CHANNEL_NAMES, stats["x_mean"], stats["x_std"]):
                    print(f"  {n:16s} 평균 {m:9.3f}  표준편차 {s:8.3f} µV")
                print()
                print(f"PSG 스칼라 {N_PSG_SCALARS}개:")
                for n, m, s in zip(PSG_SCALAR_NAMES, stats["s_mean"], stats["s_std"]):
                    print(f"  {n:16s} 평균 {m:9.4f}  표준편차 {s:8.4f}")
            elif source == "sleep_accel":
                print()
                print("=== sleep_accel Kotlin 상수 일치 검사 ===")
                check_kotlin_parity(stats)
        # 사전학습 풀(bidsleep + newcastle)은 **한 split 으로** 학습하므로 합동 통계가
        # 필요하다. run_pretrain 이 bidsleep 경로를 읽으므로 그 자리에 덮어쓴다 —
        # 소스별로 따로 두면 Newcastle 피험자가 bidsleep 스케일로 정규화되어 어긋난다.
        pool = [n for n in ("bidsleep", "newcastle")
                if n in source_names and table[n].exists()
                and list(table[n].glob("S_*.npy"))]
        if len(pool) > 1:
            print(f"사전학습 풀 합동 통계: {', '.join(pool)}")
            st = compute_norm_stats(
                [table[n] for n in pool], canonicalize=not args.no_canonicalize,
                save_path=norm_stats_path("bidsleep"),
                n_scalars=N_SCALARS, scalar_names=SCALAR_NAMES,
                label="사전학습 풀: " + ", ".join(pool))
            if st is not None:
                print(f"  ⚠️ {norm_stats_path('bidsleep')} 에 **합동** 통계를 저장했다 "
                      f"(bidsleep 단독이 아니다). run_pretrain 이 이걸 읽는다.")

    elif args.cmd == "export-fixture":
        export_parity_fixture()


if __name__ == "__main__":
    main()
