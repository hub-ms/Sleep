package com.soundsleeper.app.ui.paywall

import com.soundsleeper.app.domain.model.PricingTier

/**
 * 페이월·마이페이지에 띄우는 얼리버드 요금 안내.
 *
 * 요금 코호트는 **가입일** 기준이다(서버 `SubscriptionService.pricingTier`). 그래서 구독을
 * 하지 않아도 전환 시각 전에 가입만 해두면 얼리버드 요금이 계속 유지된다. 이 점이
 * 가입 전환의 핵심 동기라 상태를 둘로 나눠 보여준다.
 */
enum class EarlyBirdStatus {
    /** 이미 얼리버드 코호트에 든 회원: "얼리버드 요금 확보". */
    LOCKED,

    /** 아직 가입하지 않은 게스트, 전환 전: "지금 가입하면 얼리버드 요금". */
    OPEN_FOR_SIGNUP,
}

/**
 * 얼리버드 안내를 띄울지 정한다. 요금제 분기를 확인하지 못했으면([tier] == null) 아무것도
 * 약속하지 않는다 — 결제 화면의 가격은 실패 시 구가로 떨어지지만, "평생 유지" 같은 약속은
 * 서버가 확인해 준 경우에만 해야 한다.
 */
fun resolveEarlyBirdStatus(isGuest: Boolean, tier: PricingTier?): EarlyBirdStatus? = when {
    tier == null -> null
    isGuest -> EarlyBirdStatus.OPEN_FOR_SIGNUP.takeIf { tier.earlyBirdOpen }
    tier.legacyEligible -> EarlyBirdStatus.LOCKED
    else -> null
}
