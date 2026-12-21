package com.somniwave.app.data.remote.dto.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 탈퇴한 계정으로 로그인 시도 시 서버가 내려주는 본문(410 Gone).
 *
 * [message]는 사람이 읽을 서버 문구이지만 로케일 전환이 안 되므로 화면에 그대로 쓰지 않는다 —
 * [status]/[restorableUntil]만 가져다 앱이 직접 현지화된 문구를 구성한다.
 *
 * - [status]: BLOCKED(탈퇴 7일 이내) / RESTORABLE(7~30일) / EXPIRED(30일 이후). 예전 서버는 보내지 않는다(null).
 * - [isRestorable]: status == RESTORABLE. 키는 "isRestorable" 하나다 — 서버가 boolean `isXxx` 를
 *   전역으로 같은 이름으로 내보낸다(BooleanIsPrefixJacksonModule).
 * - [restorableUntil]: ISO-8601. 새 서버는 오프셋을 붙이고(…+09:00), 예전 서버는 붙이지 않는다.
 */
@Serializable
data class WithdrawnAccountResponse(
    @SerialName("message") val message: String = "",
    @SerialName("isRestorable") val isRestorable: Boolean = false,
    @SerialName("restorableUntil") val restorableUntil: String? = null,
    @SerialName("status") val status: String? = null,
)
