package com.soundsleeper.app.data.auth

import com.soundsleeper.app.data.local.UserEntity
import com.soundsleeper.app.data.local.mapper.toUserDomain
import com.soundsleeper.app.domain.model.AuthStatus
import com.soundsleeper.app.enum_.AuthProvider

/** 캐시된 사용자·로그인 수단·토큰 상태로 [AuthStatus]를 정하는 순수 판정기. */
class AuthStatusResolver {
    /** 사용자나 로그인 수단이 없으면 NotLoggedIn, refresh 토큰이 없으면 TokenExpired, access 토큰이 있으면 LoggedIn. */
    fun resolve(
        userEntity: UserEntity?,
        provider: AuthProvider?,
        accessToken: String,
        hasRefreshToken: Boolean,
        isAccessTokenValid: Boolean,
    ): AuthStatus = when {
        userEntity == null || provider == null -> {
            AuthStatus.NotLoggedIn
        }
        !hasRefreshToken ->
            AuthStatus.TokenExpired(
                user = userEntity.toUserDomain(),
                provider = provider
            )
        accessToken.isNotEmpty() || isAccessTokenValid -> {
            AuthStatus.LoggedIn(
                user = userEntity.toUserDomain(),
                provider = provider,
                accessToken = accessToken
            )
        }
        else -> {
            AuthStatus.NotLoggedIn
        }
    }
}