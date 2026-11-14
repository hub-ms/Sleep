package com.soundsleeper.app.data.remote.api

import com.soundsleeper.app.data.remote.dto.response.VersionResponse
import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.request.*
import io.ktor.http.*

class VersionApi(
    private val httpClient: HttpClient,
    private val baseUrl: String // 배포 시 실제 AWS/실서버 주소가 주입됩니다.
) {
    suspend fun getLatestVersion(): VersionResponse {
        return httpClient.get("$baseUrl/api/v1/version/latest") {
            contentType(ContentType.Application.Json)
        }.body()
    }
}
