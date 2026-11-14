package com.soundsleeper.app.util

import com.soundsleeper.app.platform.AccelChannels
import com.soundsleeper.app.platform.HeartRateSamples
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 워치 심박 경로를 **실기기·워치 없이** 끝까지 돌려 보는 시뮬레이션 테스트.
 *
 * 왜 필요한가: 심박 6열 중 4열이 여러 에포크 창을 보고(`hr_var5` 2.5분 ·
 * `hr_var15` 7.5분 · `hr_rmssd` 5.5분 · `hr_rel` 누적 중앙값), 그 정의가 파이썬
 * `preprocess.build_hr_scalars` 와 어긋나면 **값이 그럴듯해서 조용히 틀린다**.
 * 이 저장소는 같은 종류의 실패를 두 번 겪었다 — 심박 착시(보고 0.5201 vs 실제 폰
 * 0.4184)와 호흡 진폭(기록 분리 AUC 0.750 vs 피험자 분리 0.502).
 *
 * 아래 기대값은 **파이썬이 실제 Apple Watch 심박으로 계산한 값**을 그대로 옮긴 것이다.
 * 끝에 결측 에포크가 있고, 중간에 96 → 56 → 50 bpm 짜리 워치 잡음 구간이 들어 있다.
 */
class HeartRateSimulationTest {

    // 출처: SA_1066528 에포크 286~325 — 실제 Apple Watch 심박.
    // 유효 39/40, 가용 플래그 39/40.
    val BPM: List<Float?> = listOf(
        61.000000f, 62.000000f, 59.500000f, 60.000000f, 62.000000f, 62.000000f, 61.000000f, 60.500000f,
        61.000000f, 61.500000f, 62.000000f, 62.000000f, 62.500000f, 61.500000f, 63.000000f, 62.500000f,
        60.000000f, 61.000000f, 61.000000f, 62.000000f, 61.000000f, 60.500000f, 59.000000f, 60.500000f,
        60.000000f, 60.000000f, 60.000000f, 59.000000f, 60.000000f, 60.000000f, 60.000000f, 59.000000f,
        61.000000f, 61.000000f, 96.000000f, 56.000000f, 50.000000f, 58.000000f, 63.000000f, null,
    )

