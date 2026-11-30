package com.soundsleeper.app.data.local.repository

import com.russhwolf.settings.MapSettings
import com.soundsleeper.app.data.auth.SessionManager
import com.soundsleeper.app.platform.SecureStorage
import com.soundsleeper.app.util.JwtLocalParser
import com.soundsleeper.app.util.PreferencesKeys
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock

/** 토큰 저장소: 암호화해서 저장하고, 만료 판정과 세션 정리가 맞게 동작하는지. */
class TokenRepositoryImplTest {

    /** 문자열을 뒤집는 것으로 "암호화"를 흉내 낸다 — 평문이 그대로 저장되지 않는지 확인할 수 있다. */
    private class ReversingStorage : SecureStorage {
        override fun encrypt(plainText: String) = "enc:" + plainText.reversed()
        override fun decrypt(encryptedText: String) = encryptedText.removePrefix("enc:").reversed()
    }

    private val settings = MapSettings()
    private val repo = TokenRepositoryImpl(settings, ReversingStorage(), JwtLocalParser())

    private fun jwt(expiresInSeconds: Long): String {
        val exp = Clock.System.now().epochSeconds + expiresInSeconds
        val payload = Base64.UrlSafe.encode("""{"exp":$exp}""".encodeToByteArray()).trimEnd('=')
        return "h.$payload.s"
    }

    @Test
    fun `토큰은 암호화돼 저장되고 꺼낼 때 복호화된다`() = runTest {
        repo.saveAccessToken("access-1")
        repo.saveRefreshToken("refresh-1")

        assertNotEquals("access-1", settings.getStringOrNull(PreferencesKeys.Auth.ACCESS_TOKEN))
        assertEquals("access-1", repo.getAccessToken())
        assertEquals("refresh-1", repo.getRefreshToken())
        assertEquals("access-1", repo.observeAccessToken().first())
    }

    @Test
    fun `access 토큰을 지우면 메모리 캐시도 함께 비운다`() = runTest {
        repo.saveAccessToken("access-1")
        repo.clearAccessToken()

        assertNull(repo.getAccessToken())
    }

    @Test
    fun `만료 전 refresh 토큰이 있으면 로그인 상태이고 세션이 살아 있다`() = runTest {
        repo.saveRefreshToken(jwt(expiresInSeconds = 3_600))

        assertTrue(repo.isRefreshTokenAvailable())
        assertTrue(repo.isLoggedIn().first())
        assertTrue(repo.isSessionAlive())
    }

    @Test
    fun `access 토큰만 만료됐으면 refresh 로 세션은 유지된다`() = runTest {
        repo.saveAccessToken(jwt(expiresInSeconds = -10))
        repo.saveRefreshToken(jwt(expiresInSeconds = 3_600))

        assertFalse(repo.isAccessTokenValid())
        assertTrue(repo.isSessionAlive())
    }

    @Test
    fun `두 토큰이 모두 만료되면 세션이 끝난 것으로 본다`() = runTest {
        repo.saveAccessToken(jwt(expiresInSeconds = -10))
        repo.saveRefreshToken(jwt(expiresInSeconds = -10))

        assertFalse(repo.isSessionAlive())
        assertFalse(repo.isLoggedIn().first())
    }

    @Test
    fun `SessionManager는 토큰 두 개와 로그인 수단을 함께 지운다`() = runTest {
        val sessionManager = SessionManager(repo, settings)
        sessionManager.saveTokens("a", "r")
        settings.putString(PreferencesKeys.Auth.SOCIAL_PROVIDER, "KAKAO")

        sessionManager.clearSession()

        assertNull(repo.getAccessToken())
        assertNull(repo.getRefreshToken())
        assertNull(settings.getStringOrNull(PreferencesKeys.Auth.SOCIAL_PROVIDER))
    }
}
