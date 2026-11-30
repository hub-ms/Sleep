package com.soundsleeper.app.data.local.repository

import com.russhwolf.settings.MapSettings
import com.soundsleeper.app.data.auth.AuthStatusResolver
import com.soundsleeper.app.data.auth.SessionManager
import com.soundsleeper.app.data.auth.UserCacheManager
import com.soundsleeper.app.data.local.dao.UserDao
import com.soundsleeper.app.data.preferences.AppPreferencesManager
import com.soundsleeper.app.data.remote.api.AuthApi
import com.soundsleeper.app.data.remote.api.NicknameRejectedError
import com.soundsleeper.app.enum_.AuthProvider
import com.soundsleeper.app.platform.PurchaseIdentityManager
import com.soundsleeper.app.platform.SecureStorage
import com.soundsleeper.app.platform.SocialAuthManager
import com.soundsleeper.app.testing.FakeServer
import com.soundsleeper.app.testing.TestModels
import com.soundsleeper.app.testing.inMemoryDatabase
import com.soundsleeper.app.testing.respondJson
import com.soundsleeper.app.util.JwtLocalParser
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 인증 저장소 중 로컬 캐시와 서버 호출이 맞물리는 경로(닉네임 변경, 연결 수단 조회, 로그아웃)를 검증한다. */
class AuthRepositoryImplTest {

    private object PlainStorage : SecureStorage {
        override fun encrypt(plainText: String) = plainText
        override fun decrypt(encryptedText: String) = encryptedText
    }

    private class Fixture(server: FakeServer) {
        val settings = MapSettings()
        val userDao = UserDao(inMemoryDatabase())
        val tokenRepository = TokenRepositoryImpl(settings, PlainStorage, JwtLocalParser())
        val userCacheManager = UserCacheManager(userDao, settings)
        val repository = AuthRepositoryImpl(
            authApi = AuthApi(server.client),
            tokenRepository = tokenRepository,
            userDao = userDao,
            socialAuthManager = SocialAuthManager(),
            authStatusResolver = AuthStatusResolver(),
            userCacheManager = userCacheManager,
            sessionManager = SessionManager(tokenRepository, settings),
            appPreferencesManager = AppPreferencesManager(settings),
            purchaseIdentityManager = PurchaseIdentityManager(),
        )
    }

    @Test
    fun `닉네임 변경이 성공하면 PATCH 로 보내고 로컬 사용자 캐시를 새 닉네임으로 바꾼다`() = runTest {
        val server = FakeServer {
            respondJson("""{"userId":1,"nickname":"새벽별","createdAt":"2026-01-01T00:00:00"}""")
        }
        val f = Fixture(server)
        f.userCacheManager.saveUser(TestModels.user(nickname = "잠꾸러기"))

        val result = f.repository.updateNickname("새벽별")

        assertEquals("새벽별", result.getOrThrow().nickname)
        assertEquals("새벽별", f.repository.getUser()?.nickname)
        val request = server.requests.single()
        assertEquals(HttpMethod.Patch, request.method)
        assertEquals("/user/nickname", request.url.encodedPath)
        assertTrue((request.body as TextContent).text.contains("\"nickname\":\"새벽별\""))
    }

    @Test
    fun `서버가 409로 거절하면 서버 문구를 담은 NicknameRejectedError 로 실패하고 캐시는 그대로다`() = runTest {
        val server = FakeServer { respond("이미 사용 중인 닉네임이에요.", HttpStatusCode.Conflict) }
        val f = Fixture(server)
        f.userCacheManager.saveUser(TestModels.user(nickname = "잠꾸러기"))

        val error = f.repository.updateNickname("중복").exceptionOrNull()

        assertIs<NicknameRejectedError>(error)
        assertEquals("이미 사용 중인 닉네임이에요.", error.message)
        assertEquals("잠꾸러기", f.repository.getUser()?.nickname)
    }

    @Test
    fun `연결된 로그인 수단은 서버의 계정 정보에서 읽는다`() = runTest {
        val server = FakeServer { respondJson("""{"userId":1,"connectedProviders":["KAKAO","GOOGLE"]}""") }
        val f = Fixture(server)

        val providers = f.repository.fetchConnectedProviders().getOrThrow()

        assertEquals(setOf(AuthProvider.KAKAO, AuthProvider.GOOGLE), providers)
        assertEquals("/user/info", server.requests.single().url.encodedPath)
    }

    @Test
    fun `로그아웃하면 토큰과 사용자 캐시를 모두 지운다`() = runTest {
        val f = Fixture(FakeServer { respondJson("{}") })
        f.tokenRepository.saveAccessToken("a")
        f.tokenRepository.saveRefreshToken("r")
        f.userCacheManager.saveUser(TestModels.user())

        f.repository.logout()

        assertNull(f.tokenRepository.getAccessToken())
        assertNull(f.tokenRepository.getRefreshToken())
        assertNull(f.repository.getUser())
    }
}
