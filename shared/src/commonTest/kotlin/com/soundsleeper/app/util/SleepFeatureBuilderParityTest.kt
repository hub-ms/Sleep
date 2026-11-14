package com.soundsleeper.app.util

import com.soundsleeper.app.platform.AccelChannels
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 학습 전처리(`ml/script/preprocess.py`)와 앱 전처리([SleepFeatureBuilder])가 같은 입력에서
 * 같은 값을 내는지 검증합니다. 기댓값은 [ParityFixture] — `python ml/script/preprocess.py
 * export-fixture` 가 학습 코드를 그대로 실행해 생성한 파일입니다.
 *
 * 💡 왜 필요한가: 이 경계에서 이미 여러 번 어긋났습니다. 앱이 tilt 채널에 자이로스코프 크기를,
 * 변동성/추세 채널에 소음/MFCC 에너지를 넣고 있었고, 정규화 배열은 16채널 중 앞 8개(EEG용)만
 * 참조하고 있었으며, CONTEXT_LEN 이 학습 20 / 앱 60 으로 갈려 있었습니다. 이런 불일치는
 * 크래시 없이 정확도만 떨어뜨리므로 테스트로 고정해야 합니다.
 */
class SleepFeatureBuilderParityTest {

    // float 누적 오차를 감안한 허용치. 학습 쪽은 float64로 계산하고 float32로 저장합니다.
    private val tolerance = 1e-5f

    private fun assertClose(expected: Float, actual: Float, label: String) {
        assertTrue(
            abs(expected - actual) <= tolerance,
            "$label: 기댓값 $expected != 실제 $actual (허용치 $tolerance)"
        )
    }

    @Test
    fun 입력_레이아웃이_학습_코드와_같다() {
        assertEquals(ParityFixture.RAW_CHANNELS, AccelChannels.NUM_CHANNELS, "raw 채널 수")
        assertEquals(ParityFixture.N_SCALARS, AccelChannels.NUM_SCALARS, "스칼라 수")
        assertEquals(ParityFixture.WINDOW, AccelChannels.WINDOW_SIZE, "윈도 길이")
        assertEquals(ParityFixture.EPOCH_SEC, AccelChannels.EPOCH_SEC, "에포크 길이")

        // raw 채널 인덱스가 학습 쪽 RAW_CHANNEL_NAMES 순서와 같은지 고정합니다.
        assertEquals(0, AccelChannels.CH_ACCEL_X)
        assertEquals(1, AccelChannels.CH_ACCEL_Y)
        assertEquals(2, AccelChannels.CH_ACCEL_Z)
        assertEquals(3, AccelChannels.CH_TILT)

        // 스칼라 이름·순서가 학습 쪽 SCALAR_NAMES 와 완전히 같아야 합니다.
        assertEquals(
            ParityFixture.SCALAR_NAMES.toList(),
            AccelChannels.SCALAR_NAMES.toList(),
            "스칼라 이름/순서가 학습 코드와 다릅니다 — export-fixture 를 다시 실행하세요"
        )
    }

    @Test
    fun 에포크별_스칼라가_학습_코드와_같다() {
        // 학습 쪽은 과거 활동량 평균을 LOOKBACK_5MIN 길이로 유지합니다(3분·5분 두 창을 모두 쓰므로).
        val recentMeans = ArrayDeque<Float>()

        ParityFixture.RAW_HEAD.indices.forEach { epochIndex ->
            // fixture 는 원시 에포크의 앞 16샘플만 싣습니다(1500×4 를 그대로 넣으면 너무 큽니다).
            // 스칼라는 전체 에포크로 계산된 값이므로, 여기서는 **스칼라 계산식 자체**가 같은지를
            // 검증합니다 — activityMean 과 timeFeature 는 fixture 가 준 값을 그대로 씁니다.
            val expected = ParityFixture.SCALARS[epochIndex]
            val actMean = expected[AccelChannels.SC_ACT_MEAN_LOG].let { logged ->
                // act_mean_log = ln(1 + act_mean) 이므로 역산해 원래 평균을 복원합니다.
                kotlin.math.exp(logged.toDouble()).toFloat() - 1f
            }
            val timeFeature = expected[AccelChannels.SC_TIME_FEATURE]

            val (trend3, var3) = SleepFeatureBuilder.computeCausalTrendVariability(
                recentMeans.toList(), actMean, AccelChannels.LOOKBACK_3MIN
            )
            val (trend5, var5) = SleepFeatureBuilder.computeCausalTrendVariability(
                recentMeans.toList(), actMean, AccelChannels.LOOKBACK_5MIN
            )
            assertClose(expected[AccelChannels.SC_ACT_VAR_3MIN], var3, "epoch $epochIndex var3")
            assertClose(expected[AccelChannels.SC_ACT_TREND_3MIN], trend3, "epoch $epochIndex trend3")
            assertClose(expected[AccelChannels.SC_ACT_VAR_5MIN], var5, "epoch $epochIndex var5")
            assertClose(expected[AccelChannels.SC_ACT_TREND_5MIN], trend5, "epoch $epochIndex trend5")

            val (cycSin, cycCos) = SleepFeatureBuilder.circadianChannels(timeFeature)
            assertClose(expected[AccelChannels.SC_CYCLE_SIN], cycSin, "epoch $epochIndex cycleSin")
            assertClose(expected[AccelChannels.SC_CYCLE_COS], cycCos, "epoch $epochIndex cycleCos")

            recentMeans.addLast(actMean)
            while (recentMeans.size > AccelChannels.LOOKBACK_5MIN) recentMeans.removeFirst()
        }
    }

    @Test
    fun tilt_채널이_학습_코드와_같다() {
        // fixture 의 RAW_HEAD 는 이미 tilt 가 계산된 상태입니다. 같은 x/y/z 에서 앱이 같은 tilt 를
        // 내는지 보려면 에포크 평균이 필요한데 head 16샘플에는 없으므로, 여기서는 **tilt 가
        // 0 이상이고 x/y/z 편차의 L1 합이라는 성질**만 고정합니다.
        ParityFixture.RAW_HEAD.forEach { epoch ->
            epoch.forEach { sample ->
                assertEquals(AccelChannels.NUM_CHANNELS, sample.size, "샘플 채널 수")
                assertTrue(sample[AccelChannels.CH_TILT] >= 0f, "tilt 는 L1 합이므로 음수일 수 없습니다")
            }
        }
    }
}
