package com.soundsleeper.app.util

import com.soundsleeper.app.platform.AccelChannels
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 원시 센서 샘플을 모델 입력 채널로 바꾸는 **순수 계산** 부분입니다.
 *
 * 💡 SleepAnalyzer에서 떼어낸 이유는 테스트 가능성입니다. 이 계산은 학습 쪽
 * `ml/script/channels.py`와 식이 완전히 같아야 하는데, SleepAnalyzer.analyzeWindow는
 * TFLite 모델(SleepStageClassifier)과 시계(Clock)에 의존해서 단위 테스트로 검증할 수
 * 없었습니다. 과거에 바로 이 지점에서 두 번(자이로 -> tilt, 소음 -> 변동성/추세) 채널이
 * 어긋났으므로, 회귀 테스트가 붙을 수 있는 형태로 분리합니다.
 *
 * 대응 관계:
 *   resampleTo                  ↔ channels.py resample_to_grid (단, 아래 주석의 한계 참고)
 *   computeCausalTrendVariability ↔ channels.py compute_causal_trend_variability
 *   computeTilt                 ↔ channels.py compute_tilt
 *   activityMagnitude           ↔ channels.py activity_magnitude
 *   timeFeature                 ↔ channels.py causal_time_feature
 *   buildEpochChannels          ↔ channels.py build_epoch_channels
 */
object SleepFeatureBuilder {

    /**
     * 가속도 축(0,1,2)만 m/s² → g로 변환한 사본을 돌려줍니다. 나머지 채널(자이로, 소음)은
     * 그대로 둡니다 — 움직임 보정 로직은 계속 m/s² 기준으로 동작해야 합니다.
     *
     * 🐛 학습 데이터(Apple Watch)는 g 단위인데 Android 가속도계는 m/s²를 주고, 앱은 변환 없이
     * 그대로 모델에 넣고 있었습니다. 자세한 설명은 [AccelChannels.MS2_TO_G] 참고.
     * **모델 입력을 만들기 직전에 반드시 한 번만** 적용해야 합니다(두 번 적용하면 1/96배가 됩니다).
     */
    fun toGravityUnits(samples: List<FloatArray>): List<FloatArray> = samples.map { sample ->
        sample.copyOf().also {
            if (it.size > AccelChannels.CH_ACCEL_X) it[AccelChannels.CH_ACCEL_X] *= AccelChannels.MS2_TO_G
            if (it.size > AccelChannels.CH_ACCEL_Y) it[AccelChannels.CH_ACCEL_Y] *= AccelChannels.MS2_TO_G
            if (it.size > AccelChannels.CH_ACCEL_Z) it[AccelChannels.CH_ACCEL_Z] *= AccelChannels.MS2_TO_G
        }
    }

    /**
     * 세션 시작 이후 경과 시간을 8시간 기준으로 정규화합니다(상한 1.0).
     * 학습 쪽 `causal_time_feature(elapsed_sec)`와 같은 값입니다.
     */
    fun timeFeature(elapsedMs: Long): Float {
        val clamped = if (elapsedMs < 0L) 0L else elapsedMs
        return (clamped.toDouble() / AccelChannels.TIME_FEATURE_SPAN_MS.toDouble())
            .coerceAtMost(1.0)
            .toFloat()
    }

    /** 에포크 평균에서 각 축이 얼마나 벗어났는지의 L1 합. */
    fun computeTilt(x: Float, y: Float, z: Float, avgX: Float, avgY: Float, avgZ: Float): Float =
        abs(x - avgX) + abs(y - avgY) + abs(z - avgZ)

