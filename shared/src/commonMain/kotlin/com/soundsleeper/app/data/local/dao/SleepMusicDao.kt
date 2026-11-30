package com.soundsleeper.app.data.local.dao

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.soundsleeper.app.data.local.SleepMusicEntity
import com.soundsleeper.app.data.local.generated.SleepDatabase
import com.soundsleeper.app.enum_.MusicCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow

/** 수면 음악 카탈로그 테이블 DAO. */
class SleepMusicDao(db: SleepDatabase) {

    private val queries = db.sleepMusicEntityQueries

    /** 전체 곡(변경 시 다시 흐른다). */
    fun getAllMusicFlow(): Flow<List<SleepMusicEntity>> =
        queries.getAllMusic().asFlow().mapToList(Dispatchers.IO)

    /** 카테고리별 곡. */
    fun getMusicByCategoryFlow(category: MusicCategory): Flow<List<SleepMusicEntity>> =
        queries.getMusicByCategory(category).asFlow().mapToList(Dispatchers.IO)

    /** 즐겨찾기한 곡. */
    fun getFavoriteMusicFlow(): Flow<List<SleepMusicEntity>> =
        queries.getFavoriteMusic().asFlow().mapToList(Dispatchers.IO)
    /** 즐겨찾기 여부를 뒤집는다. */
    fun toggleFavorite(musicName: String) {
        queries.toggleFavorite(musicName)
    }
    /** 음원 이름으로 한 곡을 찾는다. */
    fun getMusicByName(musicName: String): SleepMusicEntity? {
        return queries.getMusicByName(musicName)
            .executeAsOneOrNull()
    }
}