package com.soundsleeper.app.ui.report

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PeriodComparisonTest {
    private val d1 = LocalDate(2026, 11, 16)
    private val d2 = LocalDate(2026, 11, 17)
    private val d3 = LocalDate(2026, 11, 18)

    private fun period(
        scores: Map<LocalDate, Int>,
        sleep: Map<LocalDate, Double> = emptyMap(),
        latency: Map<LocalDate, Double> = emptyMap(),
        wakes: Map<LocalDate, Int> = emptyMap(),
    ) = ReportContract.ReportData(
        sessionId = "p",
        environmentHistory = emptyList(),
        bedTime = LocalDateTime(2026, 11, 16, 23, 0),
        wakeTime = LocalDateTime(2026, 11, 17, 7, 0),
        sleepLatencyMinutes = 0.0,
        sleepScore = 0,
        awakeMinutes = 0.0,
        lightMinutes = 0.0,
        deepMinutes = 0.0,
        remMinutes = 0.0,
        sleepMinutes = 0.0,
        targetMinutes = 480.0,
        stageTimeline = emptyList(),
        wakeCount = 0,
        avgNoise = 0f,
        isNoiseDanger = false,
        dailyBedTimes = emptyMap(),
        dailyWakeTimes = emptyMap(),
        dailySleepMinutes = sleep,
        dailyScores = scores,
        dailySleepLatencyMinutes = latency,
        dailyWakeCounts = wakes,
        totalWakeCount = 0,
        dailyAvgNoises = emptyMap(),
    )

    @Test
    fun `기록 없는 날은 평균에서 뺀다`() {
        val rows = PeriodComparison.build(period(scores = mapOf(d1 to 80, d2 to 0, d3 to 60)), null)
        val score = rows.single { it.metric == PeriodComparison.Metric.SCORE }
        assertEquals(70.0, score.current)
        assertNull(score.previous)
        assertNull(score.isImproved)
    }

    @Test
    fun `점수는 오르면 좋아진 것, 잠들기 시간은 늘면 나빠진 것이다`() {
        val current = period(scores = mapOf(d1 to 80), latency = mapOf(d1 to 30.0))
        val previous = period(scores = mapOf(d1 to 70), latency = mapOf(d1 to 20.0))
        val rows = PeriodComparison.build(current, previous)
        assertTrue(rows.single { it.metric == PeriodComparison.Metric.SCORE }.isImproved == true)
        assertFalse(rows.single { it.metric == PeriodComparison.Metric.LATENCY_MINUTES }.isImproved!!)
        assertEquals(10.0, rows.single { it.metric == PeriodComparison.Metric.LATENCY_MINUTES }.delta)
    }

    @Test
    fun `이번 기간에 기록이 없는 지표는 행을 만들지 않는다`() {
        val rows = PeriodComparison.build(period(scores = mapOf(d1 to 80)), null)
        assertTrue(rows.none { it.metric == PeriodComparison.Metric.SLEEP_MINUTES })
    }

    @Test
    fun `깬 횟수는 기록한 날 기준으로 0회도 평균에 넣는다`() {
        val rows = PeriodComparison.build(
            period(scores = mapOf(d1 to 80, d2 to 70), wakes = mapOf(d1 to 2, d2 to 0)), null
        )
        assertEquals(1.0, rows.single { it.metric == PeriodComparison.Metric.WAKE_COUNT }.current)
    }

    @Test
    fun `일별 점수 시리즈는 기록 없는 날을 null로 둔다`() {
        val series = PeriodComparison.dailyScoreSeries(period(scores = mapOf(d1 to 80, d3 to 60)), d1, 3)
        assertEquals(listOf(80, null, 60), series)
    }
}
