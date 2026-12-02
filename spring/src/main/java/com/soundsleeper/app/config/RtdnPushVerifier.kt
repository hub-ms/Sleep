package com.soundsleeper.app.config

import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.json.gson.GsonFactory
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

// Google Cloud Pub/Sub 푸시 구독이 웹훅 요청에 첨부하는 OIDC 토큰을 검증한다.
// 서명(RS256), audience(웹훅 URL), 만료 여부를 Google의 공개키로 검증하며,
// 토큰 발급자(email)가 우리가 설정한 Pub/Sub 푸시 서비스 계정과 일치하는지도 함께 확인한다.
@Component
class RtdnPushVerifier(
    private val props: GooglePlayProperties,
) {
    private val log = LoggerFactory.getLogger(RtdnPushVerifier::class.java)

    private val allowedEmail: String? = props.rtdnAllowedServiceAccountEmail?.trim()?.takeIf { it.isNotEmpty() }

    // audience 와 발신 계정 둘 다 있어야 켠다. audience 는 토큰을 요청하는 쪽이 마음대로 정할 수
    // 있어서, 발신 계정 검사가 없으면 아무 GCP 계정이나 우리 URL 로 발급받은 토큰이 통과한다.
    private val verifier: GoogleIdTokenVerifier? by lazy {
        val audience = props.rtdnAudience?.trim()?.takeIf { it.isNotEmpty() } ?: return@lazy null
        if (allowedEmail == null) return@lazy null
        GoogleIdTokenVerifier.Builder(NetHttpTransport(), GsonFactory.getDefaultInstance())
            .setAudience(listOf(audience))
            .build()
    }

    /**
     * Pub/Sub 푸시의 OIDC 토큰을 검증한다. audience·발신 계정 미설정, 토큰 없음,
     * 서명·audience·만료 실패, 발신 계정 불일치·미검증이면 false.
     */
    fun verify(authorizationHeader: String?): Boolean {
        val currentVerifier = verifier ?: run {
            log.warn("app.google-play.rtdn-audience / rtdn-allowed-service-account-email 이 설정되어 있지 않아 RTDN 요청을 거부합니다.")
            return false
        }
        val token = authorizationHeader?.trim()?.removePrefix("Bearer ")?.trim()
        if (token.isNullOrEmpty()) return false

        val idToken = runCatching { currentVerifier.verify(token) }
            .onFailure { log.error("RTDN OIDC 토큰 검증 중 예외: ${it.message}", it) }
            .getOrNull() ?: return false

        val payload = idToken.payload
        if (payload.emailVerified != true || !payload.email.equals(allowedEmail, ignoreCase = true)) {
            log.warn("RTDN 토큰 발급자 불일치: expected=$allowedEmail actual=${payload.email} verified=${payload.emailVerified}")
            return false
        }
        return true
    }
}
