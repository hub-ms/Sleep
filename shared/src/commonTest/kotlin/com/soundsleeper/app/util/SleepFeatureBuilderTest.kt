package com.soundsleeper.app.util

import com.soundsleeper.app.platform.AccelChannels
import kotlin.math.abs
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
    fun `epochActivityMean은 에포크 내 tilt 평균`() {
        // 2026-11-16: 반송파가 |a| 평균에서 **tilt 평균**으로 바뀌었다(중력 제거).
        // 두 샘플의 축 평균은 (1.5, 2, 0.5) 이므로 각 샘플의 tilt 는
        //   |3-1.5| + |4-2| + |0-0.5| = 4
        //   |0-1.5| + |0-2| + |1-0.5| = 4
        // 따라서 평균은 4 다.
        val samples = listOf(
            floatArrayOf(3f, 4f, 0f),
            floatArrayOf(0f, 0f, 1f),
        )
        assertNear(4f, SleepFeatureBuilder.epochActivityMean(samples))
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
    fun `심박 여섯 열은 항상 0 이다`() {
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

    @Test
    fun `resampleTo는 인덱스 기준으로 선형 보간한다`() {
        val samples = listOf(floatArrayOf(0f), floatArrayOf(10f))
        val result = SleepFeatureBuilder.resampleTo(samples, targetCount = 3)

        assertNear(0f, result[0][0])
        assertNear(5f, result[1][0])
        assertNear(10f, result[2][0])
    }
}
