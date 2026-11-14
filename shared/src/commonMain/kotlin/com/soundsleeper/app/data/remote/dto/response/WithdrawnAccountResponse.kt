package com.soundsleeper.app.data.remote.dto.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 탈퇴한 계정으로 로그인 시도 시 서버가 내려주는 본문(410 Gone).
 *
 * [message]는 사람이 읽을 서버 문구이지만 로케일 전환이 안 되므로 화면에 그대로 쓰지 않는다 —
 * [isRestorable]/[restorableUntil]만 가져다 앱이 직접 현지화된 문구를 구성한다.
 */
@Serializable
data class WithdrawnAccountResponse(
    @SerialName("message") val message: String,
    @SerialName("isRestorable") val isRestorable: Boolean,
    @SerialName("restorableUntil") val restorableUntil: String? = null,
)
