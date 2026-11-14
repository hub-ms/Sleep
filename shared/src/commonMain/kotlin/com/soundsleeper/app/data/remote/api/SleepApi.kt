package com.soundsleeper.app.data.remote.api

import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess

class SleepApi(
    private val client: HttpClient,
) {
    suspend fun deleteSession(sessionId: Long): Result<Unit> = runCatching {
        val response = client.delete("api/sleep-session/$sessionId")
        if (!response.status.isSuccess()) {
            throw IllegalStateException("세션 삭제 실패 (${response.status.value}): ${response.bodyAsText()}")
        }
    }

    suspend fun resetMySessions(): Result<Unit> = runCatching {
        val response = client.delete("api/sleep-session/reset")
        if (!response.status.isSuccess()) {
            throw IllegalStateException("데이터 초기화 실패 (${response.status.value}): ${response.bodyAsText()}")
        }
    }
}
