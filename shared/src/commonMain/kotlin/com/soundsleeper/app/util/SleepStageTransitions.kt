package com.soundsleeper.app.util

import kotlin.math.pow

/**
 * 수면 단계 간 전이 확률과 생리학적 제약.
 *
 * 왜 앱에 있나: 학습 쪽 모델에는 CRF(`ml/script/model.py`의 `TransitionCRF`)가 붙어 있지만
 * **그 CRF는 .tflite 로 나가지 않는다** — `ml/script/convert.py`가 emission logits 위에
 * Softmax만 씌워 내보내기 때문이다. 그래서 기기에서는 전이 제약이 전혀 걸리지 않은 채
 * 매 epoch 독립적으로 argmax 를 하고 있었고, 히프노그램이 Deep↔REM 을 1분 단위로 튀는
 * 결과가 나올 수 있었다. 디코딩을 기기 쪽으로 옮겨 그 제약을 실제 사용자에게 적용한다.
 *
 * 인덱스 순서는 학습 쪽 `CLASS_NAMES`(`ml/script/train.py`)와 같다: 0=Wake, 1=Light, 2=Deep, 3=REM.
 */
object SleepStageTransitions {

    const val WAKE = 0
    const val LIGHT = 1
    const val DEEP = 2
    const val REM = 3

    /**
     * 기본 전이 확률(행=이전 단계, 열=다음 단계).
     *
     * `ml/script/train.py`의 `POPULATION_TRANSITION_PRIOR`와 같은 값에서 출발하되,
     * 생리학적으로 성립하지 않는 **Deep↔REM 직접 전이를 0으로 막고** 행을 다시 정규화했다.
     * 실제 수면에서 깊은수면(N3)과 REM 사이에는 반드시 얕은수면 구간이 끼어든다.
     *
     * ⚠️ 학습이 끝나면 이 값을 **학습된 CRF 전이행렬로 교체**해야 한다 —
     * `ml/script/convert.py`가 `sleep_model.meta.json`에 기록한 `transition_matrix`를
     * 그대로 붙여 넣는다(교체용 Kotlin 리터럴도 같이 출력된다).
     */
    // 2026-11-26 갱신: 밤 단위 피처 모델(sleep_model.tflite, contract 6) 배포와 함께
    // Kaggle v9 `20261126_034533_deploy_fold0of1` run 의 transition_matrix.npy 로 교체.
    // 이 값 + 바이어스 0 + 시간 prior 0.5 + Viterbi 로 bid 홀드아웃 macro F1 0.676 을 쟀다.
    val DEFAULT_MATRIX: Array<FloatArray> = arrayOf(
        floatArrayOf(0.886397f, 0.097435f, 0.002569f, 0.013600f), // Wake ->
        floatArrayOf(0.104355f, 0.774185f, 0.073570f, 0.047890f), // Light ->
        floatArrayOf(0.053625f, 0.065121f, 0.870553f, 0.010701f), // Deep ->
        floatArrayOf(0.047111f, 0.033595f, 0.000995f, 0.918298f), // REM ->
    )

    /**
     * 생리학적으로 불가능한 전이. [maskImpossible]이 이 쌍의 확률을 0으로 만든다.
     * 학습된 행렬을 그대로 가져오더라도(데이터 잡음으로 작은 값이 남아 있을 수 있다)
     * 이 마스킹은 항상 한 번 더 적용한다.
     */
    private val IMPOSSIBLE = listOf(DEEP to REM, REM to DEEP)

    /**
     * 불가능한 전이를 0으로 만들고 각 행을 다시 확률분포로 정규화한다.
     * 어떤 행이 통째로 0이 되면(이론상 없지만) 균등분포로 되돌려 Viterbi 가 -무한대에
     * 갇히지 않게 한다.
     */
    fun maskImpossible(matrix: Array<FloatArray>): Array<FloatArray> {
        val out = Array(matrix.size) { r -> matrix[r].copyOf() }
        for ((from, to) in IMPOSSIBLE) {
            if (from < out.size && to < out[from].size) out[from][to] = 0f
        }
        for (row in out) {
            val sum = row.sum()
            if (sum <= 0f) {
                row.fill(1f / row.size)
            } else {
                for (i in row.indices) row[i] = row[i] / sum
            }
        }
        return out
    }

