package com.soundsleeper.app.data.remote.dto.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PricingTierResponse(
    @SerialName("legacyEligible") val legacyEligible: Boolean = true,
)
