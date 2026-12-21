package com.somniwave.app.domain.model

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

    /**
     * [allowedBasePlanId](예: `somniwave-premium-yearly`)와 이 상품의 base plan이 일치하는지 확인한다.
     * `basePlanId:offerId` (콜론 구분)뿐만 아니라 `basePlanId-offerId`, `basePlanId_offerId` 등
     * 다양한 오퍼 식별자 형식도 안전하게 허용한다.
     */
    fun matchesBasePlan(allowedBasePlanId: String): Boolean {
        if (allowedBasePlanId.isBlank()) return false
        return basePlanId == allowedBasePlanId ||
                planId == allowedBasePlanId ||
                planId.startsWith("$allowedBasePlanId:") ||
                planId.startsWith("$allowedBasePlanId-") ||
                planId.startsWith("${allowedBasePlanId}_")
    }
}

/** 스토어에서 받은 구매 하나(서버 검증에 보낸다). */
data class BillingPurchaseResult(
    val productId: String,
    val purchaseToken: String,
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
 * 파운더스 특별가(얼리버드) 창. 서버가 가입(또는 게스트 시작)부터 1년으로 정한다. 값이 있으면 창 안이다.
 * 화면은 배너·배지를 보일지만 정하고 남은 시간은 보여주지 않는다. 가격은 Play base plan 가격 그대로다.
 *
 * [clockOffsetMillis] = 서버 시각 − 기기 시각(응답 받은 순간). 남은 시간을 "기기 now + 보정값" 으로 계산하므로
 * 기기 시계를 뒤로 돌려도 창이 늘어나지 않는다.
 */
data class EarlyBirdOffer(
    val endsAtMillis: Long,
    val clockOffsetMillis: Long = 0L,
) {
    /** 남은 시간(ms). 0 이하면 끝났다. */
    fun remainingMillis(deviceNowMillis: Long): Long = endsAtMillis - (deviceNowMillis + clockOffsetMillis)

    fun isOpen(deviceNowMillis: Long): Boolean = remainingMillis(deviceNowMillis) > 0
}

/**
 * 얼리버드 조회 결과. 종료 안내 여부와 현재 사용 가능한 오퍼를 분리한다.
 * [trialEligible]: 연간 무료체험 자격(계정당 첫 결제 1번). 파운더스 대상 여부와 무관하다.
 */
data class EarlyBirdStatus(
    val offer: EarlyBirdOffer? = null,
    val expired: Boolean = false,
    val trialEligible: Boolean = true,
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

    // 2026-12-11 가격 정책: 출시 기념 파운더스 특별가로 base plan 가격 자체를 월 4,400 / 연 24,500 으로 둔다
    // (연간은 7일 무료체험 오퍼 유지). 나중에 정가(월 8,900 / 연 49,000)로 올릴 때 Play Console 에서 기존 구독자
    // 가격을 유지하면 구독을 이어 가는 동안 특별가가 그대로 갱신된다. 사용자별 오퍼를 고르지 않는다.
    const val MONTHLY_BASE_PLAN = "somniwave-premium-monthly"
    const val YEARLY_BASE_PLAN = "somniwave-premium-yearly"

    /** 화면에 올릴 수 있는 base plan. */
    val BASE_PLANS = setOf(MONTHLY_BASE_PLAN, YEARLY_BASE_PLAN)

    // 구글 API 호출 시 사용할 상품 리스트
    val ALL_PRODUCTS = listOf(PREMIUM_SUBSCRIPTION)
}

/**
 * 오퍼 phase 가운데 카드에 "할인가"로 보일 단계: 무료(0원)도 정가 단계도 아닌 첫 유료 단계.
 * 예: 7일 무료 → 할인 1년 → 정가 순이면 가운데 단계를 고른다. 없으면 null.
 */
fun <T> pickIntroPhase(phases: List<T>, fullPhase: T, amountMicros: (T) -> Long): T? =
    phases.firstOrNull { it != fullPhase && amountMicros(it) > 0L }
