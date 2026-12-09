package com.somniwave.app.ui.paywall

import com.somniwave.app.domain.model.BillingProductDetails
import com.somniwave.app.domain.model.BillingProducts
import kotlin.test.Test
import kotlin.test.assertEquals

class SelectPlanCardsTest {
    private fun option(
        planId: String,
        period: String,
        trial: String? = null,
        introMicros: Long? = null,
        earlyBird: Boolean = false,
    ) = BillingProductDetails(
        productId = BillingProducts.PREMIUM_SUBSCRIPTION,
        planId = planId,
        formattedPrice = "₩49,000",
        priceAmountMicros = 49_000_000_000L,
        currencyCode = "KRW",
        billingPeriodIso8601 = period,
        freeTrialPeriodIso8601 = trial,
        introPriceAmountMicros = introMicros,
        isEarlyBird = earlyBird,
    )

    private val yearlyBase = option("somniwave-premium-yearly", "P1Y")
    private val yearlyTrial = option("somniwave-premium-yearly:free-trial", "P1Y", trial = "P7D")
    private val yearlyEarlyBird = option(
        "somniwave-premium-yearly:early-bird", "P1Y", trial = "P7D", introMicros = 24_500_000_000L, earlyBird = true,
    )
    private val monthly = option("somniwave-premium-monthly", "P1M")
    private val all = listOf(monthly, yearlyBase, yearlyTrial, yearlyEarlyBird)

    @Test
    fun `얼리버드 창이 열려 있으면 연간은 얼리버드 오퍼를 고르고 긴 주기가 먼저 온다`() {
        assertEquals(
            listOf(yearlyEarlyBird.planId, monthly.planId),
            selectPlanCards(all, earlyBirdEligible = true).map { it.planId },
        )
    }

    @Test
    fun `창이 끝났으면 얼리버드 오퍼를 빼고 정가 무료체험을 고른다`() {
        assertEquals(
            listOf(yearlyTrial.planId, monthly.planId),
            selectPlanCards(all, earlyBirdEligible = false).map { it.planId },
        )
    }

    @Test
    fun `체험 오퍼가 안 내려오면 연간 기본 요금제로 떨어진다`() {
        assertEquals(
            listOf(yearlyBase.planId, monthly.planId),
            selectPlanCards(listOf(yearlyBase, monthly, yearlyEarlyBird), earlyBirdEligible = false).map { it.planId },
        )
    }

    @Test
    fun `화면에 올리지 않는 base plan 은 거른다`() {
        val other = option("somniwave-premium-lifetime", "P1Y")
        assertEquals(listOf(monthly.planId), selectPlanCards(listOf(other, monthly), earlyBirdEligible = true).map { it.planId })
    }
}
