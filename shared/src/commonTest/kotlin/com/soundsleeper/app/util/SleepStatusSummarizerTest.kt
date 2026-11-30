package com.soundsleeper.app.util

import com.soundsleeper.app.ui.report.ReportContract
import com.soundsleeper.app.util.SleepStatusSummarizer.Headline
import com.soundsleeper.app.util.SleepStatusSummarizer.Point
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SleepStatusSummarizerTest {

    private fun night(
        score: Int = 80,
        sleepLatencyMinutes: Double = 10.0,
        deepMinutes: Double = 110.0,
        sleepMinutes: Double = 460.0,
        wakeCount: Int = 1,
        avgNoise: Float = 32f,
    ) = ReportContract.ReportData(
        sessionId = "test",
        environmentHistory = emptyList(),
        bedTime = LocalDateTime(2026, 9, 30, 23, 0),
        wakeTime = LocalDateTime(2026, 10, 1, 7, 0),
        sleepLatencyMinutes = sleepLatencyMinutes,
        sleepScore = score,
        awakeMinutes = 20.0,
        lightMinutes = 240.0,
        deepMinutes = deepMinutes,
        remMinutes = 110.0,
        sleepMinutes = sleepMinutes,
        targetMinutes = 480.0,
        stageTimeline = emptyList(),
        wakeCount = wakeCount,
        avgNoise = avgNoise,
        isNoiseDanger = false,
        dailyBedTimes = emptyMap(),
        dailyWakeTimes = emptyMap(),
        dailySleepMinutes = emptyMap(),
        dailyScores = emptyMap(),
        dailySleepLatencyMinutes = emptyMap(),
        dailyWakeCounts = emptyMap(),
        totalWakeCount = wakeCount,
        dailyAvgNoises = emptyMap(),
    )

    @Test
    fun `점수 구간으로 총평을 고른다`() {
        assertEquals(Headline.GREAT, SleepStatusSummarizer.summarize(night(score = 90)).headline)
        assertEquals(Headline.GOOD, SleepStatusSummarizer.summarize(night(score = 70)).headline)
        assertEquals(Headline.FAIR, SleepStatusSummarizer.summarize(night(score = 55)).headline)
        assertEquals(Headline.POOR, SleepStatusSummarizer.summarize(night(score = 30)).headline)
    }

    @Test
    fun `건강한 밤에는 상태 태그가 없다`() {
        assertTrue(SleepStatusSummarizer.summarize(night()).points.isEmpty())
    }

    @Test
    fun `문제가 여러 개여도 최대 두 개까지만 보여 준다`() {
        val summary = SleepStatusSummarizer.summarize(
            night(sleepLatencyMinutes = 60.0, wakeCount = 8, deepMinutes = 20.0, avgNoise = 70f)
        )
        assertTrue(summary.points.size <= SleepStatusSummarizer.MAX_POINTS)
        assertTrue(summary.points.isNotEmpty())
    }

    @Test
    fun `잠들기까지 오래 걸리면 해당 태그가 붙는다`() {
        val summary = SleepStatusSummarizer.summarize(night(sleepLatencyMinutes = 60.0))
        assertTrue(Point.LONG_LATENCY in summary.points)
    }
}
