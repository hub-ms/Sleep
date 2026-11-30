package com.soundsleeper.app.data.auth

import com.russhwolf.settings.ObservableSettings
import com.soundsleeper.app.domain.repository.TokenRepository
import com.soundsleeper.app.util.PreferencesKeys

/** 로그인 세션(토큰 두 개와 로그인 수단 기록)을 한꺼번에 저장·삭제한다. */
class SessionManager(
    private val tokenRepository: TokenRepository,
    private val settings: ObservableSettings
) {
    /** access·refresh 토큰과 저장된 로그인 수단을 지운다(로그아웃·탈퇴). */
    suspend fun clearSession() {
        tokenRepository.clearAccessToken()
        tokenRepository.clearRefreshToken()
        settings.remove(PreferencesKeys.Auth.SOCIAL_PROVIDER)
    }
    /** 로그인·토큰 재발급 후 두 토큰을 저장한다. */
    suspend fun saveTokens(
        accessToken: String,
        refreshToken: String
    ) {
        tokenRepository.saveAccessToken(accessToken)
        tokenRepository.saveRefreshToken(refreshToken)
    }
}