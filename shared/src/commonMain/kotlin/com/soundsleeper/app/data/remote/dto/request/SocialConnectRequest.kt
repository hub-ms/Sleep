package com.soundsleeper.app.data.remote.dto.request

import com.soundsleeper.app.enum_.AuthProvider
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** 소셜 수단 연결 요청(provider와 소셜 토큰). */
@Serializable
data class SocialConnectRequest(
    @SerialName("provider") val provider: AuthProvider,
    @SerialName("accessToken") val accessToken: String
)