    /**
     * recentMeans(과거 에포크들의 활동량 평균, 시간순)에 현재 에포크까지 포함해 선형 추세(기울기)와
     * 변동성(표준편차)을 계산합니다. 미래 데이터를 쓰지 않습니다.
     *
     * @return (trend, variability)
     */
    fun computeCausalTrendVariability(
        recentMeans: List<Float>,
        currentMean: Float,
        lookback: Int = AccelChannels.LOOKBACK_3MIN,
    ): Pair<Float, Float> {
        // preprocess.py 의 causal_trend_variability 와 같은 창: 과거 (lookback-1) 개 + 현재 1개.
        val window = if (lookback > 1) recentMeans.takeLast(lookback - 1) + currentMean
        else listOf(currentMean)
        if (window.size < 3) return 0f to 0f

        val n = window.size
        val tMean = (n - 1) / 2.0
        // 💡 평균/분산은 Double로 누적합니다. Float로 누적하면 1500 샘플 × 7 채널 규모에서
        // 학습 쪽(numpy float64)과 눈에 보이는 차이가 생겨 parity 테스트가 깨집니다.
        val vMean = window.fold(0.0) { acc, v -> acc + v } / n

        var num = 0.0
        var denom = 0.0
        var sqSum = 0.0
        window.forEachIndexed { i, v ->
            val tCentered = i - tMean
            num += tCentered * (v - vMean)
            denom += tCentered * tCentered
            sqSum += (v - vMean) * (v - vMean)
        }
        val trend = if (denom > 0.0) num / denom else 0.0
        val variability = sqrt(sqSum / n)
        return trend.toFloat() to variability.toFloat()
    }

    /**
     * 한 에포크의 raw_input (WINDOW_SIZE × NUM_CHANNELS=4) 을 조립합니다.
     * 채널 순서는 [AccelChannels] 의 CH_* 정의이고 `preprocess.py` 의 build_epoch_raw 와 같습니다.
     *
     * 💡 예전에는 여기서 7채널을 만들면서 activity_variability / activity_trend / time_feature 를
     * 1500 번 복제해 넣었습니다. 그 셋은 에포크 안에서 상수라 입력의 43% 가 같은 값의 반복이었습니다.
     * 지금은 파형 4채널만 만들고 상수는 [buildEpochScalars] 로 보냅니다.
     */
    fun buildEpochChannels(resampled: List<FloatArray>): List<FloatArray> {
        val (avgX, avgY, avgZ) = epochMeanAccel(resampled)
        return resampled.map { sample ->
            val x = sample.getOrElse(AccelChannels.CH_ACCEL_X) { 0f }
            val y = sample.getOrElse(AccelChannels.CH_ACCEL_Y) { 0f }
            val z = sample.getOrElse(AccelChannels.CH_ACCEL_Z) { 1f }
            FloatArray(AccelChannels.NUM_CHANNELS).also {
                it[AccelChannels.CH_ACCEL_X] = x
                it[AccelChannels.CH_ACCEL_Y] = y
                it[AccelChannels.CH_ACCEL_Z] = z
                it[AccelChannels.CH_TILT] = computeTilt(x, y, z, avgX, avgY, avgZ)
            }
        }
    }

    /** 에포크 평균 가속도 (gravity_x/y/z). Double 로 누적해 학습 쪽 float64 와 맞춥니다. */
    fun epochMeanAccel(resampled: List<FloatArray>): Triple<Float, Float, Float> {
        if (resampled.isEmpty()) return Triple(0f, 0f, 1f)
        var sx = 0.0
        var sy = 0.0
        var sz = 0.0
        for (sample in resampled) {
            sx += sample.getOrElse(AccelChannels.CH_ACCEL_X) { 0f }
            sy += sample.getOrElse(AccelChannels.CH_ACCEL_Y) { 0f }
            sz += sample.getOrElse(AccelChannels.CH_ACCEL_Z) { 1f }
        }
        val n = resampled.size
        return Triple((sx / n).toFloat(), (sy / n).toFloat(), (sz / n).toFloat())
    }

