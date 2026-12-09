package com.somniwave.app.util

import com.somniwave.app.domain.alarm.EpochVitals
import com.somniwave.app.platform.AccelChannels
import com.somniwave.app.platform.SleepStageClassifier
import com.somniwave.app.domain.model.EnvironmentFeature
import com.somniwave.app.domain.model.SleepAnalysis
import com.somniwave.app.enum_.PredictionStageType
import io.github.aakira.napier.Napier
import kotlin.time.Clock
import kotlin.math.sqrt

private const val TAG = "SleepAnalyzer"
private const val RAW_GYRO_X = 3
private const val RAW_GYRO_Y = 4
private const val RAW_GYRO_Z = 5

/** 이 이상의 움직임 에너지가 있으면 깊은수면(N3)일 수 없다고 본다. */
private const val MOTION_AWAKE_THRESHOLD = 0.5f

/** 실시간 심박에 쓰는 최근 에포크 수(30초 × 4 = 2분). */
private const val VITALS_HR_EPOCHS = 4

/** 호흡 6열 중 규칙성 열([BreathFeatureExtractor] 열 순서 4). */
private const val BREATH_REGULARITY_IDX = 4

/**
 * 측정 중 30초마다 들어오는 원시 센서 윈도우를 실제 수면 단계로 분류하는 핵심 클래스.
 * [AndroidTrackingManager.handleWindow]가 매 윈도우마다 [analyzeWindow]를 호출하며,
 * 내부적으로 특징 계산([SleepFeatureBuilder])과 모델 추론([SleepStageClassifier])을 연결한다.
 */
class SleepAnalyzer(private val classifier: SleepStageClassifier) {

    // 💡 channels.py의 recent_epoch_means(deque)와 동일한 역할 — 과거 epoch들의
    // 평균 활동량(가속도 벡터 크기)만 누적하는 인과적(미래 데이터 미사용) 버퍼입니다.
    private val recentEpochActivityMeans = ArrayDeque<Float>()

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

    private val hypnogramDecoder = SleepHypnogramDecoder()

    /**
     * 이 에포크의 호흡 피처 6열(초음파). 측정 관리자가 매 에포크 직전에 채운다.
     *
     * ⚠️ 2026-11-25 부터 **모델 입력에 쓰지 않는다.** 모델은 가속도에서 뽑은 호흡 6열로 학습했고
     * (`preprocess.accel_breath_features`) 초음파 호흡은 학습 데이터에 없다. breath_input 은
     * [accelBreath] 가 같은 에포크의 가속도로 채운다. 이 값은 로그·실험용으로만 받는다.
     */
    var pendingEpochBreath: FloatArray? = null

    /** 가속도 → 호흡 6열(학습과 같은 절차). 세션 시작부터 필터 상태를 이어 간다. */
    private val accelBreath = AccelBreathExtractor()

    /**
     * 에포크별 스칼라 원값(19열)·호흡 6열을 **세션 전체** 보관한다 — 모델(밤 단위 피처 GBDT) 입력은
     * 밤 단위 정규화와 앞뒤 창 평균([SleepFeatureModel])이라 이력 전체가 필요하다.
     * 10시간 1,200행 × 25 float 이라 메모리는 무시할 만하다. [probabilityHistory] 와 같은 자리에서 쌓는다.
     */
    private val scalarHistory = mutableListOf<FloatArray>()
    private val breathHistory = mutableListOf<FloatArray>()

    /**
     * 에포크마다 리샘플한 가속도 세 축(g, 1500 샘플)을 세션 전체 보관한다 — 심박(BCG)은 밤 전체 영위상 필터·
     * 힐베르트·밤 중앙값이라 측정이 끝난 뒤 [finalizeHypnogram] 에서 한 번에 계산한다([BcgExtractor]).
     * 10시간 1,200 에포크 × 3 × 1500 float ≈ 22MB.
     */
    private val accelHistory = mutableListOf<Array<FloatArray>>()

    /** 직전 에포크의 초음파 호흡 6열(없으면 null). 스마트 알람 근거로만 쓴다(모델 입력 아님). */
    private var lastUltrasonicBreath: FloatArray? = null

    /**
     * 가장 최근 에포크의 생체 신호(스마트 알람 근거). 측정 중 30초마다 부른다.
     *
     * - 심박: 최근 [VITALS_HR_EPOCHS] 에포크(2분) 가속도만으로 [BcgExtractor] 를 돌려 마지막 에포크 값을 쓴다 —
     *   밤 전체 계산([finalizeHypnogram])과 같은 식을 짧은 창에 적용한 실시간 근사다. 8192점 FFT 한 번이라 가볍다.
     * - 호흡: 초음파와 가속도 호흡 중 품질이 높은 쪽의 규칙성.
     * - 움직임: 에포크 활동량.
     */
    fun latestVitals(): EpochVitals? {
        val n = accelHistory.size
        if (n == 0) return null
        val activity = recentEpochActivityMeans.lastOrNull()
        val (hr, hrQ) = runCatching {
            val k = minOf(VITALS_HR_EPOCHS, n)
            if (k < 2) return@runCatching null to null
            val len = BcgExtractor.EPOCH_SAMPLES
            val axes = Array(3) { FloatArray(k * len) }
            for (e in 0 until k) for (a in 0 until 3) {
                val src = accelHistory[n - k + e][a]
                if (src.size == len) src.copyInto(axes[a], e * len)
            }
            val c = BcgExtractor.bcgNight(axes[0], axes[1], axes[2], k).last()
            c[0].takeIf { it > 0f } to c[1]
        }.getOrDefault(null to null)
        val accelB = breathHistory.lastOrNull()
        val ultraB = lastUltrasonicBreath
        val q = BreathFeatureExtractor.QUALITY_IDX
        val breath = when {
            ultraB != null && (accelB == null || ultraB[q] >= accelB[q]) -> ultraB
            else -> accelB
        }
        return EpochVitals(
            activity = activity,
            heartRate = hr,
            heartQuality = hrQ,
            breathRegularity = breath?.getOrNull(BREATH_REGULARITY_IDX),
            breathQuality = breath?.getOrNull(q),
        )
    }

