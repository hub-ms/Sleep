package com.soundsleeper.app.domain.repository

import kotlinx.coroutines.flow.Flow

/** 로그인 토큰 저장소. 값은 SecureStorage로 암호화해 설정 저장소에 둔다. */
interface TokenRepository {
    /** access 토큰(복호화한 값). 자주 읽으므로 메모리에 캐시한다. */
    suspend fun getAccessToken(): String?
    /** access 토큰이 바뀔 때마다 흘려보낸다(로그인 상태 계산용). */
    fun observeAccessToken(): Flow<String?>
    /** access 토큰과 메모리 캐시를 지운다. */
    suspend fun clearAccessToken()
    /** access 토큰을 암호화해 저장한다. */
    suspend fun saveAccessToken(token: String)


    /** refresh 토큰(복호화한 값). */
    suspend fun getRefreshToken(): String?
    /** refresh 토큰을 지운다. */
    suspend fun clearRefreshToken()
    /** refresh 토큰을 암호화해 저장한다. */
    suspend fun saveRefreshToken(token: String)

    /** 만료되지 않은 refresh 토큰이 있는지를 흘려보낸다. */
    fun isLoggedIn(): Flow<Boolean>
    /** access 토큰이 있고 아직 만료되지 않았는지(30초 여유). */
    suspend fun isAccessTokenValid(): Boolean
    /** refresh 토큰이 있고 아직 만료되지 않았는지. */
    suspend fun isRefreshTokenAvailable(): Boolean
    /** 두 토큰 중 하나라도 쓸 수 있으면 세션이 살아 있다. */
    suspend fun isSessionAlive(): Boolean
}

