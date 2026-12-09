package com.somniwave.app.domain.insight

import com.somniwave.app.domain.model.SignalSample
import com.somniwave.app.domain.model.SleepStage
import com.somniwave.app.enum_.SleepStageType
import com.somniwave.app.ui.report.ReportContract
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime

@OptIn(ExperimentalTime::class)
class InsightAnalyzersTest {

    // ── 수면 빚 ─────────────────────────────────────────────

    @Test
    fun `덜 잔 밤만큼 빚이 쌓이고 더 잔 밤은 갚은 것으로 친다`() {
        val debt = SleepDebtCalculator.calculate(
            listOf(
                SleepDebtCalculator.Night(390.0, 20.0), // -60
                SleepDebtCalculator.Night(420.0, 10.0), // -30
                SleepDebtCalculator.Night(480.0, 15.0), // +30
            ),
            targetMinutes = 450,
        )
        assertEquals(60, debt.debtMinutes)
        assertEquals(3, debt.trackedNights)
        assertEquals(15, debt.averageLatencyMinutes)
    }

    @Test
    fun `충분히 잤으면 빚은 0이다`() {
        val debt = SleepDebtCalculator.calculate(listOf(SleepDebtCalculator.Night(500.0, 10.0)), 450)
        assertEquals(0, debt.debtMinutes)
    }

    @Test
    fun `권장 취침 시각은 기상에서 목표·입면·오늘 갚을 빚을 뺀다`() {
        val debt = SleepDebtCalculator.Debt(debtMinutes = 120, trackedNights = 5, targetMinutes = 450, averageSleepMinutes = 420, averageLatencyMinutes = 15)
        // 07:00 - (450 + 15 + 30) = 22:45
        assertEquals(LocalTime(22, 45), SleepDebtCalculator.recommendedBedtime(LocalTime(7, 0), debt))
    }

    @Test
    fun `하룻밤에 갚는 빚은 30분까지다`() {
        val debt = SleepDebtCalculator.Debt(600, 7, 450, 360, 10)
        assertEquals(30, SleepDebtCalculator.tonightPayback(debt))
    }

    // ── 깨운 원인 ────────────────────────────────────────────

    private val tz = TimeZone.currentSystemDefault()

    private fun night(timeline: List<SleepStage>, noise: List<Float>) = ReportContract.ReportData(
        sessionId = "s",
        environmentHistory = noise.map { com.somniwave.app.domain.model.EnvironmentFeature.Snapshot(noise = it) },
        bedTime = timeline.first().startTime,
        wakeTime = LocalDateTime(2026, 11, 24, 7, 0),
        sleepLatencyMinutes = 10.0,
        sleepScore = 80,
        awakeMinutes = 20.0,
        lightMinutes = 200.0,
        deepMinutes = 90.0,
        remMinutes = 90.0,
        sleepMinutes = 380.0,
        targetMinutes = 480.0,
        stageTimeline = timeline,
        wakeCount = 1,
        avgNoise = 35f,
        isNoiseDanger = false,
        dailyBedTimes = emptyMap(),
        dailyWakeTimes = emptyMap(),
        dailySleepMinutes = emptyMap(),
        dailyScores = emptyMap(),
        dailySleepLatencyMinutes = emptyMap(),
        dailyWakeCounts = emptyMap(),
        totalWakeCount = 1,
        dailyAvgNoises = emptyMap(),
    )

    private fun stage(type: SleepStageType, h: Int, m: Int, minutes: Int) =
        SleepStage(sessionId = "s", type = type, startTime = LocalDateTime(2026, 11, 24, h, m), duration = minutes.minutes)

    @Test
    fun `입면 전 깨어 있음은 각성으로 세지 않는다`() {
        val timeline = listOf(
            stage(SleepStageType.AWAKE, 0, 0, 10),
            stage(SleepStageType.LIGHT, 0, 10, 50),
            stage(SleepStageType.AWAKE, 1, 0, 5),
            stage(SleepStageType.DEEP, 1, 5, 55),
        )
        val result = WakeCauseAnalyzer.analyze(night(timeline, List(120) { 35f }))
        assertEquals(1, result.events.size)
        assertEquals(WakeCauseAnalyzer.Cause.UNKNOWN, result.events.single().cause)
    }

