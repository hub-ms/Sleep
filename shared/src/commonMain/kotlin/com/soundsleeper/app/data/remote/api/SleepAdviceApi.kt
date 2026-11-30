package com.soundsleeper.app.data.remote.api

import com.soundsleeper.app.data.remote.dto.response.SleepBriefingResponse
import io.ktor.client.request.get
import io.github.aakira.napier.Napier
import io.ktor.client.HttpClient
import io.ktor.client.call.body

/**
 * 위젯 브리핑(`GET /api/sleep-advice/briefing`) API.
 * 리포트 조언은 기기 규칙 문구만 쓰므로 `POST /api/sleep-advice`(LLM)는 앱에서 호출하지 않는다.
 */
class SleepAdviceApi(
    private val client: HttpClient
) {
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
