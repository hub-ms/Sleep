package com.soundsleeper.app.dto_new.response

/**
 * 구독 요금제 분기.
 *
 * - [legacyEligible]: true면 구가(그랜드파더링) 요금제를, false면 신가 요금제를 보여준다.
 * - [earlyBirdOpen]: 지금 가입하면 아직 얼리버드(구가) 대상이 되는지. 전환 시각이 없거나 아직
 *   지나지 않았으면 true. 게스트에게 "지금 가입하면 얼리버드" 안내를 띄울지 판단하는 데 쓴다.
 * - [legacyCutoffAt]: 전환 시각(ISO-8601). 아직 정해지지 않았으면 null. 마감 카운트다운용.
 */
data class PricingTierResponse(
    val legacyEligible: Boolean,
    val earlyBirdOpen: Boolean = true,
    val legacyCutoffAt: String? = null,
)
