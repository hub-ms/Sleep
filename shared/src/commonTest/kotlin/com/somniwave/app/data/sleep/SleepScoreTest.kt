package com.somniwave.app.data.sleep

import com.somniwave.app.domain.model.SignalSample
import com.somniwave.app.domain.model.SleepSession
import com.somniwave.app.testing.TestModels
import com.somniwave.app.util.SleepSessionUtil.longestPerDay
import com.somniwave.app.util.SleepSessionUtil.medianBreathRate
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SleepScoreTest {
    private fun duration(
        sleepHours: Double,
        deepRatio: Double = 0.18,
        awake: Double = 10.0,
        latency: Double = 8.0,
    ): SleepSession.Duration {
        val asleep = sleepHours * 60
        val deep = asleep * deepRatio
        return SleepSession.Duration(
            awakeMinutes = awake,
            lightMinutes = (asleep - deep) * 0.75,
            deepMinutes = deep,
            remMinutes = (asleep - deep) * 0.25,
            targetMinutes = 480.0,
            sleepLatencyMinutes = latency,
        )
    }

    @Test
    fun `8시간 깊은잠 18퍼센트 안 깸이면 90점 이상`() {
        val score = SleepStatisticsCalculator.sleepScore(duration(8.0), wakeCount = 0)
        assertTrue(score >= 90, "score=$score")
    }

    @Test
    fun `4시간만 자면 효율이 높아도 낮은 점수`() {
        val score = SleepStatisticsCalculator.sleepScore(duration(4.0), wakeCount = 0)
        assertTrue(score < 70, "score=$score")
    }

    @Test
    fun `깬 횟수와 잠들기까지 시간이 늘면 점수가 내려간다`() {
        val good = SleepStatisticsCalculator.sleepScore(duration(7.5), wakeCount = 1)
        val worse = SleepStatisticsCalculator.sleepScore(duration(7.5, latency = 45.0), wakeCount = 5)
        assertTrue(worse < good - 10, "good=$good worse=$worse")
    }

    @Test
    fun `호흡이 정상 범위면 감점 없고 벗어나면 최대 10점 감점`() {
        val d = duration(8.0)
        val base = SleepStatisticsCalculator.sleepScore(d, 0, null)
        assertEquals(base, SleepStatisticsCalculator.sleepScore(d, 0, 15.0))
        assertEquals(base - 4, SleepStatisticsCalculator.sleepScore(d, 0, 22.0))
        assertEquals(base - 10, SleepStatisticsCalculator.sleepScore(d, 0, 30.0))
        // 측정 오류로 보이는 값은 무시한다.
        assertEquals(base, SleepStatisticsCalculator.sleepScore(d, 0, 80.0))
    }

    @Test
    fun `잠든 시간이 없으면 0점`() {
        assertEquals(0, SleepStatisticsCalculator.sleepScore(duration(0.0), 0))
    }

    @Test
    fun `호흡 중앙값은 기록이 없으면 null`() {
        assertNull(TestModels.session().medianBreathRate)
        val s = TestModels.session().copy(
            signalTimeline = listOf(
                SignalSample(t = 1, breathRate = 12f),
                SignalSample(t = 2, breathRate = null),
                SignalSample(t = 3, breathRate = 16f),
                SignalSample(t = 4, breathRate = 30f),
            )
        )
        assertEquals(16.0, s.medianBreathRate)
    }

    @Test
    fun `하루에 세션이 여럿이면 가장 긴 세션만 남는다`() {
        val day1 = LocalDate(2026, 12, 1)
        val day2 = LocalDate(2026, 12, 2)
        val sessions = listOf(
            TestModels.session(sessionId = "nap", date = day1, lightMinutes = 30.0, deepMinutes = 0.0, remMinutes = 0.0),
            TestModels.session(sessionId = "night", date = day1),
            TestModels.session(sessionId = "d2", date = day2),
        )
        assertEquals(listOf("night", "d2"), sessions.longestPerDay().map { it.sessionId })
    }
}
