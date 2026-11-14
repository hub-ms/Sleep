package com.soundsleeper.app.data.remote.dto.response

import kotlinx.serialization.Serializable

@Serializable
data class ProgressResponse(
    val totalStars: Int,
    val streakDays: Int,
    val markedDates: List<String>,
)
