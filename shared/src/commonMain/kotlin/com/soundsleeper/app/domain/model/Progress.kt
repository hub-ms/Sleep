package com.soundsleeper.app.domain.model

import kotlinx.datetime.LocalDate

/** 서버가 내려준 별/스트릭 — ProgressRepository 가 DTO를 이 도메인 모델로 옮긴다. */
data class Progress(
    val totalStars: Int,
    val streakDays: Int,
    val markedDates: Set<LocalDate>,
)
