package com.somniwave.app.domain.model

import com.somniwave.app.enum_.MusicCategory

/**
 * 수면 음악 한 곡(음원 이름, 카테고리, 프리미엄·즐겨찾기 여부, 표시 정보).
 * 시드 카탈로그([com.somniwave.app.DatabaseHolder])와 화면이 같이 쓴다.
 * 기본값은 시드가 DB에 처음 넣는 값과 같다.
 */
data class SeedMusic(
    val musicName: String,
    val category: MusicCategory,
    val isPremium: Boolean = false,
    val title: String = "",
    val imageName: String = musicName,
    val duration: Long = 1800L,
    val volume: Float = 0.7f,
    val isFavorite: Boolean = false,
)
