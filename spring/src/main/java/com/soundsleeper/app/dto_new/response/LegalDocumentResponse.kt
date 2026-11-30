package com.soundsleeper.app.dto_new.response

/** 약관 문서 한 편(제목, 시행일, 조항 목록). */
data class LegalDocumentResponse(
    val type: String,
    val version: String,
    val effectiveDate: String,
    val updatedDate: String,
    val footerNote: String,
    val sections: List<LegalSectionResponse>,
    /** 첫 조항 앞의 머리말 문단. */
    val intro: List<String> = emptyList(),
)