    val EXPECTED_HR: Array<FloatArray> = arrayOf(
        floatArrayOf(0.000000f, 0.000000f, 0.000000f, 0.000000f, 0.000000f, 0.000000f),
        floatArrayOf(1.000000f, 0.500000f, 1.008130f, 0.500000f, 0.000000f, 1.000000f),
        floatArrayOf(2.500000f, 1.027402f, 0.975410f, 1.027402f, 1.903943f, 1.000000f),
        floatArrayOf(0.500000f, 0.960143f, 0.991736f, 0.960143f, 1.581139f, 1.000000f),
        floatArrayOf(2.000000f, 1.019804f, 1.016393f, 1.019804f, 1.695583f, 1.000000f),
        floatArrayOf(0.000000f, 1.113553f, 1.008130f, 1.017213f, 1.516575f, 1.000000f),
        floatArrayOf(1.000000f, 1.019804f, 1.000000f, 0.942208f, 1.443376f, 1.000000f),
        floatArrayOf(0.500000f, 0.800000f, 0.991803f, 0.901388f, 1.349603f, 1.000000f),
        floatArrayOf(0.500000f, 0.600000f, 1.000000f, 0.849837f, 1.274755f, 1.000000f),
        floatArrayOf(0.500000f, 0.509902f, 1.008197f, 0.820061f, 1.213352f, 1.000000f),
        floatArrayOf(0.500000f, 0.509902f, 1.016393f, 0.828221f, 1.161895f, 1.000000f),
        floatArrayOf(0.000000f, 0.583095f, 1.012245f, 0.828109f, 1.107823f, 1.000000f),
        floatArrayOf(0.500000f, 0.509902f, 1.016260f, 0.866879f, 1.076611f, 1.000000f),
        floatArrayOf(1.000000f, 0.374166f, 1.000000f, 0.836812f, 0.825723f, 1.000000f),
        floatArrayOf(1.500000f, 0.509902f, 1.024390f, 0.910433f, 0.929320f, 1.000000f),
        floatArrayOf(0.500000f, 0.509902f, 1.012146f, 0.939267f, 0.722999f, 1.000000f),
        floatArrayOf(2.500000f, 1.067708f, 0.975610f, 1.003328f, 1.044466f, 1.000000f),
        floatArrayOf(1.000000f, 1.067708f, 0.991870f, 0.875595f, 1.044466f, 1.000000f),
        floatArrayOf(0.000000f, 1.095445f, 0.991870f, 0.793025f, 1.033529f, 1.000000f),
        floatArrayOf(1.000000f, 0.871780f, 1.008130f, 0.793025f, 1.066004f, 1.000000f),
        floatArrayOf(1.000000f, 0.632456f, 0.991870f, 0.795822f, 1.097518f, 1.000000f),
        floatArrayOf(0.500000f, 0.489898f, 0.987755f, 0.825967f, 1.097518f, 1.000000f),
        floatArrayOf(1.500000f, 0.979796f, 0.967213f, 1.007748f, 1.187051f, 1.000000f),
        floatArrayOf(1.500000f, 0.969536f, 0.991803f, 1.027402f, 1.261312f, 1.000000f),
        floatArrayOf(0.500000f, 0.678233f, 0.983607f, 1.078064f, 1.233988f, 1.000000f),
        floatArrayOf(0.000000f, 0.547723f, 0.983607f, 1.098484f, 1.148121f, 1.000000f),
        floatArrayOf(0.000000f, 0.489898f, 0.983607f, 1.102522f, 1.138180f, 1.000000f),
        floatArrayOf(1.000000f, 0.489898f, 0.967213f, 1.123487f, 0.904534f, 1.000000f),
        floatArrayOf(1.000000f, 0.400000f, 0.983607f, 1.117537f, 0.904534f, 1.000000f),
        floatArrayOf(0.000000f, 0.400000f, 0.983607f, 0.928559f, 0.904534f, 1.000000f),
        floatArrayOf(0.000000f, 0.400000f, 0.983607f, 0.749815f, 0.852803f, 1.000000f),
        floatArrayOf(1.000000f, 0.489898f, 0.967213f, 0.812404f, 0.852803f, 1.000000f),
        floatArrayOf(2.000000f, 0.632456f, 1.000000f, 0.812404f, 1.033529f, 1.000000f),
        floatArrayOf(0.000000f, 0.748331f, 1.000000f, 0.812404f, 0.929320f, 1.000000f),
        floatArrayOf(35.000000f, 14.319218f, 1.573771f, 8.986038f, 10.584079f, 1.000000f),
        floatArrayOf(40.000000f, 14.813507f, 0.918033f, 9.125910f, 16.045391f, 1.000000f),
        floatArrayOf(6.000000f, 16.117071f, 0.819672f, 9.613995f, 16.147051f, 1.000000f),
        floatArrayOf(8.000000f, 16.302147f, 0.950820f, 9.634083f, 16.326220f, 1.000000f),
        floatArrayOf(5.000000f, 16.243153f, 1.032787f, 9.639272f, 16.392902f, 1.000000f),
        floatArrayOf(0.000000f, 4.656984f, 0.000000f, 9.968573f, 17.190113f, 1.000000f),
    )

    /** Health Connect 를 흉내 내는 가짜 공급원 — 에포크마다 표본 여러 개를 돌려준다. */
    private class FakeHeartRateSource(
        private val perEpochSamples: List<FloatArray>,
        private val epochMillis: Long = AccelChannels.EPOCH_SEC * 1000L,
    ) {
        /** 구간 시작 시각으로 에포크를 찾아 그 표본을 돌려준다(없으면 null). */
        fun read(startEpochMillis: Long): HeartRateSamples? {
            val idx = (startEpochMillis / epochMillis).toInt()
            val samples = perEpochSamples.getOrNull(idx) ?: return null
            if (samples.isEmpty()) return null
            return HeartRateSamples(bpm = samples, rmssdMs = null)
        }
    }

