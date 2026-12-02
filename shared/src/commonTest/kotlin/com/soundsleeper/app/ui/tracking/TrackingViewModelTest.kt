package com.soundsleeper.app.ui.tracking

import com.soundsleeper.app.domain.model.Alarm
import com.soundsleeper.app.domain.model.AuthStatus
import com.soundsleeper.app.domain.model.Reminder
import com.soundsleeper.app.domain.model.SleepSetting
import com.soundsleeper.app.domain.model.User
import com.soundsleeper.app.domain.repository.AuthRepository
import com.soundsleeper.app.domain.repository.SleepSettingRepository
import com.soundsleeper.app.enum_.AuthProvider
import com.soundsleeper.app.platform.SensorBridge
import com.soundsleeper.app.platform.TrackingManager
import io.ktor.client.statement.HttpResponse
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTime::class)
class TrackingViewModelTest {

    private fun viewModel(
        authRepository: AuthRepository = FakeAuthRepository(),
        sleepSettingRepository: SleepSettingRepository = FakeSleepSettingRepository(),
        trackingManager: FakeTrackingManager = FakeTrackingManager(),
        scope: kotlinx.coroutines.CoroutineScope,
    ) = TrackingViewModel(
        authRepository = authRepository,
        sensorBridge = SensorBridge(),
        sleepSettingRepository = sleepSettingRepository,
        trackingManager = trackingManager,
        scope = scope,
    )

    @Test
    fun `측정 시작 시 trackingManager를 시작시키고 측정 화면 이동 effect를 낸다`() = runTest {
        val trackingManager = FakeTrackingManager()
        val vm = viewModel(trackingManager = trackingManager, scope = backgroundScope)
        val effects = mutableListOf<TrackingContract.Effect>()
        val collector = backgroundScope.launch { effects += vm.effect.first() }
        runCurrent()

        vm.sendIntent(TrackingContract.Intent.StartTracking(durationMillis = 0L, musicName = "rain"))
        runCurrent()

        assertEquals(1, trackingManager.startCalls)
        val effect = effects.single()
        assertTrue(effect is TrackingContract.Effect.NavigateToTracking)
        // 효과로 나간 세션 id와 state에 반영된 세션 id는 같아야 한다.
        assertEquals(vm.state.value.sessionId, effect.sessionId)
        assertNotNull(vm.state.value.sessionId)
        collector.cancel()
    }

    @Test
    fun `측정 종료를 누르면 finish를 호출하고 완료된 세션으로 리포트 이동한다`() = runTest {
        val trackingManager = FakeTrackingManager(finishedSessionIdOnFinish = "finished-id")
        val vm = viewModel(trackingManager = trackingManager, scope = backgroundScope)
        val effects = mutableListOf<TrackingContract.Effect>()
        val collector = backgroundScope.launch {
            vm.effect.collect { effects += it }
        }
        runCurrent()
        trackingManager.setState(TrackingContract.State(isTracking = true, sessionId = "s1", elapsedMillis = 60 * 60_000L))
        runCurrent()

        vm.sendIntent(TrackingContract.Intent.FinishTracking)
        runCurrent()

        assertEquals(1, trackingManager.finishCalls)
        // 수동 종료 중에는 안전망 collector 가 이동을 내지 않는다 — 리포트 이동은 정확히 한 번.
        assertEquals(
            listOf<TrackingContract.Effect>(TrackingContract.Effect.NavigateToReport("finished-id")),
            effects,
        )
        collector.cancel()
    }

    @Test
    fun `30분 미만에 측정 종료를 누르면 리포트 없이 홈으로 이동한다`() = runTest {
        val trackingManager = FakeTrackingManager()
        val vm = viewModel(trackingManager = trackingManager, scope = backgroundScope)
        val effects = mutableListOf<TrackingContract.Effect>()
        val collector = backgroundScope.launch {
            vm.effect.collect { effects += it }
        }
        runCurrent()
        trackingManager.setState(TrackingContract.State(isTracking = true, sessionId = "s1", elapsedMillis = 10 * 60_000L))
        runCurrent()

        vm.sendIntent(TrackingContract.Intent.FinishTracking)
        runCurrent()

        assertEquals(1, trackingManager.finishCalls)
        assertEquals(listOf<TrackingContract.Effect>(TrackingContract.Effect.NavigateToHome), effects)
        collector.cancel()
    }

