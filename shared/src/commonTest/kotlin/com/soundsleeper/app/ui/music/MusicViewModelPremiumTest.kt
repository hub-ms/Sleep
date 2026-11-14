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
import com.soundsleeper.app.platform.BrainwaveEngine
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
            category = MusicCategory.WAVE,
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
            brainwaveEngine = FakeBrainwaveEngine(),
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

    @Test
    fun `premium user toggles wave overlay on and off independently of main track`() = runTest {
        val premiumUser = User(
            userId = 1L,
            email = "a@a.com",
            nickname = "n",
            isPremium = true,
            isActive = true,
            lastLoginAt = null,
            createdAt = kotlinx.datetime.LocalDateTime(2026, 1, 1, 0, 0),
            updatedAt = null,
        )
        val authRepository = FakeAuthRepository(
            AuthStatus.LoggedIn(premiumUser, AuthProvider.GOOGLE, "token")
        )
        val premiumGate = PremiumGate(authRepository, backgroundScope)
        runCurrent()

        val waveMusic = SleepMusic(
            musicName = "delta",
            title = "Delta",
            category = MusicCategory.WAVE,
            imageName = "delta",
            duration = 1800,
            volume = 0.7f,
            isPremium = true,
        )
        val brainwaveEngine = FakeBrainwaveEngine()
        val viewModel = MusicViewModel(
            settings = MapSettings(),
            musicRepository = FakeSleepMusicRepository(waveMusic),
            musicPlayer = RecordingMusicPlayer(),
            trackingManager = FakeTrackingManager(),
            premiumGate = premiumGate,
            brainwaveEngine = brainwaveEngine,
            scope = backgroundScope,
        )
        runCurrent()

        // 켠다: 합성 엔진이 재생되고, 메인 트랙(selectedMusic)은 전혀 건드리지 않는다.
        viewModel.sendIntent(MusicContract.Intent.WaveOverlayToggled(waveMusic))
        runCurrent()
        assertEquals(listOf("delta"), brainwaveEngine.playedNames)
        assertEquals(waveMusic, viewModel.state.value.selectedWaveMusic)
        assertNull(viewModel.state.value.selectedMusic)

        // 같은 트랙을 다시 탭하면 끈다.
        viewModel.sendIntent(MusicContract.Intent.WaveOverlayToggled(waveMusic))
        runCurrent()
        assertEquals(1, brainwaveEngine.stopCalls)
        assertNull(viewModel.state.value.selectedWaveMusic)
    }

    @Test
    fun `free user cannot toggle premium wave overlay`() = runTest {
        val authRepository = FakeAuthRepository()
        val premiumGate = PremiumGate(authRepository, backgroundScope)
        runCurrent()

        val waveMusic = SleepMusic(
            musicName = "delta",
            title = "Delta",
            category = MusicCategory.WAVE,
            imageName = "delta",
            duration = 1800,
            volume = 0.7f,
            isPremium = true,
        )
        val brainwaveEngine = FakeBrainwaveEngine()
        val viewModel = MusicViewModel(
            settings = MapSettings(),
            musicRepository = FakeSleepMusicRepository(waveMusic),
            musicPlayer = RecordingMusicPlayer(),
            trackingManager = FakeTrackingManager(),
            premiumGate = premiumGate,
            brainwaveEngine = brainwaveEngine,
            scope = backgroundScope,
        )
        val effectCollector = backgroundScope.launch { viewModel.effect.first() }
        runCurrent()

        viewModel.sendIntent(MusicContract.Intent.WaveOverlayToggled(waveMusic))
        runCurrent()

        assertTrue(brainwaveEngine.playedNames.isEmpty())
        assertNull(viewModel.state.value.selectedWaveMusic)
        effectCollector.cancel()
    }

    @Test
    fun `premium user with auto-recommend enabled gets first playable recommendation applied`() = runTest {
        val premiumUser = User(
            userId = 1L,
            email = "a@a.com",
            nickname = "n",
            isPremium = true,
            isActive = true,
            lastLoginAt = null,
            createdAt = kotlinx.datetime.LocalDateTime(2026, 1, 1, 0, 0),
            updatedAt = null,
        )
        val authRepository = FakeAuthRepository(
            AuthStatus.LoggedIn(premiumUser, AuthProvider.GOOGLE, "token")
        )
        val premiumGate = PremiumGate(authRepository, backgroundScope)
        runCurrent()

        val musicA = SleepMusic(
            musicName = "rain", title = "Rain", category = MusicCategory.NATURE,
            imageName = "rain", duration = 1800, volume = 0.7f, isPremium = false,
        )
        val musicB = SleepMusic(
            musicName = "wave", title = "Wave", category = MusicCategory.NATURE,
            imageName = "wave", duration = 1800, volume = 0.7f, isPremium = false,
        )
        val settings = MapSettings()
        settings.putBoolean(
            com.soundsleeper.app.util.PreferencesKeys.SleepMusic.AUTO_RECOMMEND_ENABLED, true
        )
        val player = RecordingMusicPlayer()
        val viewModel = MusicViewModel(
            settings = settings,
            musicRepository = FakeMultiMusicRepository(listOf(musicA, musicB)),
            musicPlayer = player,
            trackingManager = FakeTrackingManager(),
            premiumGate = premiumGate,
            brainwaveEngine = FakeBrainwaveEngine(),
            scope = backgroundScope,
        )
        runCurrent()

        viewModel.applyRecommendationIfAllowed(listOf(musicB.musicName, musicA.musicName))
        runCurrent()

        assertEquals(musicB, viewModel.state.value.selectedMusic)
        assertTrue(viewModel.state.value.isPlaying)
        assertEquals(1, player.playCalls)
    }

    @Test
    fun `auto-recommend does nothing when the setting is off`() = runTest {
        val premiumUser = User(
            userId = 1L,
            email = "a@a.com",
            nickname = "n",
            isPremium = true,
            isActive = true,
            lastLoginAt = null,
            createdAt = kotlinx.datetime.LocalDateTime(2026, 1, 1, 0, 0),
            updatedAt = null,
        )
        val authRepository = FakeAuthRepository(
            AuthStatus.LoggedIn(premiumUser, AuthProvider.GOOGLE, "token")
        )
        val premiumGate = PremiumGate(authRepository, backgroundScope)
        runCurrent()

        val musicA = SleepMusic(
            musicName = "rain", title = "Rain", category = MusicCategory.NATURE,
            imageName = "rain", duration = 1800, volume = 0.7f, isPremium = false,
        )
        val player = RecordingMusicPlayer()
        val viewModel = MusicViewModel(
            settings = MapSettings(), // AUTO_RECOMMEND_ENABLED 기본값 false
            musicRepository = FakeMultiMusicRepository(listOf(musicA)),
            musicPlayer = player,
            trackingManager = FakeTrackingManager(),
            premiumGate = premiumGate,
            brainwaveEngine = FakeBrainwaveEngine(),
            scope = backgroundScope,
        )
        runCurrent()

        viewModel.applyRecommendationIfAllowed(listOf(musicA.musicName))
        runCurrent()

        assertNull(viewModel.state.value.selectedMusic)
        assertEquals(0, player.playCalls)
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
        override suspend fun insertAll(musicList: List<SleepMusic>) = Unit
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
        override suspend fun insertAll(musicList: List<SleepMusic>) = Unit
    }

    private class RecordingMusicPlayer : MusicPlayer {
        var playCalls = 0
        override val isPlaying: Boolean = false
        override suspend fun play(musicName: String, type: SoundType, startSeconds: Int, volume: Float) {
            playCalls++
        }

        override suspend fun pause() = Unit
        override suspend fun resume() = Unit
        override suspend fun seek(seconds: Int) = Unit
        override fun stop() = Unit
        override fun setVolume(volume: Float) = Unit
        override suspend fun loadMusic(musicName: String?): SleepMusic? = null
    }

    private class FakeBrainwaveEngine : BrainwaveEngine {
        var playedNames = mutableListOf<String>()
        var stopCalls = 0
        var pauseCalls = 0
        var resumeCalls = 0
        override fun play(musicName: String, volume: Float) { playedNames += musicName }
        override fun pause() { pauseCalls++ }
        override fun resume() { resumeCalls++ }
        override fun stop() { stopCalls++ }
    }

    private class FakeTrackingManager : TrackingManager {
        override val trackingState = MutableStateFlow(TrackingContract.State()).asStateFlow()
        override val wakeAlarmEvent = MutableSharedFlow<String>()
        override val interruptedSessionEvent = MutableSharedFlow<String>()
        override fun attachCallbacks(onNotificationUpdate: (String) -> Unit, onRequestStopForeground: () -> Unit) = Unit
        override fun start(sessionId: String, durationMillis: Long, musicName: String?) = Unit
        override fun finish(sessionId: String, musicName: String?) = Unit
        override fun updateEndTime(hour: Int, minute: Int) = Unit
    }
}