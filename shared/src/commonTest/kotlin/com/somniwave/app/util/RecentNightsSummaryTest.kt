package com.somniwave.app.util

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
        val recent = listOf(
            TestModels.session(sleepEfficiency = 80, wakeCount = 3),
            TestModels.session(sleepEfficiency = 84, wakeCount = 4),
            TestModels.session(sleepEfficiency = 82, wakeCount = 2),
        )
        val summary = RecentNightsSummary.from(todayScore = 88, todayWakeCount = 1, recent = recent)!!
        assertEquals(3, summary.nights)
        assertEquals(6, summary.scoreDelta)
        assertEquals(-2, summary.wakeDelta)
    }

    @Test
    fun noTodayScoreGivesNoSummary() {
        val recent = List(3) { TestModels.session(sleepEfficiency = 80) }
        assertNull(RecentNightsSummary.from(todayScore = 0, todayWakeCount = 0, recent = recent))
    }
}
