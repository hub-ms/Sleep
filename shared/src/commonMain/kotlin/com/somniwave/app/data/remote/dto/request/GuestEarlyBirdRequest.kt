package com.somniwave.app.data.remote.dto.request

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** 게스트 시작 시 얼리버드 창을 여는 요청. [deviceHash] 는 기기 ID 의 SHA-256(원문은 보내지 않는다). */
@Serializable
data class GuestEarlyBirdRequest(
    @SerialName("deviceHash") val deviceHash: String,
)
