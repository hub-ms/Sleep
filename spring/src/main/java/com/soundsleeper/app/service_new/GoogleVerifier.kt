package com.soundsleeper.app.service_new

import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.json.gson.GsonFactory
import com.soundsleeper.app.config.GoogleOAuthProperties
import com.soundsleeper.app.dto_new.SocialLoginInfo
import com.soundsleeper.app.enum_.AuthProvider
import org.springframework.stereotype.Component

// 예전에는 Google이 프로덕션 사용을 권장하지 않는 레거시 tokeninfo 엔드포인트를 매 로그인마다
// 호출했다(별도 레이트리밋, SLA 없음). RtdnPushVerifier가 이미 쓰는 방식과 같게,
// Google의 공개키로 로컬에서 서명을 검증한다 — 네트워크 호출이 없어 더 빠르고 안정적이다.
@Component
class GoogleVerifier(
    private val props: GoogleOAuthProperties,
) : SocialVerifier {

    private val verifier: GoogleIdTokenVerifier by lazy {
        GoogleIdTokenVerifier.Builder(NetHttpTransport(), GsonFactory.getDefaultInstance())
            .setAudience(listOf(props.clientId))
            .build()
    }

    override fun verify(accessToken: String): SocialLoginInfo {
        val idToken = runCatching { verifier.verify(accessToken) }
            .getOrElse { throw IllegalArgumentException("Google token verify failure: ${it.message}", it) }
            ?: throw IllegalArgumentException("Google token verify failure")

        val payload = idToken.payload
        if (payload.emailVerified != true) {
            throw IllegalArgumentException("Google email required")
        }

        return SocialLoginInfo(
            email = payload.email,
            nickname = payload["name"] as? String ?: "GoogleUser",
            socialId = payload.subject,
            provider = AuthProvider.GOOGLE
        )
    }
}
