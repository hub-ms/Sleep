package com.soundsleeper.app.data.remote.mapper

import com.soundsleeper.app.data.remote.dto.response.ProgressResponse
import com.soundsleeper.app.domain.model.Progress
import kotlinx.datetime.LocalDate

fun ProgressResponse.toDomain() = Progress(
    totalStars = totalStars,
    streakDays = streakDays,
    markedDates = markedDates.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.toSet(),
)