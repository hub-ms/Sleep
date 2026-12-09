package com.somniwave.app.dto_new.response

import com.fasterxml.jackson.annotation.JsonProperty
import com.somniwave.app.exception.WithdrawnStatus
import java.time.OffsetDateTime

/**
 * 탈퇴 처리된 계정으로 로그인했을 때(410)의 본문.
 *
 * - status: BLOCKED(7일 이내) / RESTORABLE(7~30일) / EXPIRED(30일 이후). 앱은 이 값으로 다이얼로그를 고른다.
 * - isRestorable: status == RESTORABLE. 예전 앱 호환용으로 남긴다.
 * - restorableUntil: BLOCKED 면 다시 가입할 수 있는 시각, RESTORABLE 이면 복구할 수 있는 마지막 시각.
 *   서버 로컬 시각을 그대로 보내면 앱이 시간대를 몰라 안내 시각이 어긋났다. 오프셋을 붙여 보낸다.
 *
 * 🐛 Kotlin 의 `isXxx` 프로퍼티는 Jackson 이 `is` 를 떼고 "restorable" 로 직렬화한다. 키 이름을 명시해
 * 고정한다(AuthControllerTest 가 지킨다).
 */
data class WithdrawnAccountResponse(
    val message: String,
    @get:JsonProperty("isRestorable")
    val isRestorable: Boolean,
    val restorableUntil: OffsetDateTime?,
    val status: WithdrawnStatus,
)