    @Test
    fun `trackingManager 상태가 바뀌면 ViewModel state에도 그대로 반영된다`() = runTest {
        val trackingManager = FakeTrackingManager()
        val vm = viewModel(trackingManager = trackingManager, scope = backgroundScope)
        runCurrent()

        trackingManager.setState(TrackingContract.State(isTracking = true, avgNoise = 55f))
        runCurrent()

        assertTrue(vm.state.value.isTracking)
        assertEquals(55f, vm.state.value.avgNoise)
    }

    @Test
    fun `측정 중 알람이 울리면 기상 화면으로 이동한다`() = runTest {
        val trackingManager = FakeTrackingManager()
        val vm = viewModel(trackingManager = trackingManager, scope = backgroundScope)
        val effects = mutableListOf<TrackingContract.Effect>()
        val collector = backgroundScope.launch { effects += vm.effect.first() }
        runCurrent()

        trackingManager.setState(TrackingContract.State(isTracking = true, sessionId = "s1"))
        runCurrent()
        trackingManager.emitWakeAlarm("s1")
        runCurrent()

        assertEquals(listOf<TrackingContract.Effect>(TrackingContract.Effect.NavigateToWakeUp("s1")), effects)
        collector.cancel()
    }

    @Test
    fun `측정 중이 아닐 때 알람 이벤트가 와도 기상 화면으로 보내지 않는다`() = runTest {
        val trackingManager = FakeTrackingManager()
        val vm = viewModel(trackingManager = trackingManager, scope = backgroundScope)
        val effects = mutableListOf<TrackingContract.Effect>()
        val collector = backgroundScope.launch {
            vm.effect.collect { effects += it }
        }
        runCurrent()

        // isTracking=false인 상태에서 이벤트가 온다.
        trackingManager.emitWakeAlarm("s1")
        runCurrent()

        assertTrue(effects.none { it is TrackingContract.Effect.NavigateToWakeUp })
        collector.cancel()
    }

    @Test
    fun `마이크 권한이 거부되면 권한 안내 화면으로 보낸다`() = runTest {
        val trackingManager = FakeTrackingManager()
        val vm = viewModel(trackingManager = trackingManager, scope = backgroundScope)
        val effects = mutableListOf<TrackingContract.Effect>()
        val collector = backgroundScope.launch { effects += vm.effect.first() }
        runCurrent()

        trackingManager.setState(TrackingContract.State(permissionDenied = true))
        runCurrent()

        assertEquals(listOf<TrackingContract.Effect>(TrackingContract.Effect.NavigateToPermissionGuide), effects)
        collector.cancel()
    }

    @Test
    fun `중단된 세션 이벤트가 오면 안내 effect를 낸다`() = runTest {
        val trackingManager = FakeTrackingManager()
        val vm = viewModel(trackingManager = trackingManager, scope = backgroundScope)
        val effects = mutableListOf<TrackingContract.Effect>()
        val collector = backgroundScope.launch { effects += vm.effect.first() }
        runCurrent()

        trackingManager.emitInterruptedSession("old-session")
        runCurrent()

        assertEquals(listOf<TrackingContract.Effect>(TrackingContract.Effect.ShowInterruptedSessionNotice), effects)
        collector.cancel()
    }

    // ── Fakes ──────────────────────────────────────────────────────────

    private fun defaultSetting() = SleepSetting(
        alarm = Alarm(7, 30, true, false, 15, Alarm.Sound.DEFAULT),
        reminder = Reminder(23, 0, true),
    )

