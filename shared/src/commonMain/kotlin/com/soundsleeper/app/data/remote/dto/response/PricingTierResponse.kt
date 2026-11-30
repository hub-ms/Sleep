package com.soundsleeper.app.data.remote.dto.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 요금제 분기 응답. [legacyEligible]가 true면 구가 요금제를 보여준다.
 * [earlyBirdOpen]·[legacyCutoffAt]은 나중에 추가된 필드라, 구버전 서버가 빼먹어도
 * 기존 동작(전환 전)으로 읽히도록 기본값을 둔다.
 */
@Serializable
data class PricingTierResponse(
    @SerialName("legacyEligible") val legacyEligible: Boolean = true,
    @SerialName("earlyBirdOpen") val earlyBirdOpen: Boolean = true,
    @SerialName("legacyCutoffAt") val legacyCutoffAt: String? = null,
)
