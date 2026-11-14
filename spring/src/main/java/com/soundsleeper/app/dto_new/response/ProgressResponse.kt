package com.soundsleeper.app.dto_new.response

data class ProgressResponse(
    val totalStars: Int,
    val streakDays: Int,
    /** 최근 측정 기록이 있는 날짜(yyyy-MM-dd), 캘린더 표시용. 최대 120개. */
    val markedDates: List<String>,
)
