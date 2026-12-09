package com.somniwave.app.service_new

import com.somniwave.app.config.ReviewerProperties
import com.somniwave.app.exception.ReviewerLoginException
import org.slf4j.LoggerFactory
import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClientException
import org.springframework.web.client.RestTemplate

/** Firebase Authentication 이 확인해 준 계정. */
data class FirebaseAccount(val localId: String, val email: String)

/**
 * Firebase Authentication(Identity Toolkit REST `accounts:signInWithPassword`)으로 이메일·비밀번호를 확인한다.
 *
 * 앱에 Firebase Auth SDK 를 넣지 않고 서버가 대신 확인한다. 비밀번호는 이 서버에 저장되지 않는다.
 * 틀린 비밀번호(`INVALID_LOGIN_CREDENTIALS`)와 사용 중지된 계정(`USER_DISABLED`)을 포함해
 * 어떤 실패든 [ReviewerLoginException.Failed] 하나로 돌려준다.
 */
@Component
class FirebasePasswordVerifier(
    private val reviewerProperties: ReviewerProperties,
) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val restTemplate = RestTemplate()

    fun verify(email: String, password: String): FirebaseAccount {
        val headers = HttpHeaders().apply { contentType = MediaType.APPLICATION_JSON }
        val body = mapOf("email" to email, "password" to password, "returnSecureToken" to false)
        val response = try {
            restTemplate.postForObject(
                "$ENDPOINT?key={key}",
                HttpEntity(body, headers),
                Map::class.java,
                mapOf("key" to reviewerProperties.firebaseWebApiKey),
            )
        } catch (e: RestClientException) {
            // 응답 본문에 비밀번호는 없지만 이메일은 있을 수 있어 메시지는 남기지 않는다.
            log.warn("[REVIEWER] Firebase 확인 실패: {}", e::class.simpleName)
            throw ReviewerLoginException.Failed()
        } ?: throw ReviewerLoginException.Failed()

        val localId = response["localId"] as? String
        val verifiedEmail = response["email"] as? String
        if (localId.isNullOrBlank() || verifiedEmail.isNullOrBlank()) throw ReviewerLoginException.Failed()
        return FirebaseAccount(localId = localId, email = verifiedEmail)
    }

    private companion object {
        const val ENDPOINT = "https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword"
    }
}
