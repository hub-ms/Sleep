package com.soundsleeper.app.platform

/**
 * 온디바이스 모델의 입력 레이아웃 — 학습 코드(`ml/script/preprocess.py`)와 **반드시 같아야**
 * 하는 유일한 정의입니다.
 *
 * 💡 이 상수들은 원래 SleepStageClassifier의 expect/actual 안에 있어서 androidMain / iosMain /
 * jvmMain 세 곳에 똑같이 복제돼 있었습니다. 복제된 값은 조용히 어긋납니다 — 실제로 과거에
 * androidMain이 `NUM_CLASSES = 5`를 선언한 채 4클래스 모델을 돌려 출력 텐서 크기 계산이
 * 어긋났습니다. 플랫폼과 무관한 값이므로 commonMain 한 곳에 모읍니다.
 *
 * 💡 **입력이 2개로 나뉘었습니다(7채널 → raw 4채널 + 스칼라 19개).**
 * 이전 설계는 7채널을 전부 (1500,) 로 펼쳐 넣었는데, 그중 activity_variability /
 * activity_trend / time_feature 3개는 **에포크 안에서 상수**라 1500번 복제된 중복이었습니다
 * (입력 텐서의 43%가 같은 값의 반복이었고 CNN 첫 레이어가 그 전부를 컨볼루션했습니다).
 * 지금은 파형만 CNN(raw_input)으로 보내고 스칼라는 Dense(scalar_input)로 따로 보냅니다.
 */
object AccelChannels {

    /** 모델이 한 에포크에 기대하는 타임스텝 수 (50Hz × 30초). */
    const val WINDOW_SIZE = 1500

    /** 에포크 길이(초). */
    const val EPOCH_SEC = 30

    /** raw_input 채널 수. `preprocess.py`의 RAW_CHANNELS와 같아야 합니다. */
    const val NUM_CHANNELS = 4

    /** scalar_input 길이. `preprocess.py`의 N_SCALARS와 같아야 합니다. */
    const val NUM_SCALARS = 19

    /** 출력 클래스 수: 0=Wake, 1=Light(N1+N2), 2=Deep(N3+N4), 3=REM. */
    const val NUM_CLASSES = 4

    // ── raw_input 채널 인덱스 (preprocess.py의 RAW_CHANNEL_NAMES 순서) ─────────
    const val CH_ACCEL_X = 0
    const val CH_ACCEL_Y = 1
    const val CH_ACCEL_Z = 2

    /** 에포크 평균에서 각 축이 벗어난 정도의 L1 합 = |x-avgX|+|y-avgY|+|z-avgZ|. */
    const val CH_TILT = 3

    const val SC_ACT_VAR_3MIN = 0
    const val SC_ACT_TREND_3MIN = 1
    const val SC_ACT_VAR_5MIN = 2
    const val SC_ACT_TREND_5MIN = 3

    /** 에포크 활동량 평균의 log1p. */
    const val SC_ACT_MEAN_LOG = 4

    /** 세션 시작 이후 경과 시간 / 8시간 (상한 1.0). */
    const val SC_TIME_FEATURE = 5

    /** 수면주기(90분) 위상의 sin/cos. */
    const val SC_CYCLE_SIN = 6
    const val SC_CYCLE_COS = 7

    /** 에포크 평균 가속도 = 폰이 놓인 자세. */
    const val SC_GRAVITY_X = 8
    const val SC_GRAVITY_Y = 9
    const val SC_GRAVITY_Z = 10

    /** 에포크 평균 tilt = 자세와 무관한 움직임 양. */
    const val SC_TILT_MEAN = 11

