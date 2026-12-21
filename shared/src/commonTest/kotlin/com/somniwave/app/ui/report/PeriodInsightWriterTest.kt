package com.somniwave.app.ui.report

import com.somniwave.app.ui.report.PeriodInsightWriter.Line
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

    private fun focusWeek() = week(listOf(70, 72, 71, 73, 74, 75, 76)).copy(
        dailyWakeCounts = (0 until 7).associate { start.plusDays(it) to (if (it == 3) 6 else 2) },
        dailyAvgNoises = (0 until 7).associate { start.plusDays(it) to (if (it < 2) 50f else 40f) },
        dailyBedTimes = (0 until 7).associate { start.plusDays(it) to LocalDateTime(2026, 12, it + 1, 23, 0) },
    )

    @Test
    fun `설문 답이 없으면 예전 순서 그대로다`() {
        val lines = PeriodInsightWriter.write(focusWeek(), null, start, 7, 450)
        assertTrue(lines.none { it is Line.FocusIntro || it is Line.WakeCount || it is Line.Noise })
        assertTrue(lines.first() is Line.SleepVsGoal)
    }

    @Test
    fun `자주 깨는 고민이면 깬 횟수가 맨 앞에 온다`() {
        val lines = PeriodInsightWriter.write(focusWeek(), null, start, 7, 450, concernKeys = listOf("frequent_waking"))
        assertEquals(Line.FocusIntro(PeriodInsightWriter.Topic.WAKE), lines[0])
        val wake = lines[1] as Line.WakeCount
        assertEquals(26, wake.avgTimesTenths) // (2*6+6)/7 = 2.57 → 2.6
        assertEquals(6, wake.worstCount)
    }

    @Test
    fun `바라는 변화가 고민보다 먼저다`() {
        val lines = PeriodInsightWriter.write(
            focusWeek(), null, start, 7, 450,
            concernKeys = listOf("noise_sensitive"), desiredChangeKey = "regular_rhythm",
        )
        assertEquals(Line.FocusIntro(PeriodInsightWriter.Topic.REGULARITY), lines[0])
        assertEquals(Line.Regularity(0), lines[1])
        val noise = lines[2] as Line.Noise
        assertEquals(2, noise.loudNights)
    }

    @Test
    fun `잠들기 고민이면 입면 줄이 앞으로 오고 중복되지 않는다`() {
        val lines = PeriodInsightWriter.write(focusWeek(), null, start, 7, 450, concernKeys = listOf("sleep_latency"))
        assertEquals(Line.FocusIntro(PeriodInsightWriter.Topic.LATENCY), lines[0])
        assertTrue(lines[1] is Line.Latency)
        assertEquals(1, lines.count { it is Line.Latency })
        assertTrue(lines.size <= 6)
    }

    @Test
    fun `자정 넘긴 취침도 같은 밤 축으로 규칙성을 잰다`() {
        val data = focusWeek().copy(
            dailyBedTimes = (0 until 7).associate {
                start.plusDays(it) to if (it % 2 == 0) LocalDateTime(2026, 12, it + 1, 23, 30) else LocalDateTime(2026, 12, it + 1, 0, 30)
            },
        )
        val lines = PeriodInsightWriter.write(data, null, start, 7, 450, desiredChangeKey = "regular_rhythm")
        val reg = lines.filterIsInstance<Line.Regularity>().single()
        assertTrue(reg.spreadMinutes in 25..35, "$reg") // ±30분 근처(하루 차이 24시간으로 튀지 않음)
    }

    @Test
    fun `풀이 마지막 줄은 늘 다음 기간 실천 목표다`() {
        val lines = PeriodInsightWriter.write(week(List(7) { 70 }), null, start, 7, 450)
        assertTrue(lines.last() is Line.NextGoal)
        assertTrue(lines.size <= 6)
    }

    @Test
    fun `목표보다 많이 부족하면 취침을 15분 단위로 앞당기는 목표를 준다`() {
        val lines = PeriodInsightWriter.write(week(List(7) { 70 }, sleep = 400.0), null, start, 7, 450)
        assertEquals(Line.NextGoal(PeriodInsightWriter.Goal.MORE_SLEEP, 60), lines.last())
    }

    @Test
    fun `설문 고민 지표가 약하면 그 지표를 먼저 목표로 삼는다`() {
        val data = week(List(7) { 70 }, sleep = 400.0, latency = List(7) { 40.0 })
        val lines = PeriodInsightWriter.write(data, null, start, 7, 450, concernKeys = listOf("sleep_latency"))
        assertEquals(Line.NextGoal(PeriodInsightWriter.Goal.FASTER_ONSET, 30), lines.last())
    }

    @Test
    fun `모든 지표가 괜찮으면 지금 리듬을 이어 가라고 한다`() {
        val data = week(List(7) { 80 }, sleep = 460.0).copy(
            dailyWakeCounts = emptyMap(),
            dailyAvgNoises = emptyMap(),
            dailyBedTimes = emptyMap(),
        )
        assertEquals(Line.NextGoal(PeriodInsightWriter.Goal.KEEP, 0), PeriodInsightWriter.write(data, null, start, 7, 450).last())
    }
}
