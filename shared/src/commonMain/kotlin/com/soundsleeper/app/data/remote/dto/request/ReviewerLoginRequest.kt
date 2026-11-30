package com.soundsleeper.app.data.remote.dto.request

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** 스토어 심사 계정 이메일 로그인 요청. 일반 사용자용 이메일 로그인은 없다. */
@Serializable
data class ReviewerLoginRequest(
    @SerialName("email") val email: String,
    @SerialName("password") val password: String,
)