    // ── 심박 파생 자율신경계 특징 (스마트워치 / Health Connect) ──────────────
    // 폰 자체에는 심박 센서가 없다. 워치가 연결돼 있으면 [HeartRateSource] 가 채우고,
    // 없으면 **다섯 값 모두 0 + 플래그 0** 으로 보낸다. 학습에서 --hr-dropout 이
    // 창 단위로 심박을 꺼 가며 똑같은 상태를 보여 주므로 train/serve 괴리가 없다.
    //
    // 실측(인과적 창, 피험자 단위 분할) — 이 다섯이 왜 다 있는지:
    //
    //                bidsleep 40명 162,546 에포크    sleep_accel 31명 24,899
    //                Wake  Light  Deep   REM         Wake  Light  Deep   REM
    //   hr_var5     0.718  0.554 0.730  0.657       0.640 0.559 0.772  0.681
    //   hr_var15    0.765  0.509 0.792  0.630       0.641 0.538 0.829  0.685
    //   hr_rmssd    0.732  0.508 0.784  0.637       0.625 0.530 0.832  0.683
    //   hr_rel      0.641  0.593 0.504  0.551       0.518 0.651 0.571  0.660
    //
    // 다섯을 합치면 GBDT macro F1 이 0.2963 → 0.4533(bidsleep) / 0.2703 → 0.4112
    // (sleep_accel). hr_rel 은 두 데이타셋 모두 **Light 최고 특징**이고, Light 는
    // 가속도만으로는 AUC 0.625 로 가장 정보가 없던 클래스다.

    /** 직전 에포크 대비 BPM 절대 변화. 심박 소스가 없으면 0. */
    const val SC_HR_DBPM = 12

    /** 최근 5 에포크 BPM 중앙값의 표준편차(2.5분). 심박 소스가 없으면 0. */
    const val SC_HR_VAR5 = 13

    /**
     * 에포크 bpm ÷ **그때까지 본 bpm 의 누적 중앙값**. 개인 평균 심박을 나눠 없앤다.
     *
     * ⚠️ 분모가 "그 밤의 중앙값"이 아니라 **누적** 중앙값인 이유: 밤 전체 중앙값은
     * 밤이 끝나야 알 수 있어 실시간 경로에서 쓸 수 없다(쓰면 미래 정보 누수다).
     */
    const val SC_HR_REL = 14

    /** 최근 15 에포크(7.5분) bpm 표준편차 — var5 보다 느린 변동. 없으면 0. */
    const val SC_HR_VAR15 = 15

    /** 최근 11 에포크 bpm 차분의 RMS — RR 간격 RMSSD 의 에포크 해상도 대리. 없으면 0. */
    const val SC_HR_RMSSD = 16

    /** 위 다섯이 실제 측정이면 1.0, 없으면 0.0. */
    const val SC_HR_AVAILABLE = 17

    // ── 호흡 주기성 (초음파/마이크에서 추출) ──────────────────────────────
    // 깊은수면은 호흡이 규칙적이고, REM/Wake 는 불규칙하므로 수면 단계 분류에
    // 직접적인 신호가 된다. APSAA 실측: Deep median 0.62, Wake 0.19, REM 0.38.
    // 앱에서 초음파 호흡 측정이 활성화되면 이 열이 채워지고, 없으면 0 이다.
    const val SC_BREATH_REGULARITY = 18

    /** SC_* 인덱스 순서와 같은 스칼라 이름. */
    val SCALAR_NAMES = arrayOf(
        "act_var_3min", "act_trend_3min", "act_var_5min", "act_trend_5min",
        "act_mean_log", "time_feature", "cycle_sin", "cycle_cos",
        "gravity_x", "gravity_y", "gravity_z", "tilt_mean",
        "hr_dbpm", "hr_var5", "hr_rel", "hr_var15", "hr_rmssd", "hr_available",
        "breath_regularity",
    )

    /**
     * `time_feature` 정규화 기준(밀리초) = 8시간.
     *
     * 💡 학습은 원래 `경과 / 야간_전체_길이`를 쓰고 있었는데, 밤이 끝나야 알 수 있는 값이라
     * 추론 시 계산이 불가능하고 "지금 밤의 97% 지점"이라는 라벨 누수에 가까웠습니다. 앱이 쓰던
     * 이 고정 8시간 정의에 학습을 맞췄습니다(preprocess.py의 TIME_FEATURE_SPAN_SEC).
     */
    const val TIME_FEATURE_SPAN_MS = 8L * 60L * 60L * 1000L

