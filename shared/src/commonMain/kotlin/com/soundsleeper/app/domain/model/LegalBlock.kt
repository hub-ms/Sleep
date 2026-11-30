package com.soundsleeper.app.domain.model

import kotlinx.serialization.Serializable

/**
 * 조항 본문의 블록 하나 — 문단 하나, 목록 하나, 표 하나 중 하나만 채운다.
 *
 * 원문(GitHub Pages HTML)은 "① 문단 → 목록 → ② 문단"처럼 섞여 있어, 문단·목록·표를 따로 모아
 * 두는 [LegalSection.paragraphs]/[LegalSection.bullets]/[LegalSection.tableRows] 만으로는 순서가
 * 흐트러진다. [LegalSection.blocks] 가 있으면 화면은 이 순서대로 그린다.
 * (sealed 계층 대신 평평한 클래스로 둔다 — `:spring` 이 Jackson 으로 같은 타입을 쓴다.)
 */
@Serializable
data class LegalBlock(
    val paragraph: String? = null,
    val bullets: List<String> = emptyList(),
    val tableRows: List<LegalTableRow> = emptyList(),
)
