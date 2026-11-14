package com.soundsleeper.app.util

import com.soundsleeper.app.platform.AccelChannels
import com.soundsleeper.app.platform.SleepStageClassifier
import com.soundsleeper.app.domain.model.EnvironmentFeature
import com.soundsleeper.app.domain.model.SleepAnalysis
import com.soundsleeper.app.enum_.PredictionStageType
import io.github.aakira.napier.Napier
import kotlin.time.Clock
import kotlin.math.sqrt

private const val TAG = "SleepAnalyzer"
private const val RAW_GYRO_X = 3
private const val RAW_GYRO_Y = 4
private const val RAW_GYRO_Z = 5

/** 이 이상의 움직임 에너지가 있으면 깊은수면(N3)일 수 없다고 본다. */
private const val MOTION_AWAKE_THRESHOLD = 0.5f

/**
 * 측정 중 30초마다 들어오는 원시 센서 윈도우를 실제 수면 단계로 분류하는 핵심 클래스.
 * [AndroidTrackingManager.handleWindow]가 매 윈도우마다 [analyzeWindow]를 호출하며,
 * 내부적으로 특징 계산([SleepFeatureBuilder])과 모델 추론([SleepStageClassifier])을 연결한다.
 */
class SleepAnalyzer(private val classifier: SleepStageClassifier) {

    // 🐛 버그 수정: 모델은 한 번에 CONTEXT_LEN(60)개의 연속된 epoch를 컨텍스트로 요구하는데,
    // 이전에는 매번 새로 들어온 epoch 1개만 담아(listOf(expanded)) classifySleepStage를 호출해서
    // SleepStageClassifier의 require(sensorData.size == CONTEXT_LEN) 체크에 항상 걸려 추론이
    // 조용히 실패(Result.failure)했습니다. 최근 CONTEXT_LEN개의 epoch를 슬라이딩 버퍼로 유지합니다.
    private val epochBuffer = ArrayDeque<List<FloatArray>>()

    // 💡 channels.py의 recent_epoch_means(deque)와 동일한 역할 — 과거 epoch들의
    // 평균 활동량(가속도 벡터 크기)만 누적하는 인과적(미래 데이터 미사용) 버퍼입니다.
    private val recentEpochActivityMeans = ArrayDeque<Float>()

    // raw 와 짝을 이루는 스칼라(18개) 버퍼. 모델 입력이 2개로 나뉘면서 추가됐다.
    private val scalarBuffer = ArrayDeque<FloatArray>()


    /**
     * 이번 세션에서 epoch 마다 나온 클래스 확률 분포를 순서대로 모은다.
     * [hypnogramDecoder]가 이 전체 시퀀스를 보고 전이 제약을 걸어 단계를 확정한다 —
     * epoch 하나만 보고 argmax 하던 예전 방식으로는 걸 수 없던 제약이다.
     */
    private val probabilityHistory = mutableListOf<FloatArray>()

    /**
     * [probabilityHistory] 와 **같은 길이**로 쌓는 밤 경과시간 비율(0~1).
     *
     * 디코더의 시간 prior 가 이 값으로 버킷을 고른다. 예전에는 timeFeature 를 계산해
     * 모델 입력에만 쓰고 버렸는데, 그래서 기기 디코더가 시간 prior 를 못 걸었다 —
     * 실측상 그게 가장 큰 단일 레버였다(REM F1 0.000 → 0.156).
     */
    private val timeFeatureHistory = mutableListOf<Float>()

    /**
     * 에포크별 심박(BPM). 워치(Health Connect)가 없으면 전부 null 이다.
     *
     * **세션 전체**를 들고 있어야 하는 이유: `hr_rel` 의 분모가 "지금까지 본 bpm 의
     * 누적 중앙값" 이라 창 길이가 아니라 세션 시작부터가 필요하다. 밤 전체 중앙값을
     * 쓰면 더 좋겠지만 그건 밤이 끝나야 알 수 있어 실시간 경로에서는 미래 정보 누수다.
     *
     * 10시간 측정이면 1,200개 Float 라 메모리는 무시할 만하다.
     */
    private val bpmHistory = mutableListOf<Float?>()

