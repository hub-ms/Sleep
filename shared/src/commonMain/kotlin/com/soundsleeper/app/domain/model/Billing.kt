package com.soundsleeper.app.domain.model

/** 스토어 구매 상태. */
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
}

/** 스토어에서 받은 구매 하나(서버 검증에 보낸다). */
data class BillingPurchaseResult(
    val productId: String,
    val purchaseToken: String,
    val orderId: String?,
    val state: BillingPurchaseState,
    val isAcknowledged: Boolean,
)

/** 서버가 확인한 구독 상태. */
data class SubscriptionStatus(
    val isPremium: Boolean,
    val productId: String? = null,
    val status: String = "NONE",
    val expiryTimeMillis: Long? = null,
    val willRenew: Boolean = false,
)

/**
 * 서버가 가입일 기준으로 판정해 내려주는 요금제 코호트.
 *
 * @property legacyEligible true 면 구가(얼리버드) 유지 대상.
 * @property earlyBirdOpen 지금 가입해도 아직 얼리버드 대상이 되는지(전환 시각 전인지).
 * @property legacyCutoffAt 전환 시각(ISO-8601). 아직 정해지지 않았으면 null.
 */
data class PricingTier(
    val legacyEligible: Boolean,
    val earlyBirdOpen: Boolean = true,
    val legacyCutoffAt: String? = null,
)

/** Play Console·RevenueCat에 등록된 구독 상품과 요금제 ID. */
object BillingProducts {
    /**
     * Play Console 의 구독 상품 ID.
     *
     * 하이픈을 쓸 수 없다 — Play 는 구독 상품 ID 에 소문자·숫자·밑줄(_)·마침표(.)만 받고
     * 40자로 제한한다. 반대로 **기본 요금제 ID 는 하이픈만 되고 밑줄이 안 된다**
     * (`somniwave-premium-monthly` 처럼). 두 규칙이 서로 달라서 헷갈리기 쉽다.
     */
    const val PREMIUM_SUBSCRIPTION = "somniwave_premium"

    // base plan ID 상수는 원래 두지 않았다 — 결제 주기(billingPeriodIso8601: P1M / P1Y)만으로
    // 월간·연간을 판정하면 Play Console의 base plan ID 철자가 바뀌어도 화면이 깨지지 않기
    // 때문이다. 하지만 그랜드파더링(기존/복귀 유저는 구가 유지, 신규 유저는 신가)이 들어오면
    // 같은 주기에 가격이 다른 base plan 두 개가 동시에 존재하므로, 주기만으로는 둘을 구분할
    // 수 없다 — 그래서 이 두 쌍만큼은 ID로 명시한다.
    //
    // 기존 콘솔 구성(구가, 월 5,900 / 연 29,000): `somniwave-premium-monthly`,
    // `somniwave-premium-yearly` + 연간 오퍼 `somniwave-premium-yearly-benefit`
    // (7일 무료 → 1년 반값 → 정상가). 이미 구독 중인 유저가 걸려 있으므로 그대로 둔다.
    //
    // 신가(월 7,900 / 연 39,000)는 Play Console에 아직 없다 — 신규 전용 분기를 켜려면
    // 아래 ID로 base plan을 새로 만들고 가격을 매겨야 한다.
    const val LEGACY_MONTHLY_BASE_PLAN = "somniwave-premium-monthly"
    const val LEGACY_YEARLY_BASE_PLAN = "somniwave-premium-yearly"
    const val CURRENT_MONTHLY_BASE_PLAN = "somniwave-premium-monthly-v2"
    const val CURRENT_YEARLY_BASE_PLAN = "somniwave-premium-yearly-v2"

    /** [tier]에 해당하는 base plan ID만. Play Console에 신가 base plan이 없는 동안은
     * legacyEligible이 아니어도 구가 ID가 섞여 보일 수 있다 — 콘솔에 신가를 만들고 나면
     * 정확히 분리된다. */
    fun basePlanIdsFor(tier: PricingTier): Set<String> = if (tier.legacyEligible) {
        setOf(LEGACY_MONTHLY_BASE_PLAN, LEGACY_YEARLY_BASE_PLAN)
    } else {
        setOf(CURRENT_MONTHLY_BASE_PLAN, CURRENT_YEARLY_BASE_PLAN)
    }

    // 구글 API 호출 시 사용할 상품 리스트
    val ALL_PRODUCTS = listOf(PREMIUM_SUBSCRIPTION)
}