    /**
     * 단계별 최소 지속 epoch 수. 이보다 짧은 구간은 [SleepHypnogramDecoder]가 이웃 단계로 흡수한다.
     *
     * Wake 가 1인 이유: 한밤중의 짧은 각성(arousal)은 실제로 30초~1분이라 눌러 버리면
     * 오히려 사실과 멀어진다. 반대로 Deep/REM 이 30초만 나타났다 사라지는 것은 사실상
     * 전부 분류 잡음이다.
     */
    val MIN_RUN_EPOCHS = intArrayOf(
        1, // Wake
        1, // Light
        3, // Deep  (90초)
        3, // REM   (90초)
    )

    /**
     * 수면 개시(첫 비-Wake epoch) 이후 REM 이 나타날 수 있는 최소 지연 — 20 epoch = 10분.
     *
     * 정상 수면에서 첫 REM 은 보통 입면 후 70~110분 뒤다. 10분은 그보다 훨씬 느슨하게 잡은
     * 값으로, "입면 직후 REM" 같은 명백한 오분류만 걷어내고 정상 변이는 건드리지 않는다.
     */
    const val REM_LATENCY_EPOCHS = 20

    /**
     * 윈도 다수결 롤백 창 크기(epoch). 창 안에서 **혼자만 다른** epoch 를 창의 최빈 단계로
     * 되돌린다. `ml/script/postprocess.py` 의 `MAJORITY_WINDOW` 와 같아야 한다.
     */
    const val MAJORITY_WINDOW = 5

    // ========================================================================
    // 디코딩 상수 — 평가 파이프라인과 **같은 체인**을 기기에서 돌리기 위한 값들
    // ========================================================================
    //
    // ⚠️ 왜 생겼나: 기기 디코더가 오랫동안 `Viterbi → 최소길이 → REM 잠복` 만 돌았는데,
    // 보고 수치를 만드는 파이썬 체인은 그 앞뒤에 **클래스 바이어스 · 시간 prior ·
    // 전이 온도 · 다수결 롤백**을 더 돌린다. 즉 앱은 `시간 prior = 0` 설정으로 동작했고,
    // 그건 실측상 **가장 나쁜 설정**이다(구 체크포인트 fold 0 기준):
    //
    //     tp0   + viterbi on   macro F1 0.3456 / REM F1 0.000  ← 기기가 하던 것
    //     tp0   + viterbi off  macro F1 0.3663 / REM F1 0.091
    //     tp0.5 + viterbi off  macro F1 0.4704 / REM F1 0.350  ← 보고 수치
    //
    // 모델을 아무리 잘 학습해도 이 단계가 없으면 그 이득이 사용자에게 가지 않는다.

    /**
     * 밤 경과시간 버킷별 클래스 배수 (행=버킷 8개 = 1시간 단위, 열=클래스 4개).
     * `time_feature`(경과시간/8시간, 0~1)를 버킷으로 양자화해 그 행을 확률에 곱한다.
     *
     * 아래는 **bidsleep 학습 분할 30명에서 실측한 값**이다
     * (`ml/script/convert.py` 가 `time_prior.npy` 를 이 리터럴로 찍어 준다).
     *
     * ⚠️ 손으로 적은 폴백을 쓰고 있었는데 **실측이 훨씬 강했다** — 0~1h 의 Wake 배수가
     * 실측 3.85 인데 폴백은 1.80 이었고, 7~8h 의 Deep 은 실측 0.07 인데 폴백은 0.15 였다.
     * 방향만 맞고 크기가 절반 수준이라 시간 prior 의 효과를 그만큼 깎아 먹고 있었다.
     *
     * 배포 모델을 새로 학습하면 그 run 의 값으로 다시 교체할 것 — 학습 분할이 달라지면
     * 표도 달라진다.
     */
    // 2026-11-26 갱신: v9 `20261126_034533_deploy_fold0of1` run 의 time_prior.npy([DEFAULT_MATRIX] 와 같은 run).
    val DEFAULT_TIME_PRIOR: Array<FloatArray> = arrayOf(
        floatArrayOf(2.947174f, 0.521312f, 2.011902f, 0.021430f), // 0~1h
        floatArrayOf(0.822161f, 0.847483f, 1.900956f, 0.740675f), // 1~2h
        floatArrayOf(0.526565f, 0.912216f, 1.663587f, 0.966095f), // 2~3h
        floatArrayOf(0.497214f, 1.165355f, 0.806065f, 1.122290f), // 3~4h
        floatArrayOf(0.462626f, 1.276998f, 0.432058f, 1.201038f), // 4~5h
        floatArrayOf(0.572930f, 1.198598f, 0.310110f, 1.376629f), // 5~6h
        floatArrayOf(0.610999f, 1.156294f, 0.257486f, 1.474524f), // 6~7h
        floatArrayOf(1.523662f, 0.980629f, 0.178326f, 1.327685f), // 7~8h
    )

