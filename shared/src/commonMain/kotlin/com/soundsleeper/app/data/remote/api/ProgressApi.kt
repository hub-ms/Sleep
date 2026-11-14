package com.soundsleeper.app.data.remote.api

import com.soundsleeper.app.data.remote.dto.response.ProgressResponse
import io.github.aakira.napier.Napier
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.datetime.LocalDate

class ProgressApi(
    private val client: HttpClient,
) {
    suspend fun getProgress(localDate: LocalDate, zoneId: String): Result<ProgressResponse> = runCatching {
        val response = client.get("api/progress") {
            url {
                parameters.append("localDate", localDate.toString())
                parameters.append("zoneId", zoneId)
            }
        }
        if (response.status.value >= 400) {
            val errorBody = response.bodyAsText()
            Napier.e("getProgress API 에러 - Status: ${response.status}, Body: $errorBody")
            throw Exception("Get progress failed: ${response.status} - $errorBody")
        }
        response.body<ProgressResponse>()
    }.onFailure { Napier.e("getProgress 예외: ${it.message}", it) }
}