    private val hypnogramDecoder = SleepHypnogramDecoder()

    /**
     * 이 에포크의 심박. 호출부가 매 에포크 직전에 채워 준다(워치가 없으면 null).
     *
     * 왜 [SleepAnalyzer] 가 [com.soundsleeper.app.platform.HeartRateSource] 를 직접
     * 들고 있지 않은가: 심박 조회는 suspend 이고 이 클래스의 분석 경로는 동기다. 또
     * jvm(데스크톱·테스트)에는 구현이 없다. 그래서 **값만 주입**받아 플랫폼 의존이
     * 이 클래스에 새지 않게 한다 — 테스트가 가짜 심박을 넣기도 쉬워진다.
     */
    var pendingEpochBpm: Float? = null

    /**
     * 한 윈도우(30초)의 원시 7채널 센서 샘플을 받아 수면 단계를 추론한다.
     * 순서: 리샘플링 → g단위 변환 → 활동 추세/변동성 계산 → 모델 입력 조립(raw 4채널 +
     * 스칼라 18개, 심박 6열 포함) →
     * 최근 CONTEXT_LEN개 epoch 버퍼에 추가 → 모델 추론 → 움직임 기반 보정(N3 오탐 방지).
     * 모델이 아직 준비되지 않았으면 즉시 실패를 반환한다.
     *
     * ⚠️ **오디오는 더 이상 이 함수로 들어오지 않는다.** 예전에는 30초 오디오를 받아
     * 멜 스펙트로그램으로 바꿔 함께 버퍼링했는데, 마이크 분기를 **측정하고 기각**했기
     * 때문이다(`ml/TRAINING_GUIDE.md` 5-c 절): 마이크에서 심박은 신호가 없고(심장 대역
     * 봉우리가 배경 대비 12.9배, 호흡 고조파와 구분 불가), 호흡은 신호는 있지만
     * **수면 중** 3분류 AUC 가 Light 0.605 / Deep 0.646 / REM 0.697 로 가속도를 못 넘었다.
     * 저장소 경계(`SleepSessionRepository.analyzeSleepData`)는 아직 오디오 인자를 받지만
     * 분석기로 **전달하지 않는다** — 마이크는 `postprocess.apply_mic_rules` 의 라벨 없는
     * 규칙 엔진 입력으로만 남겨 둔 상태다.
     */
    fun analyzeWindow(
        sensorData: List<FloatArray>,
        environmentFeature: EnvironmentFeature?,
        sessionStartTimeMs: Long,
    ): Result<SleepAnalysis> {
        if (!classifier.isReady()) {
            Napier.d(tag = TAG, message = "모델 미초기화")
            return Result.failure(Exception("모델 미초기화"))
        }

        return try {
            val currentTimeMs = Clock.System.now().toEpochMilliseconds()

            // 💡 Phase 1: 학습 쪽 time_feature도 같은 식(min(경과/8시간, 1.0))으로 바꿨습니다.
            // 이전 학습 정의는 `경과 / 야간_전체_길이`라 밤이 끝나야 알 수 있는 값이었고(추론 시
            // 계산 불가 + 라벨 누수), 앱의 이 정의와 분포 자체가 달랐습니다.
            val timeFeature = SleepFeatureBuilder.timeFeature(currentTimeMs - sessionStartTimeMs)

            val resampled = SleepFeatureBuilder.resampleTo(sensorData)

            // 🐛 단위 불일치 수정: Android 가속도계는 m/s²(정지 시 ≈9.81)인데 학습 데이터인
            // Apple Watch 가속도는 g(정지 시 ≈1.0)입니다. 변환 없이 넣고 있었기 때문에 모델은
            // 학습 때보다 약 9.8배 큰 값을 받았고, 정규화하면 -14 sigma 수준으로 분포를
            // 완전히 벗어났습니다. 모델 입력용으로만 g로 변환합니다 — 아래 움직임 보정
            // 로직(SignalProcessor, 9.81을 빼는 계산)은 계속 m/s² 값을 써야 합니다.
            val modelInput = SleepFeatureBuilder.toGravityUnits(resampled)

            val currentEpochActivityMean = SleepFeatureBuilder.epochActivityMean(modelInput)
            // ⚠️ 현재 에포크를 버퍼에 넣기 **전에** 스냅샷을 뜬다. buildEpochScalars 가
            // 내부에서 현재값을 창에 붙이므로, 먼저 넣으면 같은 값이 두 번 들어간다.
            val pastActivityMeans = recentEpochActivityMeans.toList()
            recentEpochActivityMeans.addLast(currentEpochActivityMean)
            // 5분 창까지 쓰므로 더 긴 쪽(LOOKBACK_5MIN)에 맞춰 버퍼를 유지한다.
            while (recentEpochActivityMeans.size > AccelChannels.LOOKBACK_5MIN) {
                recentEpochActivityMeans.removeFirst()
            }

            // 🐛 버그 수정: 학습 데이터의 tilt 채널은 가속도 x/y/z가 이 epoch 평균에서 얼마나
            // 벗어났는지를 뜻하는데(|x-avgX|+|y-avgY|+|z-avgZ|), 여기서는 자이로스코프
            // 크기(gyroEnergy)를 대신 넣고 있어 학습/추론 채널의 물리적 의미가 완전히 달랐습니다.
            // gyroEnergy는 모델 입력이 아니라 아래 움직임 보정 로직 전용으로 따로 계산합니다.
            val avgGyroEnergy = resampled.map { sample ->
                val gx = sample.getOrElse(RAW_GYRO_X) { 0f }
                val gy = sample.getOrElse(RAW_GYRO_Y) { 0f }
                val gz = sample.getOrElse(RAW_GYRO_Z) { 0f }
                sqrt(gx * gx + gy * gy + gz * gz)
            }.average().toFloat()

            // raw 4채널(파형)과 스칼라 18개를 따로 만든다 — 모델 입력이 둘로 나뉘어 있다.
            //
            // 심박 6열(hr_dbpm / hr_var5 / hr_rel / hr_var15 / hr_rmssd / hr_available)은
            // **워치가 있으면 채워지고 없으면 전부 0** 이다. 둘 다 정상 경로다:
            //
            //   · 워치 있음 — [pendingEpochBpm] 으로 bpm 이 들어와 [bpmHistory] 가 쌓인다.
            //     실측(배포 모델 기준) macro F1 **0.5201**.
            //   · 워치 없음 — 전부 0 + 플래그 0. 실측 macro F1 **0.4184**.
            //     학습에서 `train.py --hr-dropout` 이 창 단위로 심박을 끄며 **정확히 이
            //     상태**를 보여 주므로 train/serve 괴리가 없다(정규화 후 값까지 파이썬
            //     쪽에서 실측 확인했다).
            //
            // ⚠️ 심박을 **개별 값이 아니라 이력으로** 넘기는 이유: 6열 중 4열이 여러 에포크
            // 창을 본다(var5 2.5분 · var15 7.5분 · rmssd 5.5분 · rel 누적 중앙값). 창 정의가
            // 파이썬 `build_hr_scalars` 와 어긋나면 값이 그럴듯해서 조용히 틀린다. 그래서
            // 창 계산을 [SleepFeatureBuilder.computeHrScalars] 한 곳에만 둔다.
            //
            // ⚠️ 심박 모델을 쓰려면 **그 조건으로 학습한 .tflite** 여야 한다. `--hr-dropout`
            // 기본값이 1.0(아예 안 봄)인 체크포인트에 실제 심박을 넣으면 학습 때 본 적 없는
            // 입력이 된다. 워치 지원 모델은 `--hr-dropout 0.5` 로 학습해 두 조건을 다 본다.
            val rawEpoch = SleepFeatureBuilder.buildEpochChannels(modelInput)
            // 이 에포크의 심박을 이력에 넣고 **그 이력 전체**를 넘긴다. 창 계산은
            // SleepFeatureBuilder.computeHrScalars 한 곳에서만 한다(파이썬과 같은 정의).
            bpmHistory.add(pendingEpochBpm)
            pendingEpochBpm = null
            val scalars = SleepFeatureBuilder.buildEpochScalars(
                rawEpoch, pastActivityMeans, currentEpochActivityMean, timeFeature,
                bpmHistory = bpmHistory,
            )

            val contextLen = SleepStageClassifier.CONTEXT_LEN
            epochBuffer.addLast(rawEpoch)
            scalarBuffer.addLast(scalars)
            while (epochBuffer.size > contextLen) {
                epochBuffer.removeFirst()
            }
            while (scalarBuffer.size > contextLen) {
                scalarBuffer.removeFirst()
            }
            // 세션 초반(버퍼가 아직 CONTEXT_LEN=20개 미만)에는 가장 오래된 epoch를 앞쪽에 반복 채워서
            // 컨텍스트 길이를 맞춥니다. 학습/평가 쪽(evaluation.predict_night_probs)도 녹화가
            // 컨텍스트보다 짧을 때 같은 방식으로 앞을 패딩합니다.
            val padCount = (contextLen - epochBuffer.size).coerceAtLeast(0)
            val contextWindows = List(padCount) { epochBuffer.first() } + epochBuffer
            val contextScalars = List(padCount) { scalarBuffer.first() } + scalarBuffer

            // 💡 오디오 멜스펙토그램 경로를 제거했다. 배포 모델은 raw_input + scalar_input
            // **2입력**이고 오디오를 받지 않는다. 매 epoch 멜을 계산해 버퍼에 쌓기만 하던
            // 코드는 기기 CPU 만 쓰는 죽은 코드였다. 마이크는 후처리 규칙에서만 쓴다.


            // 움직임 보정 전용 평균값 (모델 입력과는 별개 — 이쪽은 m/s² 원단위를 그대로 쓴다)
            val avgX = resampled.map { it.getOrElse(AccelChannels.CH_ACCEL_X) { 0f } }.average().toFloat()
            val avgY = resampled.map { it.getOrElse(AccelChannels.CH_ACCEL_Y) { 0f } }.average().toFloat()
            val avgZ = resampled.map { it.getOrElse(AccelChannels.CH_ACCEL_Z) { 1f } }.average().toFloat()

            val avgMotion = SignalProcessor.calculateMovementEnergy(
                floatArrayOf(avgX, avgY, avgZ),
                floatArrayOf(avgGyroEnergy, avgGyroEnergy, avgGyroEnergy)
            )

            // 모델 출력을 argmax 로 바로 납작하게 만들지 않고 확률 분포를 그대로 받는다.
            // 그래야 Viterbi 가 전이확률과 함께 비교할 수 있다.
            val epochProbabilities =
                classifier.classifyProbabilities(contextWindows, contextScalars)

            // 움직임 보정을 **확률 단계에서** 건다. 예전에는 디코딩 결과를 뒤에서 뒤집었는데,
            // 그러면 보정이 다음 epoch 의 전이 계산에 전혀 반영되지 않아 디코딩이 계속
            // "방금 Deep 이었다"고 믿는 모순이 생긴다. 큰 움직임이 있었다면 깊은수면일 수
            // 없으므로 Deep 확률을 눌러 증거 자체를 고친다.
            if (avgMotion > MOTION_AWAKE_THRESHOLD) {
                val deep = epochProbabilities.getOrElse(SleepStageTransitions.DEEP) { 0f }
                if (deep > 0f) {
                    Napier.d(tag = TAG, message = "움직임 감지로 Deep 확률 억제 (motion=$avgMotion)")
                    epochProbabilities[SleepStageTransitions.DEEP] = 0f
                    val sum = epochProbabilities.sum()
                    if (sum > 0f) {
                        for (i in epochProbabilities.indices) epochProbabilities[i] /= sum
                    } else {
                        epochProbabilities[SleepStageTransitions.WAKE] = 1f
                    }
                }
            }

            probabilityHistory.add(epochProbabilities)
            // 확률과 **짝을 맞춰** 쌓는다. 길이가 어긋나면 디코더가 시간 prior 를 통째로
            // 건너뛰므로(조용히 성능만 떨어진다) 항상 같은 자리에서 추가한다.
            timeFeatureHistory.add(timeFeature)

            // 누적된 전체 시퀀스를 매번 다시 디코딩한다(비용: epoch수 × 4 × 4 — 무시할 수준).
            // 과거 구간의 추정이 뒤늦게 개선되는 효과도 같이 얻는다.
            val stageIdx = hypnogramDecoder.decodeLatest(probabilityHistory, timeFeatureHistory)
            val predictionStage = indexToStage(stageIdx)

            val confidence = epochProbabilities.getOrElse(stageIdx) { 1.0f }

            Napier.d(
                tag = TAG,
                message = "추론 성공: $predictionStage (tilt/var3/trend3/time=" +
                    "${scalars[AccelChannels.SC_TILT_MEAN]}/" +
                    "${scalars[AccelChannels.SC_ACT_VAR_3MIN]}/" +
                    "${scalars[AccelChannels.SC_ACT_TREND_3MIN]}/$timeFeature)"
            )

            val calculatedDurationMs = if (sensorData.isNotEmpty()) {
                ((sensorData.size.toDouble() / 50.0) * 1000.0).toLong()
            }
            else 30_000L

            val analysis = SleepAnalysis(
                timestamp = currentTimeMs,
                predictionStageType = predictionStage,
                windowDurationMs = calculatedDurationMs,
                confidence = confidence,
                isSleepOnsetCandidate = false,
                environmentFeature = environmentFeature
            )

            Result.success(analysis)
        } catch (e: Exception) {
            Napier.e(tag = TAG, throwable = e, message = "추론 실패")
            Result.failure(e)
        }
    }