    /**
     * 한 에포크의 scalar_input (NUM_SCALARS=19) 를 조립합니다.
     * 순서·정의는 `preprocess.py` 의 build_epoch_scalars 와
     * **완전히 같아야** 합니다 — 어긋나면 모델이 조용히 엉뚱한 특징을 받습니다
     * (SleepFeatureBuilderParityTest 가 검사합니다).
     *
     * 심박 6열(hr_*)은 모델 입력 계약상 자리만 있고 **항상 0** 입니다(심박 수집 경로 없음).
     * 학습의 `train.py --hr-dropout 1.0` 이 정확히 이 상태를 보여 주므로 안전합니다.
     *
     * 호흡 주기성(breath_regularity)은 초음파 호흡 측정에서 추출한 값입니다.
     * 앱에서 초음파 호흡 측정이 활성화되면 [breathRegularity] 에 0~1 값이 채워지고,
     * 없으면 0 입니다. 학습에서도 이 열이 전부 0 이므로 모델은 0 상태에서도
     * 동작하도록 학습됩니다(심박 hr_dropout 과 동일).
     *
     * @param rawEpoch [buildEpochChannels] 가 만든 4채널 에포크(tilt 평균 계산에 쓴다)
     * @param recentMeans 과거 에포크들의 활동량 평균(시간순, 현재 에포크는 포함하지 않음)
     * @param actMean 현재 에포크의 활동량 평균
     * @param timeFeature 세션 경과시간 / 8시간 (0~1)
     * @param breathRegularity 호흡 주기성(0~1). 초음파 호흡 파형의 자기상관 주기성.
     *   깊은수면은 규칙적(0.62), Wake 는 불규칙(0.19). 없으면 0.
     */
    fun buildEpochScalars(
        rawEpoch: List<FloatArray>,
        recentMeans: List<Float>,
        actMean: Float,
        timeFeature: Float,
        breathRegularity: Float = 0f,
    ): FloatArray {
        // 3분·5분 두 창에서 각각 추세와 변동성을 구한다(논문 3의 이중 창 근거).
        val (trend3, var3) =
            computeCausalTrendVariability(recentMeans, actMean, AccelChannels.LOOKBACK_3MIN)
        val (trend5, var5) =
            computeCausalTrendVariability(recentMeans, actMean, AccelChannels.LOOKBACK_5MIN)
        val (cycSin, cycCos) = circadianChannels(timeFeature)
        val (gx, gy, gz) = epochMeanAccel(rawEpoch)
        // tilt 평균 — 자세(gravity)와 무관한 "이 에포크에 얼마나 움직였나".
        var tiltSum = 0.0
        for (sample in rawEpoch) tiltSum += sample.getOrElse(AccelChannels.CH_TILT) { 0f }
        val tiltMean = if (rawEpoch.isEmpty()) 0f else (tiltSum / rawEpoch.size).toFloat()
        // act_mean_log 열은 반송파의 log1p 가 **아니다**. 반송파가 tilt 평균이 되면서
        // SC_TILT_MEAN 과 완전히 중복되기 때문에, 에포크 안의 **p95 tilt** 를 쓴다
        // (평균이 지우는 짧은 체동을 잡고 임계값 파라미터가 없다).
        val tiltP95 = percentileLinear(
            FloatArray(rawEpoch.size) { rawEpoch[it].getOrElse(AccelChannels.CH_TILT) { 0f } },
            95f,
        )

        return FloatArray(AccelChannels.NUM_SCALARS).also {
            it[AccelChannels.SC_ACT_VAR_3MIN] = var3
            it[AccelChannels.SC_ACT_TREND_3MIN] = trend3
            it[AccelChannels.SC_ACT_VAR_5MIN] = var5
            it[AccelChannels.SC_ACT_TREND_5MIN] = trend5
            it[AccelChannels.SC_ACT_MEAN_LOG] =
                ln(1.0 + maxOf(tiltP95.toDouble(), 0.0)).toFloat()
            it[AccelChannels.SC_TIME_FEATURE] = timeFeature
            it[AccelChannels.SC_CYCLE_SIN] = cycSin
            it[AccelChannels.SC_CYCLE_COS] = cycCos
            it[AccelChannels.SC_GRAVITY_X] = gx
            it[AccelChannels.SC_GRAVITY_Y] = gy
            it[AccelChannels.SC_GRAVITY_Z] = gz
            it[AccelChannels.SC_TILT_MEAN] = tiltMean
            // 호흡 주기성 — 초음파 호흡 측정에서 추출한 값. 없으면 0.
            it[AccelChannels.SC_BREATH_REGULARITY] = breathRegularity
        }
    }

    /**
     * 수면주기(90분) 위상의 sin/cos. `preprocess.py` 의 circadian_channels 와 같습니다.
     * time_feature(0~1)를 경과 시간으로 되돌린 뒤 90분 주기의 위상으로 바꿉니다.
     */
    fun circadianChannels(timeFeature: Float): Pair<Float, Float> {
        val elapsedMs = timeFeature.toDouble() * AccelChannels.TIME_FEATURE_SPAN_MS
        val phase = 2.0 * PI * elapsedMs / AccelChannels.SLEEP_CYCLE_MS
        return sin(phase).toFloat() to cos(phase).toFloat()
    }

