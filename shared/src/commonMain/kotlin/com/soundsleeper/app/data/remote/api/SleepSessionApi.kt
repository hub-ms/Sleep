package com.soundsleeper.app.data.remote.api

import com.soundsleeper.app.data.remote.dto.request.SleepSessionRequest
import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess

class SleepSessionApi(
    private val client: HttpClient,
) {
    suspend fun saveSession(
        request: SleepSessionRequest
    ): Result<Unit> = runCatching {
        val response = client.post("/sleep/session") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        if (!response.status.isSuccess()) {
            throw IllegalStateException(
                "세션 저장 실패 (${response.status.value}) : ${
                    response.bodyAsText()
                }"
            )
        }
    }

    /** "데이터 초기화" — 로그인은 유지한 채 서버에 저장된 이 계정의 수면 기록을 전부 지운다. */
    suspend fun deleteAllSessions(): Result<Unit> = runCatching {
        val response = client.delete("api/sleep-session/reset")
        if (!response.status.isSuccess()) {
            throw IllegalStateException(
                "데이터 초기화 실패 (${response.status.value}) : ${
                    response.bodyAsText()
                }"
            )
        }
    }
}