package com.soundsleeper.app.ui.music

import com.russhwolf.settings.MapSettings
import com.russhwolf.settings.ExperimentalSettingsApi
import com.soundsleeper.app.domain.model.AuthStatus
import com.soundsleeper.app.domain.model.SleepMusic
import com.soundsleeper.app.domain.model.User
import com.soundsleeper.app.domain.repository.AuthRepository
import com.soundsleeper.app.domain.repository.SleepMusicRepository
import com.soundsleeper.app.domain.premium.PremiumGate
import com.soundsleeper.app.enum_.AuthProvider
import com.soundsleeper.app.enum_.MusicCategory
import com.soundsleeper.app.platform.MusicPlayer
import com.soundsleeper.app.platform.SoundType
import com.soundsleeper.app.platform.TrackingManager
import com.soundsleeper.app.ui.tracking.TrackingContract
import io.ktor.client.statement.HttpResponse
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class, ExperimentalSettingsApi::class)
class MusicViewModelPremiumTest {
    @Test
    fun `free user cannot select or favorite premium music`() = runTest {
        val authRepository = FakeAuthRepository()
        val premiumGate = PremiumGate(authRepository, backgroundScope)
        runCurrent()

        val premiumMusic = SleepMusic(
            musicName = "delta",
            title = "Delta",
            category = MusicCategory.AMBIENT,
            imageName = "delta",
            duration = 1800,
            volume = 0.7f,
            isPremium = true,
        )
        val player = RecordingMusicPlayer()
        val viewModel = MusicViewModel(
            settings = MapSettings(),
            musicRepository = FakeSleepMusicRepository(premiumMusic),
            musicPlayer = player,
            trackingManager = FakeTrackingManager(),
            premiumGate = premiumGate,
            scope = backgroundScope,
        )
        val effects = mutableListOf<MusicContract.Effect>()
        val effectCollector = backgroundScope.launch {
            repeat(2) { effects += viewModel.effect.first() }
        }
        runCurrent()

        viewModel.sendIntent(MusicContract.Intent.MusicSelected(premiumMusic))
        viewModel.sendIntent(MusicContract.Intent.ToggleFavorite(premiumMusic))
        runCurrent()

        assertNull(viewModel.state.value.selectedMusic)
        assertFalse(viewModel.state.value.isPlaying)
        assertEquals(0, player.playCalls)
        assertEquals(2, effects.size)
        assertTrue(effects.all { it == MusicContract.Effect.NavigateToPaywall })

        effectCollector.cancel()
    }

    private val premiumUser = User(
        userId = 1L,
        email = "a@a.com",
        nickname = "n",
        isPremium = true,
        isActive = true,
        lastLoginAt = null,
        createdAt = kotlinx.datetime.LocalDateTime(2026, 1, 1, 0, 0),
        updatedAt = null,
    )

    private fun track(name: String, premium: Boolean = false) = SleepMusic(
        musicName = name,
        title = name,
        category = MusicCategory.NATURE,
        imageName = name,
        duration = 1800,
        volume = 0.7f,
        isPremium = premium,
    )

    @Test
    fun `turning music off stops playback and is remembered`() = runTest {
        val premiumGate = PremiumGate(FakeAuthRepository(), backgroundScope)
        runCurrent()
        val main = track("rain")
        val settings = MapSettings()
        val viewModel = MusicViewModel(
            settings = settings,
            musicRepository = FakeMultiMusicRepository(listOf(main)),
            musicPlayer = RecordingMusicPlayer(),
            trackingManager = FakeTrackingManager(),
            premiumGate = premiumGate,
            scope = backgroundScope,
        )
        runCurrent()
        viewModel.sendIntent(MusicContract.Intent.MusicSelected(main))
        runCurrent()
        assertTrue(viewModel.state.value.isPlaying)

        viewModel.sendIntent(MusicContract.Intent.SetMusicEnabled(false))
        runCurrent()

        assertFalse(viewModel.state.value.isMusicEnabled)
        assertFalse(viewModel.state.value.isPlaying)
        assertFalse(settings.getBoolean(com.soundsleeper.app.util.PreferencesKeys.SleepMusic.MUSIC_ENABLED, true))
    }

    @Test
    fun `default selection picks a track without playing and never overrides a choice`() = runTest {
        val premiumGate = PremiumGate(FakeAuthRepository(), backgroundScope)
        runCurrent()
        val first = track("rain")
        val other = track("fire")
        val player = RecordingMusicPlayer()
        val viewModel = MusicViewModel(
            settings = MapSettings(),
            musicRepository = FakeMultiMusicRepository(listOf(first, other)),
            musicPlayer = player,
            trackingManager = FakeTrackingManager(),
            premiumGate = premiumGate,
            scope = backgroundScope,
        )
        runCurrent()

        viewModel.sendIntent(MusicContract.Intent.SelectDefaultIfNone(first))
        runCurrent()
        assertEquals(first, viewModel.state.value.selectedMusic)
        assertFalse(viewModel.state.value.isPlaying)
        assertEquals(0, player.playCalls)

        viewModel.sendIntent(MusicContract.Intent.SelectDefaultIfNone(other))
        runCurrent()
        assertEquals(first, viewModel.state.value.selectedMusic)
    }

