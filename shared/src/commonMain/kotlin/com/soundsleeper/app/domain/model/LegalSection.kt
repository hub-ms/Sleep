package com.soundsleeper.app.domain.model

import kotlinx.serialization.Serializable

/** 약관 조항 하나. */
@Serializable
data class LegalSection(
    val number: Int,
    val heading: String,
    val paragraphs: List<String> = emptyList(),
    val bullets: List<String> = emptyList(),
    val tableRows: List<LegalTableRow> = emptyList(),
    val callout: String? = null,
    /** 원문 순서를 지킨 본문 블록. 비어 있으면(번들 JSON 등) 위의 평평한 필드로 그린다. */
    val blocks: List<LegalBlock> = emptyList(),
)