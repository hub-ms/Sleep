package com.soundsleeper.app.domain.model

import com.soundsleeper.app.enum_.AuthProvider

/** 앱의 로그인 상태. */
sealed class AuthStatus {
    /** 상태를 아직 확인하는 중. */
    object Loading: AuthStatus()
    /** 로그인하지 않았거나 세션이 끝났다(게스트로 동작). */
    object NotLoggedIn: AuthStatus()

    /** 로그인돼 있고 access 토큰이 있다. */
    data class LoggedIn(
        val user: User,
        val provider: AuthProvider,
        val accessToken: String
    ): AuthStatus()
    /** 사용자 정보는 있지만 refresh 토큰이 만료돼 다시 로그인해야 한다. */
    data class TokenExpired(
        val user: User,
        val provider: AuthProvider
    ) : AuthStatus()
}