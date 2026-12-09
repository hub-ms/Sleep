package com.somniwave.app.data.remote.dto.response

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

/**
 * 탈퇴한 계정으로 로그인 시도 시 서버가 내려주는 본문(410 Gone).
 *
 * [message]는 사람이 읽을 서버 문구이지만 로케일 전환이 안 되므로 화면에 그대로 쓰지 않는다 —
 * [status]/[restorableUntil]만 가져다 앱이 직접 현지화된 문구를 구성한다.
 *
 * - [status]: BLOCKED(탈퇴 7일 이내) / RESTORABLE(7~30일) / EXPIRED(30일 이후). 예전 서버는 보내지 않는다(null).
 * - [isRestorable]: 예전 서버 호환. 🐛 2026-12-02 이전 서버는 Jackson 이 `is` 를 떼서 "restorable" 키로
 *   보냈고, 이 DTO 가 "isRestorable" 만 받아 해석에 실패하면 30일 지나지 않은 계정에도
 *   "새로운 계정으로 시작하기"가 떴다. 두 키를 모두 받는다.
 * - [restorableUntil]: ISO-8601. 새 서버는 오프셋을 붙이고(…+09:00), 예전 서버는 붙이지 않는다.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class WithdrawnAccountResponse(
    @SerialName("message") val message: String = "",
    @SerialName("isRestorable") @JsonNames("isRestorable", "restorable") val isRestorable: Boolean = false,
    @SerialName("restorableUntil") val restorableUntil: String? = null,
    @SerialName("status") val status: String? = null,
)
