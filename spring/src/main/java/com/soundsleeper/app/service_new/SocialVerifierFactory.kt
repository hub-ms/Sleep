package com.soundsleeper.app.service_new

import com.soundsleeper.app.enum_.AuthProvider
import org.springframework.stereotype.Component

/** provider에 맞는 [SocialVerifier]를 고른다. */
@Component
class SocialVerifierFactory(
    private val googleVerifier: GoogleVerifier,
    private val kakaoVerifier: KakaoVerifier,
) {
    /** provider에 맞는 검증기. */
    fun get(provider: AuthProvider): SocialVerifier {
        return when (provider) {
            AuthProvider.GOOGLE -> googleVerifier
            AuthProvider.KAKAO -> kakaoVerifier
        }
    }
}