    /**
     * 시간 prior 의 세기. `배수 = 1 + strength * (표 − 1)` 로 1.0 쪽으로 당긴다.
     * 0 이면 끔, 1 이면 표 그대로. **0.5 가 32조합 전수 스윕의 최적값**이다
     * (kappa: strength 0 / 0.5 / 0.75 / 1.0 = 0.1516 / **0.2170** / 0.2119 / 0.2046).
     */
    const val TIME_PRIOR_STRENGTH = 0.5f

    /**
     * 클래스별 로그 바이어스 — `p * exp(bias)` 후 재정규화. 순서는 Wake/Light/Deep/REM.
     *
     * 왜 필요한가(실측): REM 은 사후확률 순위는 맞는데 argmax 1등을 거의 못 한다
     * (OvR AUC 0.6~0.7 인데 argmax F1 0.07 수준). 바이어스가 그걸 확률 단계에서 고친다.
     * 현재 `sleep_model.tflite` 를 심박 없는 폰 조건으로 bidsleep 홀드아웃에서 재면
     * 이 값이 실제로 이득이다 — 최소 클래스 F1 **0.119 → 0.384**, macro 0.3543 → 0.4148.
     *
     * ⚠️ **이 값은 체크포인트 전용이다. 모델을 바꾸면 반드시 다시 맞춰야 한다.**
     * 같은 값을 파인튜닝 전 cotrain 체크포인트에 그대로 가져다 쓰면 **Light 가
     * F1 0.602 → 0.005 로 무너진다**(macro 0.5016 → 0.3729). 한 모델에서 이득인
     * 바이어스가 다른 모델에서는 재앙이다.
     *
     * 만드는 법: `postprocess.py evaluate --run-dir <run> --no-hr --class-bias auto`
     * — **검증 피험자로만** 찾는다(테스트로 맞추면 누수). 목적함수 기본값은
     * `min_f1`(최소 클래스 F1)이다. macro 로 맞추면 탐색이 다수 클래스 Light 를 팔아
     * 평균을 사므로, "전 단계 F1" 목표와 정반대로 움직인다.
     * `convert.py` 가 그 값을 전제 디코딩 설정과 함께 리터럴로 찍어 준다.
     */
    // 2026-11-12 갱신: fold2(20261112_052210_hr15_fold2of5), bidsleep 홀드아웃 검증 5명 기준.
    // ⚠️ 예전 값들과 목적함수가 다르다 — 에포크별 최소 클래스 F1이 아니라 **밤 전체 합산
    // 비율(%) 오차**를 최소화하도록 좌표상승으로 찾았다(ml/script/aggregate_calibration.py).
    // 리포트 화면이 에포크 단위가 아니라 "어젯밤 Deep 18%" 같은 집계만 보여주므로, 사용자가
    // 체감하는 정확도는 min_f1보다 이 지표와 더 직결된다. 실측(bidsleep 테스트 6명):
    //   이 바이어스    — 풀링 집계 오차 5.43%p / 피험자별 평균 8.20%p / macro F1 0.4273
    //   구 바이어스(그대로 재사용 시) — 풀링 집계 오차 12.98%p (REM을 28%→54%로 거의 2배 과다예측)
    //   바이어스 0     — 풀링 집계 오차 13.25%p
    // 집계 오차를 줄이려 했는데 macro F1도 **같이** 올랐다(0.40→0.4273) — 트레이드오프가 아니었다.
    //
    // ⚠️ 2026-11-26: 위 값들은 **딥모델 체크포인트 전용**이었다. 배포 모델이 밤 단위 피처 GBDT
    // (class_weight balanced 로 학습해 확률이 이미 균형)로 바뀌면서 바이어스를 0 으로 둔다 —
    // bid val 게이트(6명)에서 바이어스 0 + 시간 prior 0.5 + Viterbi 가 0.646 으로 최선이었고,
    // 그 설정으로 bid 홀드아웃 macro F1 0.676 을 쟀다(ml/script/feature_model.py).
    val DEFAULT_CLASS_BIAS = floatArrayOf(0f, 0f, 0f, 0f)

