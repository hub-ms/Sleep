package com.soundsleeper.app.config

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Positive
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.validation.annotation.Validated

/** `jwt.*` 설정: 서명 비밀키(HS256, 32바이트 이상)와 access/refresh 토큰 만료 시간(ms). */
@ConfigurationProperties(prefix = "jwt")
@Validated
data class JwtProperties(
    @field:NotBlank val secretKey: String,
    @field:Positive val accessTokenExpiry: Long = 1800000L,
    @field:Positive val refreshTokenExpiry: Long = 604800000L
)