    private class FakeMultiMusicRepository(private val musics: List<SleepMusic>) : SleepMusicRepository {
        private val musicFlow = MutableStateFlow(musics)

        override fun getAllMusic(): Flow<List<SleepMusic>> = musicFlow.asStateFlow()
        override suspend fun getMusicByMusicName(musicName: String): SleepMusic? =
            musics.find { it.musicName == musicName }

        override fun getMusicByCategory(category: MusicCategory): Flow<List<SleepMusic>> =
            flowOf(musics.filter { it.category == category })

        override fun getFavoriteMusic(): Flow<List<SleepMusic>> = flowOf(emptyList())
        override suspend fun toggleFavorite(musicName: String) = Unit
    }

    private class FakeAuthRepository(private val status: AuthStatus = AuthStatus.NotLoggedIn) : AuthRepository {
        override fun observeAuthStatus(): Flow<AuthStatus> = flowOf(status)
        override suspend fun getUserContext() = com.soundsleeper.app.domain.model.User.AuthInfo.Guest
        override suspend fun socialLogin(
            provider: AuthProvider,
            accessToken: String,
            restore: Boolean,
        ): Result<com.soundsleeper.app.data.remote.dto.response.AuthInfoResponse> = unsupported()

        override suspend fun connectSocial(provider: AuthProvider, jwt: String, socialToken: String): Result<Unit> =
            unsupported()

        override suspend fun refreshToken(refreshToken: String): Result<com.soundsleeper.app.data.remote.dto.response.AuthInfoResponse> =
            unsupported()

        override suspend fun logout(): Result<Unit> = unsupported()
        override suspend fun loginWithGoogle(restore: Boolean): Result<com.soundsleeper.app.data.remote.dto.response.AuthInfoResponse> =
            unsupported()

        override suspend fun loginWithKakao(restore: Boolean): Result<com.soundsleeper.app.data.remote.dto.response.AuthInfoResponse> =
            unsupported()

        override suspend fun getUser() = null
        override suspend fun fetchConnectedProviders(): Result<Set<AuthProvider>> = unsupported()
        override suspend fun withdraw(reason: String?): Result<Unit> = unsupported()
        override suspend fun disconnectSocial(jwt: String, provider: AuthProvider): Result<HttpResponse> = unsupported()
        override suspend fun resetLocalUserData(): Result<Unit> = unsupported()

        private fun <T> unsupported(): Result<T> = Result.failure(UnsupportedOperationException())

        override suspend fun updateNickname(nickname: String): Result<User> =
            Result.failure(UnsupportedOperationException("not used in this test"))
    }

    private class FakeSleepMusicRepository(private val music: SleepMusic) : SleepMusicRepository {
        private val musicFlow = MutableStateFlow(listOf(music))

        override fun getAllMusic(): Flow<List<SleepMusic>> = musicFlow.asStateFlow()
        override suspend fun getMusicByMusicName(musicName: String): SleepMusic? =
            music.takeIf { it.musicName == musicName }

        override fun getMusicByCategory(category: MusicCategory): Flow<List<SleepMusic>> =
            flowOf(listOf(music).filter { it.category == category })

        override fun getFavoriteMusic(): Flow<List<SleepMusic>> = flowOf(emptyList())
        override suspend fun toggleFavorite(musicName: String) = Unit
    }

    private class RecordingMusicPlayer : MusicPlayer {
        var playCalls = 0
        val playedNames = mutableListOf<String>()
        var pauseCalls = 0
        override val isPlaying: Boolean = false
        override suspend fun play(musicName: String, type: SoundType, startSeconds: Int, volume: Float) {
            playCalls++
            playedNames += musicName
        }

        override suspend fun pause() { pauseCalls++ }
        override suspend fun resume() = Unit
        override suspend fun seek(seconds: Int) = Unit
        override fun stop() = Unit
        override fun setVolume(volume: Float) = Unit
        override suspend fun loadMusic(musicName: String?): SleepMusic? = null
    }

    private class FakeTrackingManager : TrackingManager {
        override val trackingState = MutableStateFlow(TrackingContract.State()).asStateFlow()
        override val wakeAlarmEvent = MutableSharedFlow<String>()
        override val interruptedSessionEvent = MutableSharedFlow<String>()
        override fun attachCallbacks(onNotificationUpdate: (String) -> Unit, onRequestStopForeground: () -> Unit) = Unit
        override fun start(sessionId: String, durationMillis: Long, musicName: String?) = Unit
        override fun finish(sessionId: String, musicName: String?) = Unit
        override fun updateEndTime(hour: Int, minute: Int) = Unit
        override fun setWakeAlarmEnabled(enabled: Boolean, hour: Int, minute: Int) = Unit
    }
}