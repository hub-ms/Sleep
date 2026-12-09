package com.somniwave.app.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 오퍼가 붙은 요금제를 어떻게 읽는지.
 *
 * Play 는 base plan 만 있으면 `basePlanId`, 오퍼가 붙으면 `basePlanId:offerId` 를 준다.
 * 이 구분을 잘못하면 같은 요금제의 기본가와 프로모가 서로 다른 카드로 갈라지거나,
 * 반대로 서로 다른 요금제가 한 장으로 접힌다.
 */
class BillingProductDetailsTest {

    private fun product(
        planId: String,
        trial: String? = null,
        introPrice: String? = null,
    ) = BillingProductDetails(
        productId = BillingProducts.PREMIUM_SUBSCRIPTION,
        planId = planId,
        formattedPrice = "₩39,000",
        priceAmountMicros = 39_000_000_000L,
        currencyCode = "KRW",
        billingPeriodIso8601 = "P1Y",
        freeTrialPeriodIso8601 = trial,
        introPriceFormatted = introPrice,
    )

    @Test
    fun `오퍼가 붙어도 기본 요금제 ID 는 같다`() {
        val base = product("somniwave-premium-yearly")
        val promo = product("somniwave-premium-yearly:somniwave-premium-yearly-benefit")
        assertEquals(base.basePlanId, promo.basePlanId)
        assertEquals("somniwave-premium-yearly", promo.basePlanId)
    }

    @Test
    fun `서로 다른 요금제는 묶이지 않는다`() {
        val monthly = product("somniwave-premium-monthly")
        val yearly = product("somniwave-premium-yearly")
        assertTrue(monthly.basePlanId != yearly.basePlanId)
    }

    @Test
    fun `matchesBasePlan은 다양한 구분자의 오퍼 ID를 지원한다`() {
        val basePlan = "somniwave-premium-yearly"
        val colonPromo = product("somniwave-premium-yearly:somniwave-premium-yearly-benefit")
        val hyphenPromo = product("somniwave-premium-yearly-benefit")
        val underscorePromo = product("somniwave-premium-yearly_trial")

        assertTrue(colonPromo.matchesBasePlan(basePlan))
        assertTrue(hyphenPromo.matchesBasePlan(basePlan))
        assertTrue(underscorePromo.matchesBasePlan(basePlan))
    }

    @Test
    fun `구독 상품 ID 는 Play 규칙을 지킨다`() {
        // Play 는 구독 상품 ID 에 소문자·숫자·밑줄·마침표만 받는다(하이픈 불가, 40자 이내).
        // 기본 요금제 ID 규칙(하이픈만 허용)과 정반대라 헷갈리기 쉬워 테스트로 못 박는다.
        val id = BillingProducts.PREMIUM_SUBSCRIPTION
        assertTrue(id.matches(Regex("[a-z0-9][a-z0-9_.]*")), "허용되지 않는 문자가 있다: $id")
        assertTrue(id.length <= 40)
    }
}