    /**
     * 에포크의 평균 활동량 = **tilt 평균**. 추세/변동성 버퍼에 쌓는 값입니다.
     *
     * 2026-11-16: `activityMagnitude`(= |a|) 평균에서 바꿨습니다. 그쪽은 중력에 지배돼
     * 사실상 상수였고(배포 상수가 증거: act_mean_log 평균 0.692425 = ln(1+1.0),
     * 표준편차 0.003325), 정규화하면 상수를 0.0033 으로 나눈 증폭 노이즈가 됩니다.
     * tilt 는 에포크 평균을 뺀 L1 편차라 중력 DC 가 정의상 제거됩니다.
     * ml/script/preprocess.py 의 `epoch_activity()` 와 같은 식이어야 합니다.
     */
    fun epochActivityMean(resampled: List<FloatArray>): Float {
        if (resampled.isEmpty()) return 0f
        val (avgX, avgY, avgZ) = epochMeanAccel(resampled)
        var sum = 0.0
        for (sample in resampled) {
            sum += computeTilt(
                sample.getOrElse(AccelChannels.CH_ACCEL_X) { 0f },
                sample.getOrElse(AccelChannels.CH_ACCEL_Y) { 0f },
                sample.getOrElse(AccelChannels.CH_ACCEL_Z) { 1f },
                avgX, avgY, avgZ,
            )
        }
        return (sum / resampled.size).toFloat()
    }

    /**
     * numpy `np.percentile(v, q)` 기본값(선형 보간)과 같은 분위수.
     * act_mean_log 열이 이 식을 쓰므로 파이썬과 비트 단위로 맞아야 합니다.
     */
    fun percentileLinear(values: FloatArray, q: Float): Float {
        if (values.isEmpty()) return 0f
        val sorted = values.sortedArray()
        if (sorted.size == 1) return sorted[0]
        val pos = (q / 100f).toDouble() * (sorted.size - 1)
        val lo = kotlin.math.floor(pos).toInt()
        val hi = kotlin.math.ceil(pos).toInt()
        if (lo == hi) return sorted[lo]
        val frac = (pos - lo).toFloat()
        return sorted[lo] + (sorted[hi] - sorted[lo]) * frac
    }

    /**
     * 샘플 수를 WINDOW_SIZE개로 선형보간합니다.
     *
     * ⚠️ 한계: 타임스탬프가 아니라 **인덱스** 기준 보간입니다. 앱은 가속도계를
     * SENSOR_DELAY_GAME(약 20ms = 50Hz)로 등록하므로 30초 버킷에 평균 ~1500 샘플이 모여
     * 학습 그리드(50Hz × 30초)와 명목상 일치하지만, 샘플이 누락되거나 간격이 흔들리면
     * (doze, 센서 지연) 실제 시각과 어긋납니다. AndroidTrackingManager의 RawAccel은
     * 타임스탬프를 갖고 있는데 SleepAnalyzer에 오기 전에 버려지므로, 시간 기준 보간으로
     * 바꾸려면 타임스탬프를 함께 전달하도록 레이어를 수정해야 합니다(후속 작업).
     */
    fun resampleTo(samples: List<FloatArray>, targetCount: Int = AccelChannels.WINDOW_SIZE): List<FloatArray> {
        if (samples.size == targetCount) return samples
        if (samples.isEmpty()) return List(targetCount) { FloatArray(AccelChannels.NUM_CHANNELS) }
        if (samples.size == 1) return List(targetCount) { samples[0].copyOf() }

        val result = ArrayList<FloatArray>(targetCount)
        val ratio = (samples.size - 1).toFloat() / (targetCount - 1).toFloat()
        val channelCount = samples[0].size

        for (i in 0 until targetCount) {
            val srcIndex = i * ratio
            val lo = srcIndex.toInt().coerceIn(0, samples.size - 1)
            val hi = (lo + 1).coerceAtMost(samples.size - 1)
            val frac = srcIndex - lo

            result.add(FloatArray(channelCount) { ch ->
                val a = samples[lo].getOrElse(ch) { 0f }
                val b = samples[hi].getOrElse(ch) { 0f }
                a + (b - a) * frac
            })
        }
        return result
    }
}