    /**
     * 한 윈도우(30초)의 원시 7채널 센서 샘플을 받아 수면 단계를 추론한다.
     * 순서: 리샘플링 → g단위 변환 → 에포크 스칼라·가속도 호흡 계산 → 세션 이력에 추가 →
     * 지금까지의 이력으로 피처([SleepFeatureModel]) → 마지막 에포크 추론 → 움직임 기반 보정(N3 오탐 방지).
     * 실시간 값은 미래 문맥이 없는 근사다 — 최종 수면도는 [finalizeHypnogram] 이 밤 전체로 다시 낸다.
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

            // 에포크 스칼라(19열 원값). 심박 6열은 항상 0 이고 모델 피처에서도 빠진다(스칼라 0~11만 쓴다).
            val rawEpoch = SleepFeatureBuilder.buildEpochChannels(modelInput)
            val scalars = SleepFeatureBuilder.buildEpochScalars(
                rawEpoch, pastActivityMeans, currentEpochActivityMean, timeFeature,
            )
            // 호흡 6열은 이 에포크의 가속도(g 단위, 50Hz)에서 만든다 — 학습과 같은 출처다.
            val epochBreath = accelBreath.process(modelInput)
            lastUltrasonicBreath = pendingEpochBreath
            pendingEpochBreath = null
            scalarHistory.add(scalars.copyOf())
            breathHistory.add(epochBreath.copyOf())
            accelHistory.add(Array(3) { axis ->
                val ch = when (axis) {
                    0 -> AccelChannels.CH_ACCEL_X
                    1 -> AccelChannels.CH_ACCEL_Y
                    else -> AccelChannels.CH_ACCEL_Z
                }
                FloatArray(modelInput.size) { modelInput[it].getOrElse(ch) { 0f } }
            })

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
            // 실시간: 지금까지의 이력으로 피처를 만들어 **마지막 에포크만** 추론한다(밤 통계·미래 창이 아직
            // 불완전한 근사). 비용은 이력 길이에 비례하지만 10시간(1,200행)에도 수 ms 수준이다.
            val features = SleepFeatureModel.nightFeatures(scalarHistory, breathHistory)
            val epochProbabilities = classifier.classifyFeatures(listOf(features.last())).first().copyOf()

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
        recentEpochActivityMeans.clear()
        probabilityHistory.clear()
        timeFeatureHistory.clear()
        pendingEpochBreath = null
        accelBreath.reset()
        scalarHistory.clear()
        breathHistory.clear()
        accelHistory.clear()
        lastUltrasonicBreath = null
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
     *
     * 최종 수면도는 **밤 전체 피처로 모든 에포크를 다시 추론**한 확률로 낸다 — 밤 단위 정규화와 미래 창이
     * 이제 완전하고, 심박(BCG) 6열도 이때 밤 전체 가속도로 계산해 넣는다. 이 경로(판별기 포함 모델 · 시간 prior 0.5 ·
     * Viterbi)가 bid 홀드아웃 macro F1 0.696 을 낸 설정이다. 심박 계산이 실패하면 심박 없이(가용 0) 추론한다.
     * 실시간 움직임 보정은 여기서 다시 걸지 않는다(파이썬 평가에도 없다). 재추론이 실패하면 실시간 확률로 디코딩한다.
     */
    fun finalizeHypnogram(): List<PredictionStageType> {
        if (scalarHistory.isNotEmpty() && scalarHistory.size == timeFeatureHistory.size && classifier.isReady()) {
            val hr = nightHeartRate()
            val probs = runCatching {
                classifier.classifyFeatures(SleepFeatureModel.nightFeatures(scalarHistory, breathHistory, hr))
            }.onFailure { Napier.w(tag = TAG, message = "밤 전체 재추론 실패 — 실시간 확률로 디코딩", throwable = it) }
                .getOrNull()
            if (probs != null && probs.size == timeFeatureHistory.size) {
                return hypnogramDecoder.decode(probs, timeFeatureHistory).map { indexToStage(it) }
            }
        }
        return hypnogramDecoder.decode(probabilityHistory, timeFeatureHistory).map { indexToStage(it) }
    }

    /** 세션 가속도 전체 → 에포크별 심박 스칼라 6열. 에포크 수가 어긋나거나 실패하면 null(심박 없음). */
    private fun nightHeartRate(): List<FloatArray>? {
        val n = accelHistory.size
        if (n == 0 || n != scalarHistory.size) return null
        return runCatching {
            val len = BcgExtractor.EPOCH_SAMPLES
            val axes = Array(3) { FloatArray(n * len) }
            for (e in 0 until n) for (a in 0 until 3) {
                val src = accelHistory[e][a]
                if (src.size == len) src.copyInto(axes[a], e * len)
            }
            val c = BcgExtractor.bcgNight(axes[0], axes[1], axes[2], n)
            BcgExtractor.hrScalarsFromC(c).toList().also { ch ->
                Napier.d(tag = TAG, message = "BCG 심박: 가용 ${ch.count { it[BcgExtractor.N_HR - 1] > 0f }}/$n 에포크")
            }
        }.onFailure { Napier.w(tag = TAG, message = "BCG 심박 계산 실패 — 심박 없이 추론", throwable = it) }
            .getOrNull()
    }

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
