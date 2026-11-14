package com.soundsleeper.app.util

import com.soundsleeper.app.platform.AccelChannels
import kotlin.math.abs
import kotlin.math.ln
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * [SleepFeatureBuilderParityTest]가 학습 코드와의 수치 동치성을 고정하므로, 여기서는 그 fixture로는
 * 잘 드러나지 않는 경계/퇴화 케이스(빈 입력, 데이터 부족, 무음)만 따로 고정한다.
 */
class SleepFeatureBuilderTest {

    private fun assertNear(expected: Float, actual: Float, tolerance: Float = 1e-3f) {
        assertTrue(abs(expected - actual) <= tolerance, "expected=$expected actual=$actual")
    }

    private fun assertNear(expected: Double, actual: Double, tolerance: Double = 1e-3) {
        assertTrue(abs(expected - actual) <= tolerance, "expected=$expected actual=$actual")
    }

    @Test
    fun `timeFeatureBucket은 0에서 nBuckets-1 사이로 양자화한다`() {
        assertEquals(0, SleepFeatureBuilder.timeFeatureBucket(0f, nBuckets = 8))
        assertEquals(4, SleepFeatureBuilder.timeFeatureBucket(0.5f, nBuckets = 8))
        // (1.0 * 8).toInt() == 8인데 nBuckets-1(=7)로 묶여야 한다.
        assertEquals(7, SleepFeatureBuilder.timeFeatureBucket(1f, nBuckets = 8))
    }

    @Test
    fun `activityMagnitude는 3차원 벡터 크기`() {
        assertNear(5f, SleepFeatureBuilder.activityMagnitude(3f, 4f, 0f))
    }

    @Test
    fun `computeTilt은 평균에서 벗어난 정도의 L1 합`() {
        assertNear(6f, SleepFeatureBuilder.computeTilt(1f, 2f, 3f, 0f, 0f, 0f))
    }

    @Test
    fun `window가 3보다 작으면 추세와 변동성은 0`() {
        // ACTIVITY_LOOKBACK_EPOCHS 미만으로 데이터가 쌓이기 전(세션 시작 직후)의 동작.
        val (trend, variability) = SleepFeatureBuilder.computeCausalTrendVariability(emptyList(), 1f)
        assertEquals(0f, trend)
        assertEquals(0f, variability)
    }

    @Test
    fun `epochActivityMean은 에포크 내 활동량 평균`() {
        val samples = listOf(
            floatArrayOf(3f, 4f, 0f), // magnitude 5
            floatArrayOf(0f, 0f, 1f), // magnitude 1
        )
        assertNear(3f, SleepFeatureBuilder.epochActivityMean(samples))
        assertEquals(0f, SleepFeatureBuilder.epochActivityMean(emptyList()))
    }

    @Test
    fun `buildEpochChannels는 가속도 3축과 tilt 를 4채널로 조립한다`() {
        val resampled = listOf(
            floatArrayOf(0f, 0f, 1f),
            floatArrayOf(2f, 0f, 1f),
        )
        val result = SleepFeatureBuilder.buildEpochChannels(resampled)

        assertEquals(2, result.size)
        result.forEach { channels ->
            // raw_input 은 파형 4채널만 담는다 — 상수 스칼라는 buildEpochScalars 로 분리됐다.
            assertEquals(AccelChannels.NUM_CHANNELS, channels.size)
            // tilt = |x-avgX| + |y-avgY| + |z-avgZ|. 여기서 avgX=1, avgY=0, avgZ=1 이므로
            // 두 샘플 모두 |0-1| 또는 |2-1| = 1 이 된다.
            assertEquals(1f, channels[AccelChannels.CH_TILT])
        }
        assertEquals(0f, result[0][AccelChannels.CH_ACCEL_X])
        assertEquals(2f, result[1][AccelChannels.CH_ACCEL_X])
    }

