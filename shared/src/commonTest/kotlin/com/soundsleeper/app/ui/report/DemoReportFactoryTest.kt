package com.soundsleeper.app.ui.report

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * [DemoReportFactory]는 private 헬퍼(generateRawSleepMetrics/calculateConstrainedSleepTimes/
 * generateNoiseMetrics/generateTimelineMatchedWithDurations/generateEnvironmentHistory)를
 * 전부 공개 진입점 2개(createPreviewData/createRangePreviewData) 안에서만 호출하므로,
 * 이 두 진입점만 검증하면 private 5개도 같이 검증된다.
 */
class DemoReportFactoryTest {

    private val date = LocalDate(2026, 1, 15)

    @Test
    fun `같은 userId와 날짜면 수면 지표는 항상 같게 나온다`() {
        // sessionId(와 각 SleepStage의 id/sessionId)는 IdGenerator가 실시간 시계+별도 난수를
        // 쓰므로 호출마다 달라진다 — 시드로 고정되는 건 수면 지표 쪽이다.
        val a = DemoReportFactory.createPreviewData(userId = 42L, targetDate = date)
        val b = DemoReportFactory.createPreviewData(userId = 42L, targetDate = date)

        assertEquals(a.bedTime, b.bedTime)
        assertEquals(a.wakeTime, b.wakeTime)
        assertEquals(a.sleepScore, b.sleepScore)
        assertEquals(a.sleepLatencyMinutes, b.sleepLatencyMinutes)
        assertEquals(a.awakeMinutes, b.awakeMinutes)
        assertEquals(a.lightMinutes, b.lightMinutes)
        assertEquals(a.deepMinutes, b.deepMinutes)
        assertEquals(a.remMinutes, b.remMinutes)
        assertEquals(a.sleepMinutes, b.sleepMinutes)
        assertEquals(a.avgNoise, b.avgNoise)
        assertEquals(a.isNoiseDanger, b.isNoiseDanger)
        assertEquals(a.wakeCount, b.wakeCount)
        assertEquals(a.environmentHistory, b.environmentHistory)
        // 타임라인은 id/sessionId를 빼고 (단계, 시작시각, 길이)만 비교한다.
        assertEquals(
            a.stageTimeline.map { Triple(it.type, it.startTime, it.duration) },
            b.stageTimeline.map { Triple(it.type, it.startTime, it.duration) },
        )
    }

    @Test
    fun `사용자나 날짜가 다르면 시드가 달라져 결과도 달라진다`() {
        val a = DemoReportFactory.createPreviewData(userId = 1L, targetDate = date)
        val b = DemoReportFactory.createPreviewData(userId = 2L, targetDate = date)
        assertTrue(a != b)
    }

    @Test
    fun `수면 점수는 0~100 사이이고 일별 맵은 당일 값과 일치한다`() {
        val report = DemoReportFactory.createPreviewData(userId = 7L, targetDate = date)

        assertTrue(report.sleepScore in 0..100)
        assertEquals(report.bedTime, report.dailyBedTimes[date])
        assertEquals(report.wakeTime, report.dailyWakeTimes[date])
        assertEquals(report.sleepScore, report.dailyScores[date])
        assertEquals(report.sleepMinutes, report.dailySleepMinutes[date])
        assertTrue(report.stageTimeline.isNotEmpty())
    }

    @Test
    fun `createRangePreviewData는 빈 날짜 목록을 거부한다`() {
        assertFailsWith<IllegalArgumentException> {
            DemoReportFactory.createRangePreviewData(userId = 1L, dates = emptyList())
        }
    }

    @Test
    fun `createRangePreviewData는 모든 날짜의 일별 데이터를 합치고 마지막 날짜를 기준값으로 쓴다`() {
        val dates = listOf(
            LocalDate(2026, 1, 10),
            LocalDate(2026, 1, 11),
            LocalDate(2026, 1, 12),
        )
        val ranged = DemoReportFactory.createRangePreviewData(userId = 3L, dates = dates)
        val lastDay = DemoReportFactory.createPreviewData(userId = 3L, targetDate = dates.last())

        // 날짜별 맵에 세 날짜가 전부 들어있어야 한다.
        assertEquals(dates.toSet(), ranged.dailyScores.keys)
        assertEquals(dates.toSet(), ranged.dailyBedTimes.keys)

        // 기준 필드(bedTime/wakeTime/sleepScore 등)는 마지막 날짜의 단일 데이터와 같아야 한다.
        assertEquals(lastDay.bedTime, ranged.bedTime)
        assertEquals(lastDay.sleepScore, ranged.sleepScore)
    }
}
