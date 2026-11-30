package com.soundsleeper.app.data.remote.legal

import com.soundsleeper.app.domain.model.LegalDocument
import com.soundsleeper.app.enum_.LegalType
import io.ktor.client.HttpClient
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText

/**
 * GitHub Pages 에 배포된 약관·방침 원문을 받아 [LegalHtmlParser] 로 읽는다.
 *
 * [client] 는 **인증 플러그인이 없는** 전용 클라이언트여야 한다. 앱 공용 클라이언트는 bearer 토큰을
 * 붙이므로, 그대로 쓰면 외부 도메인(GitHub Pages)에 로그인 토큰이 실려 나간다.
 */
class LegalPagesApi(
    private val client: HttpClient,
    private val baseUrl: String = DEFAULT_BASE_URL,
) {
    /** 최신 원문. 실패(네트워크·4xx/5xx·구조 변경)하면 예외 — 저장소가 다른 출처로 물러난다. */
    suspend fun getDocument(type: LegalType): LegalDocument {
        val html = client.get("${baseUrl.trimEnd('/')}/${type.path}/") {
            expectSuccess = true
        }.bodyAsText()
        return LegalHtmlParser.parse(type, html)
    }

    companion object {
        /** soundsleeper.github.io 는 이 주소로 리디렉트된다(사용자 지정 도메인). */
        const val DEFAULT_BASE_URL = "https://somniwave-official.com"
    }
}