    /** 분류기(TFLite 인터프리터 등 네이티브 리소스)를 해제한다. */
    fun close() {
        classifier.close()
    }

    /**
     * 세션이 끝난 뒤 다음 세션에서 이전 세션의 마지막 epoch들이 새 세션의 컨텍스트에
     * 섞여 들어가지 않도록 버퍼를 비웁니다.
     */
    fun resetContext() {
        epochBuffer.clear()
        recentEpochActivityMeans.clear()
        scalarBuffer.clear()
        probabilityHistory.clear()
        timeFeatureHistory.clear()
        bpmHistory.clear()
        pendingEpochBpm = null
    }

    /**
     * 세션이 끝난 뒤 **전체 확률 시퀀스를 한 번 더 디코딩해** 최종 히프노그램을 확정한다.
     *
     * 측정 중의 [analyzeWindow]는 "지금까지의 정보"만으로 디코딩하므로 마지막 epoch 근처는
     * 뒤따르는 맥락 없이 결정된다. 세션이 끝나면 미래 구간까지 다 보이므로 같은 Viterbi 를
     * 한 번 더 돌리면 그 구간이 교정되고, 최소 지속시간/REM 잠복기 규칙도 전체 기준으로
     * 다시 적용된다. 반환 길이는 지금까지 분석한 epoch 수와 같다.
     *
     * 확률 이력이 비어 있으면(측정 없이 종료) 빈 배열을 돌려준다.
     */
    fun finalizeHypnogram(): List<PredictionStageType> =
        hypnogramDecoder.decode(probabilityHistory, timeFeatureHistory).map { indexToStage(it) }

    /** 모델(분류기)이 추론 가능한 상태인지 반환한다. */
    fun isReady(): Boolean = classifier.isReady()

    // 🐛 버그 수정: 모델은 4클래스(0=Wake, 1=Light[N1+N2 통합], 2=Deep[N3], 3=REM)로 학습되어
    // N1/N2를 구분하지 않습니다. index 1은 편의상 N1으로 매핑하지만, SleepSessionRepositoryImpl에서
    // N1/N2를 모두 SleepStageType.LIGHT로 합산하므로 최종 리포트 결과에는 영향이 없습니다.
    private fun indexToStage(index: Int): PredictionStageType = when (index) {
        0 -> PredictionStageType.AWAKE
        1 -> PredictionStageType.N1
        2 -> PredictionStageType.N3
        3 -> PredictionStageType.REM
        else -> PredictionStageType.AWAKE
    }
}
