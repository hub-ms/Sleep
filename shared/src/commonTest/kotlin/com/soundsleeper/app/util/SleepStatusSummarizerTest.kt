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
    fun `건강한 밤에는 잘된 점 태그만 붙는다`() {
        val points = SleepStatusSummarizer.summarize(night()).points
        assertTrue(points.isNotEmpty())
        assertTrue(points.all { it.isPositive })
    }

    @Test
    fun `문제가 여러 개여도 최대 두 개까지만 보여 준다`() {
        val summary = SleepStatusSummarizer.summarize(
            night(score = 30, sleepLatencyMinutes = 60.0, wakeCount = 8, deepMinutes = 20.0, avgNoise = 70f)
        )
        assertTrue(summary.points.size <= SleepStatusSummarizer.MAX_POINTS)
        assertTrue(summary.points.isNotEmpty())
        assertTrue(summary.points.none { it.isPositive })
    }

    @Test
    fun `점수가 좋은 밤에도 문제가 있으면 잘된 점 하나와 아쉬운 점 하나를 보여 준다`() {
        val summary = SleepStatusSummarizer.summarize(night(score = 75, sleepLatencyMinutes = 60.0))
        assertEquals(2, summary.points.size)
        assertTrue(summary.points.first().isPositive)
        assertEquals(Point.LONG_LATENCY, summary.points.last())
    }

    @Test
    fun `점수가 낮은 밤에는 아쉬운 점을 먼저 보여 준다`() {
        val summary = SleepStatusSummarizer.summarize(night(score = 40, sleepLatencyMinutes = 60.0))
        assertEquals(Point.LONG_LATENCY, summary.points.first())
    }

    @Test
    fun `게이지 점수를 넘기면 그 점수 구간으로 총평을 고른다`() {
        assertEquals(Headline.GOOD, SleepStatusSummarizer.summarize(night(score = 30), score = 70).headline)
    }
}
