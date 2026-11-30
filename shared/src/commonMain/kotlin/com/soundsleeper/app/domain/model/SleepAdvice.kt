package com.soundsleeper.app.domain.model

/** 리포트에 보여줄 조언 문구. [isFromServer]가 false면 기기 규칙 문구다. */
data class SleepAdvice(
    val text: String,
    val isFromServer: Boolean,
)