package com.soundsleeper.app.dto_new.response

import java.time.LocalDateTime

/** 탈퇴 처리된 계정으로 로그인했을 때(410)의 본문. 유예 기간 안이면 복구할 수 있다. */
data class WithdrawnAccountResponse(
    val message: String,
    val isRestorable: Boolean,
    val restorableUntil: LocalDateTime?,
)
