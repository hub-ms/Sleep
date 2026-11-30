package com.soundsleeper.app.data.remote.api

import com.soundsleeper.app.data.remote.dto.response.VersionResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.http.isSuccess

/**
 * 스토어에 올라간 최신 앱 버전 조회 API(`GET /api/v1/version/latest`, 인증 불필요).
 *
 * 🐛 예전에는 생성자로 받은 baseUrl 을 앞에 붙여 `"$baseUrl/api/..."` 로 불렀다. baseUrl 은 빌드
 * 스크립트가 항상 `/` 로 끝나게 만들어 두므로 실제 주소가 `https://host//api/...` 가 되었고,
 * Spring Security 의 StrictHttpFirewall 이 `//` 가 든 요청을 거부해 버전 확인이 늘 실패했다.
 * HttpClient 의 defaultRequest 가 이미 기준 주소를 붙이므로 상대 경로만 쓴다.
 */
class VersionApi(
    private val httpClient: HttpClient,
) {
    /** 최신 버전 정보. 2xx가 아니면 예외를 던진다(호출부가 null 로 처리). */
    suspend fun getLatestVersion(): VersionResponse {
        val response = httpClient.get("api/v1/version/latest")
        check(response.status.isSuccess()) { "버전 조회 실패: ${response.status}" }
        return response.body()
    }
}
