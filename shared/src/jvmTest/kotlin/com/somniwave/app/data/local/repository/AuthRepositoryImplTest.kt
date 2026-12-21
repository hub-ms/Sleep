package com.somniwave.app.data.local.repository

import com.russhwolf.settings.MapSettings
import com.somniwave.app.data.auth.AuthStatusResolver
import com.somniwave.app.data.auth.LocalProfileStore
import com.somniwave.app.data.auth.SessionManager
import com.somniwave.app.data.auth.UserCacheManager
import com.somniwave.app.data.local.dao.UserDao
import com.somniwave.app.data.preferences.AppPreferencesManager
import com.somniwave.app.data.remote.api.AuthApi
import com.somniwave.app.enum_.AuthProvider
import com.somniwave.app.platform.PurchaseIdentityManager
import com.somniwave.app.platform.SecureStorage
import com.somniwave.app.platform.SocialAuthManager
import com.somniwave.app.testing.FakeServer
import com.somniwave.app.testing.TestModels
import com.somniwave.app.testing.inMemoryDatabase
import com.somniwave.app.testing.respondJson
import com.somniwave.app.util.JwtLocalParser
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import io.ktor.http.decodeURLQueryComponent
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
        val localProfileStore = LocalProfileStore(settings)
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
            localProfileStore = localProfileStore,
        )
    }

    @Test
    fun `소셜 로그인은 닉네임을 보내지 않고 서버가 발급한 회원번호를 저장한다`() = runTest {
        val server = FakeServer {
            respondJson(
                """{"accessToken":"a","refreshToken":"r","authId":"k-1","provider":"KAKAO","isNewUser":true,
                "user":{"userId":7,"nickname":"고요한달빛A1B2","memberNumber":"7K2AMQ9X","createdAt":"2026-01-01T00:00:00"}}"""
            )
        }
        val f = Fixture(server)

        f.repository.socialLogin(AuthProvider.KAKAO, "kakao-token", restore = false).getOrThrow()

        assertNull(server.requests.single().headers["X-Nickname"])
        assertEquals("7K2AMQ9X", f.localProfileStore.memberNumber.value)
    }

    @Test
    fun `계정 정보를 조회하면 회원번호를 저장하고 로그아웃하면 지운다`() = runTest {
        val server = FakeServer { respondJson("""{"userId":1,"memberNumber":"ABCD1234","connectedProviders":["KAKAO"]}""") }
        val f = Fixture(server)

        f.repository.fetchConnectedProviders().getOrThrow()
        assertEquals("ABCD1234", f.localProfileStore.memberNumber.value)

        f.repository.logout()
        assertNull(f.localProfileStore.memberNumber.value)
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
