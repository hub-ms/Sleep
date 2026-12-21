package com.somniwave.app.data.remote.api

import com.somniwave.app.data.remote.dto.request.SleepSessionPage
import com.somniwave.app.data.remote.dto.request.SleepSessionRequest
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess

/** 수면 기록 백업·삭제 API 클라이언트. */
class SleepSessionApi(
    private val client: HttpClient,
) {
    /** `POST /sleep/session` — 완성된 리포트를 서버에 백업한다(같은 세션은 더 최신일 때만 덮어쓴다). */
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

    /** `GET /sleep/sessions` — 서버에 백업된 세션을 한 페이지씩 읽는다(기록 복원). */
    suspend fun fetchSessions(page: Int, size: Int = PAGE_SIZE): Result<SleepSessionPage> = runCatching {
        val response = client.get("/sleep/sessions") {
            parameter("page", page)
            parameter("size", size)
        }
        if (!response.status.isSuccess()) {
            throw ApiHttpException(response.status.value, "세션 목록 조회 실패 (${response.status.value})")
        }
        response.body<SleepSessionPage>()
    }

    /**
     * 서버에 백업된 세션 하나를 지운다(`DELETE /api/sleep-session/{id}`).
     * 서버는 본인 세션만 지우며, 서버에 없는 세션이어도 204로 응답한다.
     */
    suspend fun deleteSession(sessionId: String): Result<Unit> = runCatching {
        val response = client.delete("api/sleep-session/$sessionId")
        if (!response.status.isSuccess()) {
            throw IllegalStateException(
                "세션 삭제 실패 (${response.status.value}) : ${
                    response.bodyAsText()
                }"
            )
        }
    }

    /** "데이터 초기화" — 로그인은 유지한 채 서버에 저장된 이 계정의 수면 기록을 전부 지운다. */
    suspend fun deleteAllSessions(): Result<Unit> = runCatching {
        val response = client.delete("api/sleep-session/reset")
        if (!response.status.isSuccess()) {
            val body = response.bodyAsText()
            throw ApiHttpException(
                response.status.value,
                "데이터 초기화 실패 (${response.status.value}) : $body",
                code = reviewerReadOnlyCodeOrNull(response.status.value, body),
            )
        }
    }

    companion object {
        const val PAGE_SIZE = 50
    }
}