    // ── 깬 원인: 움직임·밝기·REM (12-08) ─────────────────────────

    /** 00:00 입면 전 10분, 얕은 잠 50분, 01:00 에 5분 깸, 깊은 잠. */
    private fun oneWakeTimeline(before: SleepStageType = SleepStageType.LIGHT) = listOf(
        stage(SleepStageType.AWAKE, 0, 0, 10),
        stage(before, 0, 10, 50),
        stage(SleepStageType.AWAKE, 1, 0, 5),
        stage(SleepStageType.DEEP, 1, 5, 55),
    )

    private fun ms(h: Int, m: Int) = LocalDateTime(2026, 11, 24, h, m).toInstant(tz).toEpochMilliseconds()

    /** 00:01~02:00 1분 샘플. [at] 분(01:00 기준 오프셋)에만 [activity]/[lux] 를 바꾼다. */
    private fun signals(spikeAt: Set<Int> = emptySet(), activity: Float? = null, lux: Float? = null): List<SignalSample> =
        (1..120).map { minute ->
            val t = ms(0, 0) + minute * 60_000L
            val spike = (minute - 60) in spikeAt
            SignalSample(
                t = t,
                activity = if (spike && activity != null) activity else 0.01f,
                lux = if (spike && lux != null) lux else 0.5f,
            )
        }

    @Test
    fun `깨기 직전 밝아지면 빛이 원인이다`() {
        val data = night(oneWakeTimeline(), List(120) { 35f }).copy(signalTimeline = signals(setOf(-1), lux = 120f))
        assertEquals(WakeCauseAnalyzer.Cause.LIGHT, WakeCauseAnalyzer.analyze(data, tz).events.single().cause)
    }

    @Test
    fun `깨기 직전 뒤척이면 뒤척임이 원인이다`() {
        val data = night(oneWakeTimeline(), List(120) { 35f }).copy(signalTimeline = signals(setOf(-2), activity = 0.05f))
        assertEquals(WakeCauseAnalyzer.Cause.MOVEMENT, WakeCauseAnalyzer.analyze(data, tz).events.single().cause)
    }

    @Test
    fun `깨기 한참 전의 뒤척임은 원인으로 보지 않는다`() {
        val data = night(oneWakeTimeline(), List(120) { 35f }).copy(signalTimeline = signals(setOf(-10), activity = 0.05f))
        assertEquals(WakeCauseAnalyzer.Cause.UNKNOWN, WakeCauseAnalyzer.analyze(data, tz).events.single().cause)
    }

    @Test
    fun `REM 바로 뒤의 깸은 자연 각성이다`() {
        val data = night(oneWakeTimeline(before = SleepStageType.REM), List(120) { 35f }).copy(signalTimeline = signals())
        assertEquals(WakeCauseAnalyzer.Cause.NATURAL, WakeCauseAnalyzer.analyze(data, tz).events.single().cause)
    }

    @Test
    fun `빛과 뒤척임이 함께 있으면 빛이 먼저다`() {
        val data = night(oneWakeTimeline(before = SleepStageType.REM), List(120) { 35f })
            .copy(signalTimeline = signals(setOf(-1), activity = 0.05f, lux = 120f))
        val result = WakeCauseAnalyzer.analyze(data, tz)
        assertEquals(WakeCauseAnalyzer.Cause.LIGHT, result.events.single().cause)
        assertEquals(1, result.explainedCount)
    }

    @Test
    fun `신호가 없는 세션은 REM 뒤 깸만 자연 각성으로 나눈다`() {
        val result = WakeCauseAnalyzer.analyze(night(oneWakeTimeline(), List(120) { 35f }), tz)
        assertEquals(WakeCauseAnalyzer.Cause.UNKNOWN, result.events.single().cause)
        assertEquals(0, result.explainedCount)
    }
}