    @Test
    fun `buildEpochScalars는 학습 코드와 같은 순서로 15개를 만든다`() {
        val rawEpoch = SleepFeatureBuilder.buildEpochChannels(
            listOf(floatArrayOf(0f, 0f, 1f), floatArrayOf(2f, 0f, 1f))
        )
        val scalars = SleepFeatureBuilder.buildEpochScalars(
            rawEpoch = rawEpoch,
            recentMeans = listOf(1.0f, 1.1f, 1.2f),
            actMean = 1.3f,
            timeFeature = 0.25f,
        )

        assertEquals(AccelChannels.NUM_SCALARS, scalars.size)
        // time_feature 는 그대로 실린다.
        assertEquals(0.25f, scalars[AccelChannels.SC_TIME_FEATURE])
        // gravity_* 는 에포크 평균 가속도 = (1, 0, 1).
        assertEquals(1f, scalars[AccelChannels.SC_GRAVITY_X])
        assertEquals(0f, scalars[AccelChannels.SC_GRAVITY_Y])
        assertEquals(1f, scalars[AccelChannels.SC_GRAVITY_Z])
        // tilt_mean 은 위에서 확인한 tilt(=1) 의 평균.
        assertEquals(1f, scalars[AccelChannels.SC_TILT_MEAN])
    }

    /**
     * 심박 소스가 없을 때(= 지금의 폰) 세 열이 모두 0 이어야 합니다.
     * 학습 쪽 `--hr-dropout` 이 만드는 상태와 **정확히 같아야** train/serve 괴리가 없습니다.
     */
    @Test
    fun `심박 이력을 안 주면 심박 여섯 열이 모두 0 이다`() {
        val rawEpoch = SleepFeatureBuilder.buildEpochChannels(
            listOf(floatArrayOf(0f, 0f, 1f), floatArrayOf(2f, 0f, 1f))
        )
        val scalars = SleepFeatureBuilder.buildEpochScalars(
            rawEpoch = rawEpoch,
            recentMeans = listOf(1.0f, 1.1f, 1.2f),
            actMean = 1.3f,
            timeFeature = 0.25f,
        )

        assertEquals(0f, scalars[AccelChannels.SC_HR_DBPM])
        assertEquals(0f, scalars[AccelChannels.SC_HR_VAR5])
        assertEquals(0f, scalars[AccelChannels.SC_HR_REL])
        assertEquals(0f, scalars[AccelChannels.SC_HR_VAR15])
        assertEquals(0f, scalars[AccelChannels.SC_HR_RMSSD])
        assertEquals(0f, scalars[AccelChannels.SC_HR_AVAILABLE])
    }

    /**
     * 워치가 붙었을 때의 경로. 가용 판정은 **hr_var5 기준**이라 유효 bpm 이 2개 이상이면
     * 플래그가 올라간다 — 파이썬 `build_hr_scalars` 와 같은 규칙이다.
     */
    @Test
    fun `심박 이력을 주면 값과 플래그가 함께 실린다`() {
        val rawEpoch = SleepFeatureBuilder.buildEpochChannels(
            listOf(floatArrayOf(0f, 0f, 1f), floatArrayOf(2f, 0f, 1f))
        )
        val withHr = SleepFeatureBuilder.buildEpochScalars(
            rawEpoch = rawEpoch,
            recentMeans = listOf(1.0f, 1.1f, 1.2f),
            actMean = 1.3f,
            timeFeature = 0.25f,
            bpmHistory = listOf(60f, 62f, 61f, 65f, 64f),
        )
        assertEquals(1f, withHr[AccelChannels.SC_HR_AVAILABLE], "유효 bpm 이 2개 이상이면 가용이다")
        // hr_dbpm = |64 - 65| = 1
        assertEquals(1f, withHr[AccelChannels.SC_HR_DBPM], 1e-5f)
        // hr_rel = 64 / median(60,61,62,64,65) = 64 / 62
        assertEquals(64f / 62f, withHr[AccelChannels.SC_HR_REL], 1e-5f)
        assertTrue(withHr[AccelChannels.SC_HR_VAR5] > 0f, "창이 찼으면 var5 가 0 이 아니다")
        assertTrue(withHr[AccelChannels.SC_HR_RMSSD] > 0f, "차분이 2개 이상이면 rmssd 가 0 이 아니다")
    }

