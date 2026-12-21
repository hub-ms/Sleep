package com.somniwave.app.ui.paywall

import com.somniwave.app.domain.model.pickIntroPhase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** 오퍼 phase 가운데 할인 단계 고르기(무료체험 → 할인 → 정가). */
class EarlyBirdOfferTest {
    private data class Phase(val period: String, val micros: Long)

    @Test
    fun earlyBirdOfferPicksFirstYearDiscountBetweenTrialAndFullPrice() {
        val full = Phase("P1Y", 49_000_000_000L)
        val phases = listOf(Phase("P1W", 0L), Phase("P1Y", 24_500_000_000L), full)
        assertEquals(Phase("P1Y", 24_500_000_000L), pickIntroPhase(phases, full) { it.micros })
    }

    @Test
    fun trialOnlyOfferHasNoDiscountPhase() {
        val full = Phase("P1Y", 49_000_000_000L)
        assertNull(pickIntroPhase(listOf(Phase("P1W", 0L), full), full) { it.micros })
    }
}
