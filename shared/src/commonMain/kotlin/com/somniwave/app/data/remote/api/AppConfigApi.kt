package com.somniwave.app.data.remote.api

import com.somniwave.app.data.remote.dto.response.AppConfigResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException

/** 앱 원격 설정 조회(`GET /api/v1/app-config`, 인증 불필요). */
class AppConfigApi(
    private val httpClient: HttpClient,
) {
    /** 심사관 로그인 팝업을 열지. 서버가 답하지 않거나 실패하면 false(닫힌 쪽)로 본다. */
    suspend fun isReviewerLoginEnabled(): Boolean = try {
        val response = httpClient.get("api/v1/app-config")
        response.status.isSuccess() && response.body<AppConfigResponse>().enableReviewerLogin
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }
}
