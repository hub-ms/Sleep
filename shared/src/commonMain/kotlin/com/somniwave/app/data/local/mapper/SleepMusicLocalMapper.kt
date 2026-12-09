package com.somniwave.app.data.local.mapper

import com.somniwave.app.data.local.SleepMusicEntity
import com.somniwave.app.domain.model.SeedMusic

/** DB 행을 도메인 곡으로 바꾼다. */
fun SleepMusicEntity.toSleepMusicDomain(): SeedMusic {
    return SeedMusic(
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
fun List<SleepMusicEntity>.toSleepMusicDomainList(): List<SeedMusic> {
    return this.map { entity ->
        SeedMusic(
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
