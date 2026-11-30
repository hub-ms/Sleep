package com.soundsleeper.app.domain.model

import kotlinx.serialization.Serializable

/** 약관 문서 한 편. */
@Serializable
data class LegalDocument(
    val type: String,
    val version: String,
    val effectiveDate: String,
    val updatedDate: String,
    val footerNote: String,
    val sections: List<LegalSection>,
    /** 첫 조항 앞의 머리말 문단(개인정보처리방침의 "회사는 … 수립·공개합니다"). 없으면 비어 있다. */
    val intro: List<String> = emptyList(),
)
