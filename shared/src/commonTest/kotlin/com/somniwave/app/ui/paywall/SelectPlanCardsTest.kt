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
    ) = BillingProductDetails(
        productId = BillingProducts.PREMIUM_SUBSCRIPTION,
        planId = planId,
        formattedPrice = "₩24,500",
        priceAmountMicros = 24_500_000_000L,
        currencyCode = "KRW",
        billingPeriodIso8601 = period,
        freeTrialPeriodIso8601 = trial,
        offerId = planId.substringAfter(':', "").takeIf { it.isNotEmpty() },
        introPriceAmountMicros = introMicros,
    )

    private val yearlyBase = option("somniwave-premium-yearly", "P1Y")
    private val yearlyTrial = option("somniwave-premium-yearly:free-trial", "P1Y", trial = "P7D")
    // 12-11 에 비활성화한 옛 얼리버드 오퍼. 콘솔에 남아 내려와도 고르지 않아야 한다.
    private val yearlyOldOffer = option("somniwave-premium-yearly:somniwave-earlybird-benefit", "P1Y", introMicros = 12_000_000_000L)
    private val monthly = option("somniwave-premium-monthly", "P1M")

    @Test
    fun `연간은 무료체험 오퍼를 고르고 긴 주기가 먼저 온다`() {
        assertEquals(
            listOf(yearlyTrial.planId, monthly.planId),
            selectPlanCards(listOf(monthly, yearlyBase, yearlyOldOffer, yearlyTrial)).map { it.planId },
        )
    }

    @Test
    fun `체험 오퍼가 없으면 다른 오퍼보다 기본 요금제를 고른다`() {
        assertEquals(
            listOf(yearlyBase.planId, monthly.planId),
            selectPlanCards(listOf(yearlyOldOffer, yearlyBase, monthly)).map { it.planId },
        )
    }

    @Test
    fun `월간 체험 오퍼는 버리고 월간 기본 요금제를 고른다`() {
        val monthlyTrial = option("somniwave-premium-monthly:free-trial", "P1M", trial = "P7D")
        assertEquals(
            listOf(yearlyTrial.planId, monthly.planId),
            selectPlanCards(listOf(monthlyTrial, monthly, yearlyTrial, yearlyBase)).map { it.planId },
        )
    }

    @Test
    fun `무료체험 자격이 없는 계정은 연간 기본 요금제를 고른다`() {
        assertEquals(
            listOf(yearlyBase.planId, monthly.planId),
            selectPlanCards(listOf(monthly, yearlyBase, yearlyOldOffer, yearlyTrial), trialEligible = false)
                .map { it.planId },
        )
    }

    @Test
    fun `화면에 올리지 않는 base plan 은 거른다`() {
        val other = option("somniwave-premium-lifetime", "P1Y")
        assertEquals(listOf(monthly.planId), selectPlanCards(listOf(other, monthly)).map { it.planId })
    }
}
