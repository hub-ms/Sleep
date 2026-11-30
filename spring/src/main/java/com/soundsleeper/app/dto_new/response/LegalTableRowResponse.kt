package com.soundsleeper.app.dto_new.response

/** 약관 조항 안의 표 한 줄(항목명과 값). */
data class LegalTableRowResponse(
    val label: String,
    val value: String,
    val note: String? = null,
)