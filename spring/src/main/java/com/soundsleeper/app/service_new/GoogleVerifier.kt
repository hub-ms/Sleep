package com.soundsleeper.app.service_new

import com.soundsleeper.app.dto_new.SocialLoginInfo
import com.soundsleeper.app.enum_.AuthProvider
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClientException
import org.springframework.web.client.RestTemplate

@Component
class GoogleVerifier : SocialVerifier {
    private val log = LoggerFactory.getLogger(javaClass)
    private val restTemplate = RestTemplate()

    private data class GoogleTokenInfo(
        val sub: String,
        val email: String,
        val email_verified: String? = null,
        val name: String? = null,
        val picture: String? = null,
    )
    override fun verify(accessToken: String): SocialLoginInfo {
        val response = try {
            restTemplate.getForObject(
                "https://oauth2.googleapis.com/tokeninfo?id_token=$accessToken",
                GoogleTokenInfo::class.java
            ) ?: throw IllegalArgumentException("Google token verify failure")
        } catch (e: RestClientException) {
            throw IllegalArgumentException("Google token verify failure: ${e.message}", e)
        }

        log.debug("Google token verify result: {}", response)
        log.debug("email_verified: ${response.email_verified}")
        val isVerified = response.email_verified.toBoolean()

        if (!isVerified) {
            throw IllegalArgumentException("Google email required")
        }

        return SocialLoginInfo(
            email = response.email,
            nickname = response.name ?: "GoogleUser",
            socialId = response.sub,
            provider = AuthProvider.GOOGLE
        )
    }
}