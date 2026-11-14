package com.soundsleeper.app.data.auth

import com.soundsleeper.app.data.local.UserEntity
import com.soundsleeper.app.domain.model.AuthStatus
import com.soundsleeper.app.enum_.AuthProvider
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.test.assertEquals

/**
 * 앱을 켤 때마다 "이 사람을 로그인 상태로 볼 것인가"를 정하는 자리.
 *
 * 잘못 판정하면 멀쩡한 사용자를 로그아웃시키거나, 반대로 만료된 세션으로 홈에 들여보내
 * 모든 API 가 401 로 깨진다.
 */
class AuthStatusResolverTest {

    private val resolver = AuthStatusResolver()

    private val user = UserEntity(
        userId = 1L,
        email = "a@example.com",
        nickname = "테스터",
        isPremium = false,
        isActive = true,
        lastLoginAt = null,
        createdAt = LocalDateTime(2026, 1, 1, 0, 0),
        updatedAt = null,
    )

    @Test
    fun `유저 행이 없으면 비로그인`() {
        val status = resolver.resolve(
            userEntity = null,
            provider = AuthProvider.GOOGLE,
            accessToken = "token",
            hasRefreshToken = true,
            isAccessTokenValid = true,
        )
        assertIs<AuthStatus.NotLoggedIn>(status)
    }

    @Test
    fun `유저도 provider 도 없으면 비로그인`() {
        val status = resolver.resolve(
            userEntity = null,
            provider = null,
            accessToken = "",
            hasRefreshToken = false,
            isAccessTokenValid = false,
        )
        assertIs<AuthStatus.NotLoggedIn>(status)
    }

    @Test
    fun `리프레시 토큰이 없으면 만료로 본다`() {
        // 액세스 토큰이 아직 유효해도 갱신할 수단이 없으면 곧 끊긴다.
        val status = resolver.resolve(
            userEntity = user,
            provider = AuthProvider.KAKAO,
            accessToken = "token",
            hasRefreshToken = false,
            isAccessTokenValid = true,
        )
        val expired = assertIs<AuthStatus.TokenExpired>(status)
        assertEquals(AuthProvider.KAKAO, expired.provider)
    }

    @Test
    fun `유저와 리프레시 토큰이 있으면 로그인`() {
        val status = resolver.resolve(
            userEntity = user,
            provider = AuthProvider.GOOGLE,
            accessToken = "token",
            hasRefreshToken = true,
            isAccessTokenValid = true,
        )
        val loggedIn = assertIs<AuthStatus.LoggedIn>(status)
        assertEquals("token", loggedIn.accessToken)
        assertEquals(AuthProvider.GOOGLE, loggedIn.provider)
    }

    @Test
    fun `액세스 토큰이 비어도 갱신할 수 있으면 로그인 상태를 유지한다`() {
        // 앱을 오래 켜 두지 않아 메모리의 액세스 토큰이 비었을 뿐이다. 리프레시가 살아
        // 있으면 로그아웃시킬 이유가 없다.
        val status = resolver.resolve(
            userEntity = user,
            provider = AuthProvider.GOOGLE,
            accessToken = "",
            hasRefreshToken = true,
            isAccessTokenValid = true,
        )
        assertIs<AuthStatus.LoggedIn>(status)
    }
}
