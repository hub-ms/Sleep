package com.soundsleeper.app.data.remote.dto.response

import com.soundsleeper.app.enum_.AuthProvider
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** 계정 정보 응답. 서버(Spring)와 앱이 같은 클래스를 쓴다. */
@Serializable
data class UserResponse(
    @SerialName("userId") val userId: Long = 0L,
    @SerialName("email") val email: String? = null,
    @SerialName("nickname") val nickname: String = "",
    @SerialName("isPremium") val isPremium: Boolean = false,
    @SerialName("isActive") val isActive: Boolean = true,
    @SerialName("lastLoginAt") val lastLoginAt: LocalDateTime? = null,
    @SerialName("createdAt") val createdAt: LocalDateTime = LocalDateTime(2023, 1, 1, 0, 0),
    @SerialName("updatedAt") val updatedAt: LocalDateTime? = null,
    @SerialName("connectedProviders") val connectedProviders: Set<AuthProvider> = emptySet(),
)
