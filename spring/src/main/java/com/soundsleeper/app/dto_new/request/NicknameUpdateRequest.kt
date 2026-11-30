package com.soundsleeper.app.dto_new.request

/** `PATCH /user/nickname` 요청 본문. 앞뒤 공백은 서버가 지운 뒤 검증한다. */
data class NicknameUpdateRequest(
    val nickname: String = "",
)
