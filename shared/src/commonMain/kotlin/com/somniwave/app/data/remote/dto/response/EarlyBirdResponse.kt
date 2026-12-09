package com.somniwave.app.data.remote.dto.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 24시간 얼리버드(연간 첫해 50%) 자격. 창은 서버가 정한다 — 재설치·기기 시계로 늘어나지 않게.
 *
 * - [eligible]: 지금 얼리버드 오퍼로 결제할 수 있는지.
 * - [endsAt]: 창이 끝나는 시각(ISO-8601). 창이 없으면 null.
 * - [serverNow]: 응답 시점의 서버 시각. 앱은 기기 시계와의 차이를 보정해 남은 시간을 센다.
 */
@Serializable
data class EarlyBirdResponse(
    @SerialName("eligible") val eligible: Boolean = false,
    @SerialName("endsAt") val endsAt: String? = null,
    @SerialName("serverNow") val serverNow: String? = null,
)
