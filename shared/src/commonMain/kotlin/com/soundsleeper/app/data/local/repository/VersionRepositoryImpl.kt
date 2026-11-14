package com.soundsleeper.app.data.local.repository

import com.soundsleeper.app.data.remote.api.VersionApi
import com.soundsleeper.app.domain.repository.VersionRepository

class VersionRepositoryImpl(
    private val versionApi: VersionApi
) : VersionRepository {
    override suspend fun getLatestVersion(): String? {
        return try {
            val response = versionApi.getLatestVersion()
            response.version // 예: "1.2.0"
        } catch (_: Exception) {
            null // 네트워크 에러 발생 시 서브 방어선으로 null 반환
        }
    }
}