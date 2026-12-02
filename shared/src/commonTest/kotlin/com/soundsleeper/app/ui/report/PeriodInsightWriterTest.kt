package com.soundsleeper.app.ui.report

import com.soundsleeper.app.ui.report.PeriodInsightWriter.Line
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PeriodInsightWriterTest {

    private val start = LocalDate(2026, 11, 30)

    private fun week(scores: List<Int>, sleep: Double = 420.0, latency: List<Double> = List(7) { 15.0 }) =
        DemoReportFactory.createPreviewData(1L, start).copy(
            dailyScores = scores.mapIndexed { i, s -> LocalDate(2026, 11, 30).plusDays(i) to s }.toMap(),
            dailySleepMinutes = (0 until 7).associate { LocalDate(2026, 11, 30).plusDays(it) to sleep },
            dailySleepLatencyMinutes = latency.mapIndexed { i, l -> LocalDate(2026, 11, 30).plusDays(i) to l }.toMap(),
            bedTime = LocalDateTime(2026, 11, 30, 23, 0),
        )

    private fun LocalDate.plusDays(n: Int): LocalDate = plus(n, DateTimeUnit.DAY)

    @Test
    fun `기록이 없으면 풀이도 없다`() {
        assertTrue(PeriodInsightWriter.write(null, null, start, 7, 450).isEmpty())
    }

    @Test
    fun `후반에 점수가 오르면 오름 추세로 본다`() {
        val lines = PeriodInsightWriter.write(week(listOf(50, 52, 55, 70, 75, 80, 82)), null, start, 7, 450)
        val trend = lines.filterIsInstance<Line.ScoreTrend>().single()
        assertEquals(1, trend.trend)
        assertEquals(82, trend.bestScore)
        assertEquals(50, trend.worstScore)
    }

    @Test
    fun `목표보다 적게 자면 차이가 음수다`() {
        val lines = PeriodInsightWriter.write(week(List(7) { 70 }, sleep = 400.0), null, start, 7, 450)
        val sleep = lines.filterIsInstance<Line.SleepVsGoal>().single()
        assertEquals(-50, sleep.diffMinutes)
    }

    @Test
    fun `가장 오래 걸린 날을 짚는다`() {
        val latency = listOf(10.0, 12.0, 45.0, 11.0, 9.0, 13.0, 10.0)
        val lines = PeriodInsightWriter.write(week(List(7) { 70 }, latency = latency), null, start, 7, 450)
        val l = lines.filterIsInstance<Line.Latency>().single()
        assertEquals(45, l.worstMinutes)
        assertEquals(LocalDate(2026, 12, 2), l.worstDate)
    }

    @Test
    fun `지난 기간이 있으면 점수 변화를 알려 준다`() {
        val prev = week(List(7) { 60 })
        val lines = PeriodInsightWriter.write(week(List(7) { 70 }), prev, start, 7, 450)
        assertEquals(10, lines.filterIsInstance<Line.VsPrevious>().single().deltaPoints)
    }

    @Test
    fun `예시 점수는 100 고정이 아니라 고르게 퍼진다`() {
        val month = DemoReportFactory.createRangePreviewData(7L, (0 until 30).map { start.plusDays(it) })
        val scores = month.dailyScores.values
        assertTrue(scores.distinct().size > 5, "점수가 거의 한 값: $scores")
        assertTrue(scores.all { it in 30..98 })
    }
}
