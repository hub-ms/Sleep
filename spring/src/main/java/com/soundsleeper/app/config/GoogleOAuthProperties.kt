package com.soundsleeper.app.config

import jakarta.validation.constraints.NotBlank
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.validation.annotation.Validated

// 안드로이드 CredentialManager(GetGoogleIdOption.setServerClientId)가 요청하는 것과 같은
// 값이어야 한다 — ID 토큰의 audience(aud)가 이 값과 일치해야 GoogleVerifier가 통과시킨다.
@ConfigurationProperties(prefix = "app.google-oauth")
@Validated
data class GoogleOAuthProperties(
    @field:NotBlank val clientId: String,
)
