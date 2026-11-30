package com.soundsleeper.app.domain.model

import com.soundsleeper.app.enum_.MusicCategory

/** 수면 음악 한 곡(음원 이름, 카테고리, 길이, 음량, 즐겨찾기·프리미엄 여부). */
data class SleepMusic(
    val musicName: String,
    val title: String,
    val category: MusicCategory,
    val imageName: String,
    val duration: Long,
    val volume: Float,

    val isFavorite: Boolean = false,
    val isPremium: Boolean
)

