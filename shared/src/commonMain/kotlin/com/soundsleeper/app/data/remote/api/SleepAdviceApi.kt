package com.soundsleeper.app.data.remote.api

import com.soundsleeper.app.data.remote.dto.request.SleepAdviceRequest
import com.soundsleeper.app.data.remote.dto.response.SleepAdviceResponse
import com.soundsleeper.app.data.remote.dto.response.SleepBriefingResponse
import io.ktor.client.request.get
import io.github.aakira.napier.Napier
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType

/** 수면 조언(`POST /api/sleep-advice`)과 위젯 브리핑(`GET /api/sleep-advice/briefing`) API. */
class SleepAdviceApi(
    private val client: HttpClient
) {
    /** 판정 결과로 LLM 조언을 요청한다. */
    suspend fun generateAdvice(request: SleepAdviceRequest): Result<SleepAdviceResponse> = runCatching {
        val response = client.post("api/sleep-advice") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        if (response.status.value >= 400) {
            val errorBody = response.bodyAsText()
            Napier.e("generateAdvice API 에러 - Status: ${response.status}, Body: $errorBody")
            throw Exception("Generate advice failed: ${response.status} - $errorBody")
        }
        response.body<SleepAdviceResponse>()
    }.onFailure { Napier.e("generateAdvice 예외: ${it.message}", it) }

    /**
     * 가장 최근 수면 기록의 한 줄 요약을 받는다(프리미엄 전용, 무료 사용자는 403으로 실패).
     */
    suspend fun getBriefing(): Result<SleepBriefingResponse> = runCatching {
        val response = client.get("api/sleep-advice/briefing")
        if (response.status.value >= 400) {
            throw Exception("Get briefing failed: ${response.status}")
        }
        response.body<SleepBriefingResponse>()
    }.onFailure { Napier.d("getBriefing 실패: ${it.message}") }
}
