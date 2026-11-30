package com.soundsleeper.app.data.remote.api

import com.soundsleeper.app.domain.model.LegalDocument
import com.soundsleeper.app.enum_.LegalType
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.get

/** 약관 문서 API 클라이언트(`GET /legal/{type}`). */
class LegalApi(private val client: HttpClient) {
    /** 서버의 최신 약관 문서. 실패하면 예외를 던진다(저장소가 캐시·번들로 폴백). */
    suspend fun getDocument(type: LegalType): LegalDocument =
        client.get("legal/${type.path}") {
            expectSuccess = true // 4xx/5xx면 예외를 던져 폴백으로 넘어가게 한다
        }.body()
}