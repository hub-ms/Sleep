package com.soundsleeper.app.dto_new.response

import com.fasterxml.jackson.annotation.JsonProperty
import java.time.LocalDateTime

/**
 * 탈퇴 처리된 계정으로 로그인했을 때(410)의 본문.
 *
 * - isRestorable=false: 탈퇴 후 7일 이내라 재가입·복구 불가. [restorableUntil] 은 다시 가입할 수 있는 시각.
 * - isRestorable=true: 7~30일 사이라 복구 가능. [restorableUntil] 은 복구할 수 있는 마지막 시각.
 *
 * 🐛 Kotlin 의 `isXxx` 프로퍼티는 Jackson 이 `is` 를 떼고 "restorable" 로 직렬화한다. 앱 DTO 는
 * "isRestorable" 을 읽기 때문에 본문 해석에 실패했고, 앱은 실패 시 "복구 가능"으로 떨어져
 * 복구 다이얼로그가 끝없이 반복됐다. 키 이름을 명시해 고정한다(AuthControllerTest 가 지킨다).
 */
data class WithdrawnAccountResponse(
    val message: String,
    @get:JsonProperty("isRestorable")
    val isRestorable: Boolean,
    val restorableUntil: LocalDateTime?,
)
