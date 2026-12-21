package com.somniwave.app.data.remote.dto.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** 앱 원격 설정(`GET /api/v1/app-config`, 인증 불필요). 모르는 값이나 실패는 모두 꺼진 것으로 본다. */
@Serializable
data class AppConfigResponse(
    @SerialName("enableReviewerLogin") val enableReviewerLogin: Boolean = false,
)
