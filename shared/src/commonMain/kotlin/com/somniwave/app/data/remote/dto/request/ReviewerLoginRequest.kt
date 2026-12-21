package com.somniwave.app.data.remote.dto.request

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** 스토어 심사관 로그인 요청(`POST /auth/reviewer`). 값은 심사관이 직접 입력하고 앱에는 저장하지 않는다. */
@Serializable
data class ReviewerLoginRequest(
    @SerialName("email") val email: String,
    @SerialName("password") val password: String,
)