    /** 유효 bpm 이 1개뿐이면 var5 가 정의되지 않아 **전부 0** 이다(파이썬과 같다). */
    @Test
    fun `유효 심박이 하나뿐이면 가용이 아니다`() {
        val rawEpoch = SleepFeatureBuilder.buildEpochChannels(
            listOf(floatArrayOf(0f, 0f, 1f), floatArrayOf(2f, 0f, 1f))
        )
        val scalars = SleepFeatureBuilder.buildEpochScalars(
            rawEpoch = rawEpoch,
            recentMeans = listOf(1.0f),
            actMean = 1.3f,
            timeFeature = 0.25f,
            bpmHistory = listOf(null, null, 62f),
        )
        assertEquals(0f, scalars[AccelChannels.SC_HR_AVAILABLE])
        assertEquals(0f, scalars[AccelChannels.SC_HR_REL], "가용이 아니면 값도 0 이다")
    }

    /**
     * `hr_rel` 은 **개인차에 불변**이어야 한다 — 피험자 평균 심박이 달라도 같은 패턴이면
     * 같은 값이 나와야 한다. 호흡에서 절대 진폭이 피험자 지문이 되어 AUC 0.750 이
     * 피험자 분할에서 0.502 로 무너진 실패를 반복하지 않기 위한 테스트다.
     */
    @Test
    fun `hr_rel 은 개인 평균 심박에 불변이다`() {
        val rawEpoch = SleepFeatureBuilder.buildEpochChannels(
            listOf(floatArrayOf(0f, 0f, 1f), floatArrayOf(2f, 0f, 1f))
        )
        fun relFor(scale: Float): Float = SleepFeatureBuilder.buildEpochScalars(
            rawEpoch = rawEpoch,
            recentMeans = listOf(1.0f),
            actMean = 1.3f,
            timeFeature = 0.25f,
            // 같은 비율 패턴을 서로 다른 기준 심박으로 스케일한다.
            bpmHistory = listOf(1.00f, 1.05f, 0.98f, 1.02f).map { it * scale },
        )[AccelChannels.SC_HR_REL]

        val low = relFor(50f)
        val high = relFor(80f)
        assertEquals(low, high, 1e-4f, "hr_rel 이 개인 평균 심박에 의존한다 — 비율 정의가 깨졌다")
    }

    @Test
    fun `resampleTo는 인덱스 기준으로 선형 보간한다`() {
        val samples = listOf(floatArrayOf(0f), floatArrayOf(10f))
        val result = SleepFeatureBuilder.resampleTo(samples, targetCount = 3)

        assertNear(0f, result[0][0])
        assertNear(5f, result[1][0])
        assertNear(10f, result[2][0])
    }

    @Test
    fun `무음 입력의 멜 스펙트로그램은 모든 빈이 log(eps)로 바닥을 친다`() {
        // SleepFeatureBuilderParityTest의 fixture는 실제 오디오라 이 완전 무음 퇴화 케이스를
        // 거치지 않는다 — log(0 + eps) 바닥 처리가 깨지면 NaN/-Infinity가 모델로 들어간다.
        val silence = FloatArray(SleepFeatureBuilder.AUDIO_N_FFT)
        val melFrames = SleepFeatureBuilder.audioEpochToMelSpectrogram(silence)

        assertEquals(1, melFrames.size)
        val expected = ln(1e-10)
        melFrames[0].forEach { value -> assertNear(expected, value.toDouble()) }
    }
}
