package com.somniwave.app.util

import kotlin.math.roundToInt
import com.somniwave.app.util.SleepSessionUtil.sleepScore
import kotlinx.datetime.LocalDate
import com.somniwave.app.testing.TestModels
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RecentNightsSummaryTest {

    @Test
    fun needsAtLeastThreeScoredNights() {
        val two = listOf(TestModels.session(sleepEfficiency = 80), TestModels.session(sleepEfficiency = 82))
        assertNull(RecentNightsSummary.from(todayScore = 90, todayWakeCount = 1, recent = two))

        val withUnscored = two + TestModels.session(sleepEfficiency = 0)
        assertNull(RecentNightsSummary.from(todayScore = 90, todayWakeCount = 1, recent = withUnscored))
    }

    @Test
    fun comparesScoreAndWakeCountWithRecentAverage() {
        // 점수는 리포트와 같은 종합 점수(sleepScore)로 비교한다. 날짜가 달라야 각 밤으로 센다.
        val recent = listOf(
            TestModels.session(date = LocalDate(2026, 11, 18), wakeCount = 3),
            TestModels.session(date = LocalDate(2026, 11, 19), wakeCount = 4, lightMinutes = 200.0),
            TestModels.session(date = LocalDate(2026, 11, 20), wakeCount = 2),
        )
        val avg = recent.map { it.sleepScore }.average()
        val summary = RecentNightsSummary.from(todayScore = 95, todayWakeCount = 1, recent = recent)!!
        assertEquals(3, summary.nights)
        assertEquals((95 - avg).roundToInt(), summary.scoreDelta)
        assertEquals(-2, summary.wakeDelta)
    }

    @Test
    fun noTodayScoreGivesNoSummary() {
        val recent = List(3) { TestModels.session(sleepEfficiency = 80) }
        assertNull(RecentNightsSummary.from(todayScore = 0, todayWakeCount = 0, recent = recent))
    }
}
