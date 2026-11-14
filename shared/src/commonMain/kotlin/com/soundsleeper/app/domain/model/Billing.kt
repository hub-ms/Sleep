package com.soundsleeper.app.domain.model

enum class BillingPurchaseState {
    PURCHASED, PENDING, UNSPECIFIED
}

/**
 * 화면에 카드 한 장으로 그려지는 구독 선택지 하나 = Play 의 base plan 하나.
 *
 * [productId] 는 Play 의 구독 상품 ID(`somniwave_premium`) 라서 월간·연간이 **같은 값**을
 * 갖는다. 카드를 구분하고 결제할 오퍼를 되찾는 키는 [planId] 다. 예전에는 productId 하나로
 * 둘을 겸하려다 구독 상품 전체가 카드 한 장으로 접혀서 월간/연간 비교 자체가 불가능했다.
 *
 * ## 가격이 한 개가 아니다
 *
 * 프로모 오퍼는 단계(phase)가 여럿이다 — 7일 무료 → 1년 반값 → 이후 정상가. 예전에는
 * `fullPricePhase` 하나만 집어 와서 **"1년 50% 반값"이라고 적어 놓고 정가를 보여줬다.**
 * [formattedPrice] 는 끝까지 갔을 때의 **정가**이고, 할인 단계는 [introPriceFormatted]
 * 쪽에 따로 싣는다.
 */
data class BillingProductDetails(
    val productId: String,
    /**
     * 결제할 오퍼의 식별자. Play 에서 base plan 만 있으면 `basePlanId`,
     * 오퍼가 붙으면 `basePlanId:offerId` 형태다.
     */
    val planId: String,
    /** 할인이 모두 끝난 뒤의 정상 가격. */
    val formattedPrice: String,
    val priceAmountMicros: Long,
    val currencyCode: String,
    val billingPeriodIso8601: String,

    /** 무료 체험 기간. 없으면 null. */
    val freeTrialPeriodIso8601: String? = null,

    /** [planId] 에서 떼어낸 오퍼 ID. base plan 만 있으면 null. */
    val offerId: String? = null,
    /** 할인 단계의 표시 가격(예: 반값). 할인 단계가 없으면 null. */
    val introPriceFormatted: String? = null,
    val introPriceAmountMicros: Long? = null,
    /** 할인이 적용되는 한 주기의 길이(예: P1Y). */
    val introPeriodIso8601: String? = null,
    /** 할인이 몇 주기 동안 적용되는지. */
    val introCycleCount: Int? = null,
) {
    /** 기본 요금제 ID. 오퍼가 붙어 있어도 같은 요금제면 같은 값이다. */
    val basePlanId: String get() = planId.substringBefore(':')

    /** 무료 체험이든 할인이든, 첫 결제가 정가가 아닌 경우. */
    val hasIntroOffer: Boolean
        get() = freeTrialPeriodIso8601 != null || introPriceFormatted != null
}

data class BillingPurchaseResult(
    val productId: String,
    val purchaseToken: String,
    val orderId: String?,
    val state: BillingPurchaseState,
    val isAcknowledged: Boolean,
)

data class SubscriptionStatus(
    val isPremium: Boolean,
    val productId: String? = null,
    val status: String = "NONE",
    val expiryTimeMillis: Long? = null,
    val willRenew: Boolean = false,
)
object BillingProducts {
    /**
     * Play Console 의 구독 상품 ID.
     *
     * 하이픈을 쓸 수 없다 — Play 는 구독 상품 ID 에 소문자·숫자·밑줄(_)·마침표(.)만 받고
     * 40자로 제한한다. 반대로 **기본 요금제 ID 는 하이픈만 되고 밑줄이 안 된다**
     * (`somniwave-premium-monthly` 처럼). 두 규칙이 서로 달라서 헷갈리기 쉽다.
     */
    const val PREMIUM_SUBSCRIPTION = "somniwave_premium"

    // base plan ID 상수는 두지 않는다. Play Console 의 base plan ID 철자에 의존하는 대신
    // 결제 주기(billingPeriodIso8601: P1M / P1Y)로 월간·연간을 판정한다 — 철자가 바뀌어도
    // 화면이 조용히 깨지지 않는다.
    //
    // 참고로 현재 콘솔 구성은 기본 요금제 둘(`somniwave-premium-monthly`,
    // `somniwave-premium-yearly`)과 연간에 붙은 오퍼 하나
    // (`somniwave-premium-yearly-benefit`: 7일 무료 → 1년 반값 → 정상가)다.
    // 오퍼는 카드가 아니라 가격 단계이므로 화면에는 카드가 두 장 그려진다.

    // 구글 API 호출 시 사용할 상품 리스트
    val ALL_PRODUCTS = listOf(PREMIUM_SUBSCRIPTION)
}
