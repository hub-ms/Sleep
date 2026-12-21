package com.somniwave.app.util

import com.somniwave.app.util.SleepSessionUtil.sleepScore
import com.somniwave.app.domain.model.EnvironmentFeature
import com.somniwave.app.domain.model.SleepSession
import com.somniwave.app.domain.model.SleepStage
import com.somniwave.app.domain.model.Stats
import com.somniwave.app.enum_.SleepStageType
import com.somniwave.app.util.SleepSessionUtil.toReportData
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes

/** [SleepSessionUtil.toReportData]: 저장된 [SleepSession]을 리포트 화면용 [ReportContract.ReportData]로 변환. */
class SleepSessionUtilTest {

    private fun session(
        date: LocalDate = LocalDate(2026, 1, 15),
        stageTimeline: List<SleepStage> = emptyList(),
    ) = SleepSession(
        sessionId = "test-session",
        date = date,
        wakeTime = LocalDateTime(2026, 1, 16, 7, 0),
        environment = SleepSession.Environment(
            history = emptyList(),
            stats = EnvironmentFeature.Statistics(noise = Stats(avg = 30f, stddev = 1f, min = 28f, max = 32f)),
            flags = EnvironmentFeature.Flag(isNoiseDanger = false),
        ),
        duration = SleepSession.Duration(
            awakeMinutes = 20.0,
            lightMinutes = 240.0,
            deepMinutes = 100.0,
            remMinutes = 100.0,
            targetMinutes = 480.0,
            sleepLatencyMinutes = 10.0,
        ),
        stageTimeline = stageTimeline,
        stagesDistribution = emptyMap(),
        sleepEfficiency = 91,
        wakeCount = 2,
        createdAt = 0L,
    )

    @Test
    fun `취침 시각은 타임라인의 첫 구간 시작 시각`() {
        val firstStageStart = LocalDateTime(2026, 1, 15, 23, 0)
        val timeline = listOf(
            SleepStage(sessionId = "test-session", type = SleepStageType.AWAKE, startTime = firstStageStart, duration = 10.minutes),
            SleepStage(sessionId = "test-session", type = SleepStageType.LIGHT, startTime = LocalDateTime(2026, 1, 15, 23, 10), duration = 30.minutes),
        )

        val report = session(stageTimeline = timeline).toReportData()

        assertEquals(firstStageStart, report.bedTime)
    }

    @Test
    fun `타임라인이 비어 있으면 저장된 날짜 22시를 취침 시각으로 쓴다`() {
        val date = LocalDate(2026, 1, 15)
        val report = session(date = date, stageTimeline = emptyList()).toReportData()

        assertEquals(LocalDateTime(2026, 1, 15, 22, 0), report.bedTime)
    }

    @Test
    fun `기상 시각은 취침 시각 + 침대에 있던 총 시간(각성+잠복기+수면)`() {
        // sleepMinutes = 240+100+100 = 440, timeInBed = 20(awake)+10(latency)+440 = 470분
        val firstStageStart = LocalDateTime(2026, 1, 15, 23, 0)
        val timeline = listOf(
            SleepStage(sessionId = "test-session", type = SleepStageType.AWAKE, startTime = firstStageStart, duration = 10.minutes),
        )

        val report = session(stageTimeline = timeline).toReportData()

        assertEquals(440.0, report.sleepMinutes)
        assertEquals(LocalDateTime(2026, 1, 16, 6, 50), report.wakeTime)
    }

    @Test
    fun `일별 맵은 저장된 date(세션 날짜) 기준으로 채워진다`() {
        val sessionDate = LocalDate(2026, 1, 15)
        val firstStageStart = LocalDateTime(2026, 1, 16, 1, 0) // 세션 날짜와 다른 날
        val timeline = listOf(
            SleepStage(sessionId = "test-session", type = SleepStageType.AWAKE, startTime = firstStageStart, duration = 10.minutes),
        )

        val report = session(date = sessionDate, stageTimeline = timeline).toReportData()

        assertEquals(report.bedTime, report.dailyBedTimes[sessionDate])
        assertEquals(report.sleepScore, report.dailyScores[sessionDate])
        // 12-11: 리포트 점수는 저장된 효율이 아니라 종합 점수다.
        assertEquals(session(date = sessionDate, stageTimeline = timeline).sleepScore, report.sleepScore)
    }
}