    /** 수면주기 길이(밀리초) = 90분. cycle_sin/cycle_cos의 주기입니다. */
    const val SLEEP_CYCLE_MS = 90L * 60L * 1000L

    /** 3분 창에서 추세/변동성을 계산할 때 되돌아보는 에포크 수 (6 × 30초). */
    const val LOOKBACK_3MIN = 6

    /** 5분 창 — 논문 3의 3·5분 이중 창 근거. */
    const val LOOKBACK_5MIN = 10

    // ── 심박 창 길이. `preprocess.py` 의 같은 이름 상수와 반드시 일치해야 한다 ──────
    // 어긋나면 모델이 학습 때와 다른 창의 변동성을 받는데, 값이 그럴듯해서 조용히 틀린다.

    /** hr_var5 창(에포크). 5 × 30초 = 2.5분. */
    const val HR_VAR_LOOKBACK = 5

    /** hr_var15 창(에포크). 15 × 30초 = 7.5분. */
    const val HR_VAR15_LOOKBACK = 15

    /** hr_rmssd 창(에포크). 11 × 30초 = 5.5분. */
    const val HR_RMSSD_LOOKBACK = 11

    /**
     * 심박 블록의 폭(값 5 + 플래그 1). `preprocess.py` 의 N_HR_COLUMNS 와 같다.
     * scalar_input 의 **마지막** 이만큼이 심박이고 [SC_HR_AVAILABLE] 가 맨 끝이다.
     */
    const val NUM_HR_COLUMNS = 6

    /**
     * 호흡 피처 열 수 — 모델의 **세 번째 입력**(`breath_input (1, CONTEXT_LEN, 6)`)이다.
     *
     * 왜 스칼라 19열에 섞지 않았는가: 호흡은 가속도 분기와 PSG 분기가 **같은 투영
     * 레이어(td_breath)를 공유**해야 전이된다. 공개 PSG 의 흉·복부 호흡벨트(RIP)와
     * 폰의 초음파 도플러는 같은 물리량(흉곽 변위)을 재고, 6열이 전부 스케일·오프셋
     * 불변이라 값의 의미가 같다. 스칼라처럼 분기별로 투영을 나누면 PSG 라벨로 배운
     * "호흡 불규칙 → REM" 매핑이 폰 조건으로 전달되지 않는다.
     *
     * 순서는 `preprocess.BREATH_FEATURE_NAMES` 와 **반드시** 같아야 한다:
     *   0 breath_rate · 1 breath_cycle_sd · 2 breath_cycle_cv
     *   3 breath_amp_cv · 4 breath_regularity · 5 breath_quality
     *
     * ⚠️ 마지막 열(breath_quality)은 모델 안에서 **곱셈 게이트**로 쓰인다. 0 을 보내면
     * 호흡 임베딩이 통째로 0 이 되어 "호흡 없음"과 정확히 같은 입력이 된다 —
     * 초음파 측정이 꺼져 있으면 6열 전부 0 을 보내면 된다.
     */
    const val NUM_BREATH = 6

    /** breath_quality 열의 인덱스. 게이트로 쓰이는 열이다. */
    const val BR_QUALITY = 5

    /**
     * m/s² → g 변환 계수.
     *
     * 🐛 학습/서빙 단위 불일치: Android `Sensor.TYPE_ACCELEROMETER`는 **m/s²**를 돌려줍니다
     * (정지 상태에서 크기 ≈ 9.81). 반면 학습 데이터인 가속도(Sleep-Accel의
     * `*_acceleration.txt`, BIDSleep의 `motion.csv`)는 **g** 단위입니다(정지 시 ≈ 1.0).
     * 변환 없이 넣으면 정지 상태의 z축을 학습 통계로 정규화했을 때 약 **-14 sigma**가 되어
     * 온디바이스 추론이 사실상 무의미해집니다.
     *
     * 모델 입력을 만들 때만 g로 변환합니다. 움직임 보정 로직(SignalProcessor,
     * countMovements)은 계속 m/s² 기준으로 동작하므로 그쪽 값은 변환하지 않습니다.
     */
    const val MS2_TO_G = 1.0f / 9.80665f
}
