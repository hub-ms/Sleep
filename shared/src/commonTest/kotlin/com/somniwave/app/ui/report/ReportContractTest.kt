package com.somniwave.app.ui.report

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** [ReportContract.ReportData]의 평균 계산 프로퍼티(averageSleepMinutes/averageLatencyMinutes/averageScore). */
class ReportContractTest {

    private fun reportData(
        dailySleepMinutes: Map<LocalDate, Double> = emptyMap(),
        dailySleepLatencyMinutes: Map<LocalDate, Double> = emptyMap(),
        dailyScores: Map<LocalDate, Int> = emptyMap(),
    ) = ReportContract.ReportData(
        sessionId = "test",
        environmentHistory = emptyList(),
        bedTime = LocalDateTime(2026, 1, 1, 23, 0),
        wakeTime = LocalDateTime(2026, 1, 2, 7, 0),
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
        dailySleepMinutes = dailySleepMinutes,
        dailyScores = dailyScores,
        dailySleepLatencyMinutes = dailySleepLatencyMinutes,
        dailyWakeCounts = emptyMap(),
        totalWakeCount = 0,
        dailyAvgNoises = emptyMap(),
    )

    @Test
    fun `일별 기록이 없으면 평균은 모두 null`() {
        val data = reportData()
        assertNull(data.averageSleepMinutes)
        assertNull(data.averageLatencyMinutes)
        assertNull(data.averageScore)
    }

    @Test
    fun `averageSleepMinutes는 반올림한 정수`() {
        val data = reportData(
            dailySleepMinutes = mapOf(
                LocalDate(2026, 1, 1) to 300.0,
                LocalDate(2026, 1, 2) to 361.0,
            )
        )
        // (300 + 361) / 2 = 330.5 -> round to 331 (HALF_UP 기준)
        assertEquals(331, data.averageSleepMinutes)
    }

    @Test
    fun `averageLatencyMinutes는 반올림 없이 Double 평균`() {
        val data = reportData(
            dailySleepLatencyMinutes = mapOf(
                LocalDate(2026, 1, 1) to 10.0,
                LocalDate(2026, 1, 2) to 21.0,
            )
        )
        assertEquals(15.5, data.averageLatencyMinutes)
    }

    @Test
    fun `averageScore는 평균을 반올림한다`() {
        val data = reportData(
            dailyScores = mapOf(
                LocalDate(2026, 1, 1) to 80,
                LocalDate(2026, 1, 2) to 85,
            )
        )
        // (80 + 85) / 2 = 82.5 -> 반올림 83 (12-11: 내림이라 평균이 늘 낮게 보였다)
        assertEquals(83, data.averageScore)
    }
}
