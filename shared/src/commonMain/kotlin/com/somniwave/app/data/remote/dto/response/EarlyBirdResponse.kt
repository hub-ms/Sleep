package com.somniwave.app.data.remote.dto.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 파운더스 특별가 창(가입 후 1년)과 무료체험 자격. 창은 서버가 정한다 — 재설치·기기 시계로 늘어나지 않게.
 *
 * - [eligible]: 지금 파운더스 특별가 배너를 보여 줄 대상인지.
 * - [endsAt]: 창이 끝나는 시각(ISO-8601). 창이 없으면 null.
 * - [serverNow]: 응답 시점의 서버 시각.
 * - [trialEligible]: 연간 7일 무료체험을 줄 수 있는지. 계정당 첫 결제 1번만(구독 기록이 있으면 false).
 *   파운더스 대상 여부와 무관하다. 게스트는 결제할 수 없어 항상 true.
 */
@Serializable
data class EarlyBirdResponse(
    @SerialName("eligible") val eligible: Boolean = false,
    @SerialName("endsAt") val endsAt: String? = null,
    @SerialName("serverNow") val serverNow: String? = null,
    @SerialName("trialEligible") val trialEligible: Boolean = true,
)
