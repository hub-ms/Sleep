package com.soundsleeper.app.data.remote.dto.request

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** `PATCH /user/nickname` 요청 본문. */
@Serializable
data class NicknameUpdateRequest(
    @SerialName("nickname") val nickname: String,
)
