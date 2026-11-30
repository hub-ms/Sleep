package com.soundsleeper.app.domain.repository

import com.soundsleeper.app.domain.model.SleepMusic
import com.soundsleeper.app.enum_.MusicCategory
import kotlinx.coroutines.flow.Flow

/** 수면 음악 카탈로그(로컬 DB)와 즐겨찾기 저장소. */
interface SleepMusicRepository {
    /** 전체 카탈로그. 즐겨찾기를 바꾸면 다시 흘려보낸다. */
    fun getAllMusic(): Flow<List<SleepMusic>>

    /** 음원 이름(파일 키)으로 한 곡을 찾는다. */
    suspend fun getMusicByMusicName(musicName: String): SleepMusic?
    /** 카테고리별 곡 목록. */
    fun getMusicByCategory(category: MusicCategory): Flow<List<SleepMusic>>

    /** 즐겨찾기한 곡 목록. */
    fun getFavoriteMusic(): Flow<List<SleepMusic>>

    /** 즐겨찾기를 켜거나 끈다. */
    suspend fun toggleFavorite(musicName: String)
}
