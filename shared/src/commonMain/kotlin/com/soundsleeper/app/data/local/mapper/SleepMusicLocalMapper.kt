package com.soundsleeper.app.data.local.mapper

import com.soundsleeper.app.data.local.SleepMusicEntity
import com.soundsleeper.app.domain.model.SleepMusic

/** DB 행을 도메인 곡으로 바꾼다. */
fun SleepMusicEntity.toSleepMusicDomain(): SleepMusic {
    return SleepMusic(
        musicName = musicName,
        title = title,
        category = category,
        imageName = imageName,
        duration = duration,
        volume = volume,

        isFavorite = isFavorite,
        isPremium = isPremium
    )
}
/** DB 행 목록을 도메인 곡 목록으로 바꾼다. */
fun List<SleepMusicEntity>.toSleepMusicDomainList(): List<SleepMusic> {
    return this.map { entity ->
        SleepMusic(
            musicName = entity.musicName,
            title = entity.title,
            category = entity.category,
            imageName = entity.imageName,
            duration = entity.duration,
            volume = entity.volume,
            isFavorite = entity.isFavorite,
            isPremium = entity.isPremium
        )
    }
}
