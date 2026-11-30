package com.soundsleeper.app.domain.repository

/** 스토어 최신 버전 조회 저장소. */
interface VersionRepository {
    /** 서버가 알려 주는 최신 버전 문자열. 실패하면 null(최신으로 간주). */
    suspend fun getLatestVersion(): String?
}