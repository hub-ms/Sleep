package com.somniwave.app.ui.paywall

import com.somniwave.app.domain.model.BillingProductDetails
import com.somniwave.app.domain.model.BillingProducts
import com.somniwave.app.domain.model.pickIntroPhase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** 12-08 페이월 연간 카드에 얼리버드 가격이 안 보이던 문제: 할인 단계 고르기와 원인 판별. */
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

    private fun yearly(planId: String, earlyBird: Boolean, introFormatted: String?) = BillingProductDetails(
        productId = BillingProducts.PREMIUM_SUBSCRIPTION,
        planId = planId,
        formattedPrice = "₩49,000",
        priceAmountMicros = 49_000_000_000L,
        currencyCode = "KRW",
        billingPeriodIso8601 = "P1Y",
        freeTrialPeriodIso8601 = "P7D",
        introPriceFormatted = introFormatted,
        isEarlyBird = earlyBird,
    )

    @Test
    fun missingOfferAndMissingDiscountAreReportedSeparately() {
        val trial = yearly("somniwave-premium-yearly:free-trial", earlyBird = false, introFormatted = null)
        assertEquals("offer_not_returned", earlyBirdCardIssue(listOf(trial)))
        val noDiscount = yearly("somniwave-premium-yearly:early-bird", earlyBird = true, introFormatted = null)
        assertEquals("no_discount_phase", earlyBirdCardIssue(listOf(trial, noDiscount)))
        val ok = yearly("somniwave-premium-yearly:early-bird", earlyBird = true, introFormatted = "₩24,500")
        assertNull(earlyBirdCardIssue(listOf(trial, ok)))
    }
}
