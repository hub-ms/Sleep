package com.soundsleeper.app.dto_new.response

/** 약관의 조항 하나(번호, 제목, 본문, 선택적 표). */
data class LegalSectionResponse(
    val number: Int,
    val heading: String,
    val paragraphs: List<String> = emptyList(),
    val bullets: List<String> = emptyList(),
    val tableRows: List<LegalTableRowResponse> = emptyList(),
    val callout: String? = null,
    /** 원문 순서를 지킨 본문 블록(문단·목록·표). 앱의 LegalBlock 과 같은 모양. */
    val blocks: List<LegalBlockResponse> = emptyList(),
)

/** 조항 본문 블록 하나 — 문단, 목록, 표 중 하나만 채운다. */
data class LegalBlockResponse(
    val paragraph: String? = null,
    val bullets: List<String> = emptyList(),
    val tableRows: List<LegalTableRowResponse> = emptyList(),
)