    /**
     * bpm 하나를 여러 표본으로 흩뿌려 Health Connect 의 응답 모양을 만든다.
     * 중앙값이 원래 bpm 과 같도록 **대칭으로** 흩뿌린다 — 그래야 median 집계가
     * 학습 데이타와 같은 값을 복원하는지 검증할 수 있다.
     */
    private fun scatter(bpm: Float?): FloatArray =
        if (bpm == null) FloatArray(0)
        else floatArrayOf(bpm - 2f, bpm - 1f, bpm, bpm + 1f, bpm + 2f)

    @Test
    fun `표본 여러 개를 중앙값으로 줄이면 학습 데이타의 에포크 bpm 과 같다`() {
        for (bpm in BPM) {
            val got = SleepFeatureBuilder.epochBpmFromSamples(scatter(bpm))
            if (bpm == null) {
                assertNull(got, "표본이 없으면 null 이어야 한다")
            } else {
                // bpm 이 있으면 집계도 반드시 값을 돌려준다 — null 이면 그 자체가 버그다.
                assertEquals(bpm, got!!, 1e-4f, "중앙값 집계가 원래 bpm 을 복원하지 못했다")
            }
        }
    }

    @Test
    fun `짝수 개 표본도 중앙값 두 개의 평균으로 처리한다`() {
        // 60, 62 -> 61. 파이썬 numpy median 과 같은 규약이다.
        assertEquals(61f, SleepFeatureBuilder.epochBpmFromSamples(floatArrayOf(62f, 60f))!!, 1e-6f)
        assertNull(SleepFeatureBuilder.epochBpmFromSamples(FloatArray(0)))
    }

    /**
     * 가짜 Health Connect 로 40 에포크를 순서대로 돌려 **매 에포크의 심박 6열**이
     * 파이썬 기대값과 같은지 본다. 이게 train/serve 일치의 핵심 검증이다.
     */
    @Test
    fun `시뮬레이션한 워치 심박이 파이썬 build_hr_scalars 와 일치한다`() {
        val source = FakeHeartRateSource(BPM.map { scatter(it) })
        val history = mutableListOf<Float?>()
        var available = 0

        for (i in BPM.indices) {
            // 저장소(SleepSessionRepositoryImpl)가 하는 일과 같은 순서로 집계한다.
            val samples = source.read(i * AccelChannels.EPOCH_SEC * 1000L)
            history.add(samples?.bpm?.let { SleepFeatureBuilder.epochBpmFromSamples(it) })

            val hr = SleepFeatureBuilder.computeHrScalars(history)
            val want = EXPECTED_HR[i]
            assertEquals(want.size, hr.size, "에포크 " + i + " 열 수")
            for (c in want.indices) {
                assertEquals(
                    want[c], hr[c], 1e-3f,
                    "에포크 " + i + " / 심박 " + c + "번째 열이 파이썬과 다르다",
                )
            }
            if (hr[AccelChannels.NUM_HR_COLUMNS - 1] > 0.5f) available++
        }
        assertEquals(39, available, "가용 플래그가 켜진 에포크 수가 파이썬과 다르다")
    }

    /** 워치가 아무것도 주지 않으면 전 구간이 '심박 없음' 이어야 한다(= 폰 단독 경로). */
    @Test
    fun `워치가 없으면 전 에포크가 심박 없음이다`() {
        val source = FakeHeartRateSource(List(BPM.size) { FloatArray(0) })
        val history = mutableListOf<Float?>()
        for (i in BPM.indices) {
            history.add(source.read(i * AccelChannels.EPOCH_SEC * 1000L)
                ?.bpm?.let { SleepFeatureBuilder.epochBpmFromSamples(it) })
            val hr = SleepFeatureBuilder.computeHrScalars(history)
            assertTrue(hr.all { it == 0f }, "에포크 " + i + ": 심박이 없는데 0 이 아닌 값이 있다")
        }
    }
}
