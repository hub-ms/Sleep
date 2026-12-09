package com.somniwave.app.domain.premium

import com.somniwave.app.data.remote.dto.response.AuthInfoResponse
import com.somniwave.app.domain.model.AuthStatus
import com.somniwave.app.domain.model.SeedMusic
import com.somniwave.app.domain.model.User
import com.somniwave.app.domain.repository.AuthRepository
import com.somniwave.app.enum_.AuthProvider
import com.somniwave.app.enum_.MusicCategory
import io.ktor.client.statement.HttpResponse
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class PremiumGateTest {
    @Test
    fun `premium access follows authenticated user status and denies locked tracks after expiry`() = runTest {
        val repository = FakeAuthRepository(AuthStatus.NotLoggedIn)
        val gate = PremiumGate(repository, backgroundScope)
        val premiumMusic = music(isPremium = true)
        val freeMusic = music(isPremium = false)

        runCurrent()
        assertFalse(gate.isPremium.value)
        assertFalse(gate.canPlay(premiumMusic))
        assertTrue(gate.canPlay(freeMusic))

        val premiumUser = user(isPremium = true)
        repository.setStatus(AuthStatus.LoggedIn(premiumUser, AuthProvider.GOOGLE, "token"))
        runCurrent()

        assertTrue(gate.isPremium.value)
        assertTrue(gate.canPlay(premiumMusic))

        repository.setStatus(AuthStatus.TokenExpired(premiumUser, AuthProvider.GOOGLE))
        runCurrent()

        assertFalse(gate.isPremium.value)
        assertFalse(gate.canPlay(premiumMusic))
        assertTrue(gate.canPlay(freeMusic))
    }

    @Test
    fun `forcePremium unlocks premium regardless of auth status`() = runTest {
        val repository = FakeAuthRepository(AuthStatus.NotLoggedIn)
        val gate = PremiumGate(repository, backgroundScope, forcePremium = true)

        runCurrent()
        assertTrue(gate.isResolved.value)
        assertTrue(gate.isPremium.value)
        assertTrue(gate.canPlay(music(isPremium = true)))

        repository.setStatus(AuthStatus.LoggedIn(user(isPremium = false), AuthProvider.GOOGLE, "token"))
        runCurrent()
        assertTrue(gate.isPremium.value)
    }

    private fun user(isPremium: Boolean) = User(
        userId = 1,
        email = null,
        nickname = "tester",
        isPremium = isPremium,
        isActive = true,
        lastLoginAt = null,
        createdAt = LocalDateTime(2026, 1, 1, 0, 0),
        updatedAt = null,
    )

    private fun music(isPremium: Boolean) = SeedMusic(
        musicName = if (isPremium) "delta" else "rain",
        title = "test",
        category = if (isPremium) MusicCategory.AMBIENT else MusicCategory.NATURE,
        imageName = "test",
        duration = 1800,
        volume = 0.7f,
        isPremium = isPremium,
    )

    private class FakeAuthRepository(initialStatus: AuthStatus) : AuthRepository {
        private val status = MutableStateFlow(initialStatus)

        fun setStatus(value: AuthStatus) {
            status.value = value
        }

        override fun observeAuthStatus(): Flow<AuthStatus> = status
        override suspend fun getUserContext(): User.AuthInfo = User.AuthInfo.Guest
        override suspend fun socialLogin(
            provider: AuthProvider,
            accessToken: String,
            restore: Boolean,
        ): Result<AuthInfoResponse> = unsupported()

        override suspend fun connectSocial(provider: AuthProvider, jwt: String, socialToken: String): Result<Unit> =
            unsupported()

        override suspend fun refreshToken(refreshToken: String): Result<AuthInfoResponse> = unsupported()
        override suspend fun logout(): Result<Unit> = unsupported()
        override suspend fun loginWithGoogle(restore: Boolean): Result<AuthInfoResponse> = unsupported()
        override suspend fun loginWithKakao(restore: Boolean): Result<AuthInfoResponse> = unsupported()
        override suspend fun getUser(): User? = null
        override suspend fun fetchConnectedProviders(): Result<Set<AuthProvider>> = unsupported()
        override suspend fun withdraw(reason: String?): Result<Unit> = unsupported()
        override suspend fun disconnectSocial(jwt: String, provider: AuthProvider): Result<HttpResponse> = unsupported()
        override suspend fun resetLocalUserData(): Result<Unit> = unsupported()

        private fun <T> unsupported(): Result<T> = Result.failure(UnsupportedOperationException())

    }
}