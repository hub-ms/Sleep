package com.soundsleeper.app.domain.insight

import com.soundsleeper.app.domain.model.SleepStage
import com.soundsleeper.app.enum_.SleepStageType
import com.soundsleeper.app.ui.report.ReportContract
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

    // ── 음원 효과 ────────────────────────────────────────────

    @Test
    fun `두 밤 이상 들은 음원만 점수 순으로 보여 준다`() {
        val nights = listOf(
            MusicEffectAnalyzer.Night("rain", 80, 10.0, 90.0),
            MusicEffectAnalyzer.Night("rain", 90, 12.0, 100.0),
            MusicEffectAnalyzer.Night("wave", 70, 20.0, 60.0),
            MusicEffectAnalyzer.Night("wave", 72, 25.0, 70.0),
            MusicEffectAnalyzer.Night("piano", 95, 5.0, 120.0), // 한 밤뿐 → 제외
            MusicEffectAnalyzer.Night(null, 60, 30.0, 50.0),
            MusicEffectAnalyzer.Night(null, 64, 30.0, 50.0),
        )
        val result = MusicEffectAnalyzer.analyze(nights)
        assertEquals(listOf("rain", "wave"), result.tracks.map { it.musicName })
        assertEquals(85, result.tracks.first().averageScore)
        assertEquals(62, result.withoutMusic?.averageScore)
        assertEquals(listOf("rain", "wave"), result.helpfulTrackNames())
    }

    @Test
    fun `음악 없는 밤이 부족하면 기준선은 없다`() {
        val result = MusicEffectAnalyzer.analyze(listOf(MusicEffectAnalyzer.Night(null, 60, 30.0, 50.0)))
        assertNull(result.withoutMusic)
        assertTrue(result.tracks.isEmpty())
    }

    // ── 깨운 원인 ────────────────────────────────────────────

    private val tz = TimeZone.currentSystemDefault()

    private fun night(timeline: List<SleepStage>, noise: List<Float>) = ReportContract.ReportData(
        sessionId = "s",
        environmentHistory = noise.map { com.soundsleeper.app.domain.model.EnvironmentFeature.Snapshot(noise = it) },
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

    @Test
    fun `실드가 발동하고 그 뒤 깨지 않았으면 막아 낸 소음으로 센다`() {
        val timeline = listOf(
            stage(SleepStageType.LIGHT, 0, 0, 60),
            stage(SleepStageType.AWAKE, 1, 0, 5),
            stage(SleepStageType.DEEP, 1, 5, 115),
        )
        val shieldOk = LocalDateTime(2026, 11, 24, 2, 0).toInstant(tz).toEpochMilliseconds()
        val shieldFailed = LocalDateTime(2026, 11, 24, 0, 55).toInstant(tz).toEpochMilliseconds()
        val result = WakeCauseAnalyzer.analyze(night(timeline, List(180) { 35f }), listOf(shieldOk, shieldFailed))
        assertEquals(2, result.shieldTotal)
        assertEquals(1, result.shieldedCount)
    }
}