    /**
     * 전이행렬 평탄화 온도 `A^(1/T)`. T 가 클수록 단계 전환이 싸진다.
     * 1.0 이면 그대로. REM 이 Viterbi 에 지워질 때 1.5~2.0 을 쓴다.
     */
    const val DECODE_TEMPERATURE = 1.0f

    /**
     * Viterbi 를 쓸지. 파이썬 `decode_full(use_viterbi=...)` 와 같은 스위치다.
     *
     * ⚠️ 2026-11-12: 배포 체크포인트가 `20261112_052210_hr15_fold2of5`로 바뀌면서 위
     * deploy_fold0of1 기준 on/off 실측(아래 옛 수치)은 이 체크포인트에는 더 이상 유효하지
     * 않다 — USE_VITERBI는 체크포인트마다 뒤집히는 값이라고 바로 아래 문단에 적혀 있다.
     * 이번 [DEFAULT_CLASS_BIAS] 탐색(aggregate_calibration.py)은 **on 상태로만** 돌렸고
     * off 와 비교 스윕은 안 했다 — `true` 유지는 보수적 선택이지 이 체크포인트로 재확인된
     * 값은 아니다. 다음에 `postprocess.py evaluate --no-hr --viterbi on off`로 재스윕할 것.
     *
     * 참고용(구버전, deploy_fold0of1 기준— 더 이상 유효하지 않음):
     *     bidsleep 홀드아웃(6명 22,117 에포크)   on 최소 F1 0.384 / macro 0.4148
     *                                           off 최소 F1 0.369 / macro 0.4075
     *
     * ⚠️ **체크포인트마다 뒤집힌다 — 값으로 외우지 말 것.** 파인튜닝하지 않은
     * cotrain 체크포인트에서는 **반대로** 끄는 쪽이 한참 낫다(같은 홀드아웃, 그 모델에
     * 맞춰 재튜닝한 바이어스 기준: off 최소 F1 **0.4222** / macro 0.4955 vs
     * on 0.2466 / 0.4738). 방출확률이 약하면 자기전이 질량이 구간을 과도하게 늘려
     * REM 을 먹어 버리는데, 그 강도가 모델마다 다르다.
     *
     * 새 모델을 학습하면 `postprocess.py evaluate --no-hr --viterbi on off` 로 다시
     * 스윕해 이 값을 정한다. `convert.py` 가 어느 쪽이었는지 바이어스와 함께 찍어 준다.
     */
    const val USE_VITERBI = true

    /** 전이행렬을 온도 T 로 평탄화하고 행을 다시 정규화한다(T=1 이면 복사본만 돌려준다). */
    fun flattenTransitions(matrix: Array<FloatArray>, temperature: Float): Array<FloatArray> {
        if (temperature == 1f) return Array(matrix.size) { matrix[it].copyOf() }
        val inv = 1.0 / temperature.toDouble()
        return Array(matrix.size) { r ->
            // 0 을 그대로 거듭제곱하면 0 이 유지된다 — 파이썬도 1e-12 로 clip 한 뒤 올린다.
            val row = DoubleArray(matrix[r].size) {
                kotlin.math.max(matrix[r][it].toDouble(), 1e-12).pow(inv)
            }
            val sum = row.sum()
            FloatArray(row.size) { (row[it] / sum).toFloat() }
        }
    }
}