    private class FakeAuthRepository : AuthRepository {
        override fun observeAuthStatus(): Flow<AuthStatus> = MutableStateFlow(AuthStatus.NotLoggedIn)
        override suspend fun getUserContext() = User.AuthInfo.Guest
        override suspend fun socialLogin(provider: AuthProvider, accessToken: String, restore: Boolean) = unsupported<com.soundsleeper.app.data.remote.dto.response.AuthInfoResponse>()
        override suspend fun connectSocial(provider: AuthProvider, jwt: String, socialToken: String) = unsupported<Unit>()
        override suspend fun refreshToken(refreshToken: String) = unsupported<com.soundsleeper.app.data.remote.dto.response.AuthInfoResponse>()
        override suspend fun logout() = unsupported<Unit>()
        override suspend fun loginWithGoogle(restore: Boolean) = unsupported<com.soundsleeper.app.data.remote.dto.response.AuthInfoResponse>()
        override suspend fun loginWithKakao(restore: Boolean) = unsupported<com.soundsleeper.app.data.remote.dto.response.AuthInfoResponse>()
        override suspend fun getUser() = null
        override suspend fun fetchConnectedProviders() = unsupported<Set<AuthProvider>>()
        override suspend fun withdraw(reason: String?) = unsupported<Unit>()
        override suspend fun disconnectSocial(jwt: String, provider: AuthProvider) = unsupported<HttpResponse>()
        override suspend fun resetLocalUserData() = unsupported<Unit>()
        private fun <T> unsupported(): Result<T> = Result.failure(UnsupportedOperationException())

        override suspend fun updateNickname(nickname: String): Result<User> =
            Result.failure(UnsupportedOperationException("not used in this test"))
    }

    private inner class FakeSleepSettingRepository(
        private val setting: SleepSetting = defaultSetting(),
    ) : SleepSettingRepository {
        override suspend fun upsertAlarm(alarm: Alarm) = Unit
        override suspend fun updateAlarmTime(hour: Int, minute: Int) = Unit
        override suspend fun updateAlarmEnabled(isEnabled: Boolean) = Unit
        override suspend fun updateSmartAlarmEnabled(isEnabled: Boolean) = Unit
        override suspend fun updateSmartAlarmRange(range: Int) = Unit
        override suspend fun updateSound(sound: Alarm.Sound) = Unit
        override fun observeSettings(): Flow<SleepSetting> = MutableStateFlow(setting)
        override suspend fun updateReminderTime(hour: Int, minute: Int) = Unit
        override suspend fun updateReminderEnabled(isEnabled: Boolean) = Unit
    }

    private class FakeTrackingManager(
        initialState: TrackingContract.State = TrackingContract.State(),
        private val finishedSessionIdOnFinish: String? = null,
    ) : TrackingManager {
        private val _trackingState = MutableStateFlow(initialState)
        override val trackingState = _trackingState.asStateFlow()
        private val _wakeAlarmEvent = MutableSharedFlow<String>(extraBufferCapacity = 1)
        override val wakeAlarmEvent = _wakeAlarmEvent
        private val _interruptedSessionEvent = MutableSharedFlow<String>(extraBufferCapacity = 1)
        override val interruptedSessionEvent = _interruptedSessionEvent

        var startCalls = 0
        var finishCalls = 0

        fun setState(state: TrackingContract.State) {
            _trackingState.update { state }
        }

        suspend fun emitWakeAlarm(sessionId: String) {
            _wakeAlarmEvent.emit(sessionId)
        }

        suspend fun emitInterruptedSession(sessionId: String) {
            _interruptedSessionEvent.emit(sessionId)
        }

        override fun attachCallbacks(onNotificationUpdate: (String) -> Unit, onRequestStopForeground: () -> Unit) = Unit
        override fun start(sessionId: String, durationMillis: Long, musicName: String?) {
            startCalls++
        }
        override fun finish(sessionId: String, musicName: String?) {
            finishCalls++
            _trackingState.update { it.copy(isFinished = true, finishedSessionId = finishedSessionIdOnFinish) }
        }
        override fun updateEndTime(hour: Int, minute: Int) = Unit
        override fun setWakeAlarmEnabled(enabled: Boolean, hour: Int, minute: Int) = Unit
    }
}
