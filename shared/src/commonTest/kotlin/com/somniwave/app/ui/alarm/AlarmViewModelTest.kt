package com.somniwave.app.ui.alarm

import com.russhwolf.settings.MapSettings
import com.somniwave.app.domain.model.Alarm
import com.somniwave.app.domain.model.Reminder
import com.somniwave.app.domain.model.SleepSetting
import com.somniwave.app.domain.repository.SleepSettingRepository
import com.somniwave.app.platform.AudioSystem
import com.somniwave.app.platform.BedtimeReminderScheduler
import com.somniwave.app.platform.MusicPlayer
import com.somniwave.app.platform.SoundType
import com.somniwave.app.platform.TrackingManager
import com.somniwave.app.ui.tracking.TrackingContract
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
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AlarmViewModelTest {

    private fun defaultSetting() = SleepSetting(
        alarm = Alarm(
            hour = 7, minute = 30, isEnabled = true,
            isSmartAlarmEnabled = false, smartAlarmRange = 15,
            sound = Alarm.Sound.DEFAULT,
        ),
        reminder = Reminder(hour = 23, minute = 0, isEnabled = true),
    )

    private fun viewModel(
        sleepSettingRepository: SleepSettingRepository = FakeSleepSettingRepository(),
        player: RecordingMusicPlayer = RecordingMusicPlayer(),
        audioSystem: AudioSystem = FakeAudioSystem(),
        trackingManager: FakeTrackingManager = FakeTrackingManager(),
        reminderScheduler: BedtimeReminderScheduler = FakeBedtimeReminderScheduler(),
        scope: kotlinx.coroutines.CoroutineScope,
    ) = AlarmViewModel(
        sleepSettingRepository = sleepSettingRepository,
        player = player,
        audioSystem = audioSystem,
        trackingManager = trackingManager,
        settings = MapSettings(),
        reminderScheduler = reminderScheduler,
        scope = scope,
    )

    @Test
    fun `초기화 시 저장된 알람 설정을 state에 반영한다`() = runTest {
        val vm = viewModel(
            sleepSettingRepository = FakeSleepSettingRepository(defaultSetting()),
            scope = backgroundScope,
        )
        runCurrent()

        assertEquals(7, vm.state.value.alarmHour)
        assertEquals(30, vm.state.value.alarmMinute)
        assertTrue(vm.state.value.isAlarmEnabled)
    }

    @Test
    fun `1분 미만 수면에서 알람을 끄면 측정은 끝내고 리포트 없이 홈으로 이동한다`() = runTest {
        val trackingManager = FakeTrackingManager(
            initialState = TrackingContract.State(
                sessionId = "s1",
                elapsedMillis = 59_999L,
            )
        )
        val vm = viewModel(trackingManager = trackingManager, scope = backgroundScope)
        val effects = mutableListOf<AlarmContract.Effect>()
        val collector = backgroundScope.launch { effects += vm.effect.first() }
        runCurrent()

        vm.sendIntent(AlarmContract.Intent.StopAlarm)
        runCurrent()

        assertEquals(listOf<AlarmContract.Effect>(AlarmContract.Effect.NavigateToHome), effects)
        // 예전엔 finish() 없이 홈으로만 가서 측정 서비스·알람이 계속 돌았다.
        assertEquals(1, trackingManager.finishCalls)
        collector.cancel()
    }

    @Test
    fun `1분 이상 수면에서 알람을 끄면 finish가 호출되고 완료된 세션으로 리포트 이동한다`() = runTest {
        val trackingManager = FakeTrackingManager(
            initialState = TrackingContract.State(
                sessionId = "s1",
                musicName = "rain",
                elapsedMillis = 60_000L, // 1분
            ),
            // finish() 호출 시 바로 isFinished=true로 전환되도록 설정한다.
            finishedSessionIdOnFinish = "resolved-s1",
        )
        val vm = viewModel(trackingManager = trackingManager, scope = backgroundScope)
        val effects = mutableListOf<AlarmContract.Effect>()
        val collector = backgroundScope.launch { effects += vm.effect.first() }
        runCurrent()

        vm.sendIntent(AlarmContract.Intent.StopAlarm)
        runCurrent()

        assertEquals(1, trackingManager.finishCalls)
        assertEquals(listOf<AlarmContract.Effect>(AlarmContract.Effect.NavigateToReport("resolved-s1")), effects)
        collector.cancel()
    }

    @Test
    fun `스마트 알람을 켤 때 선택된 범위가 목록에 없으면 첫 값으로 되돌린다`() = runTest {
        val repo = FakeSleepSettingRepository(
            defaultSetting().copy(
                alarm = defaultSetting().alarm.copy(isSmartAlarmEnabled = false, smartAlarmRange = 999)
            )
        )
        val vm = viewModel(sleepSettingRepository = repo, scope = backgroundScope)
        runCurrent()
        assertEquals(999, vm.state.value.selectedSmartAlarmRange)

        vm.sendIntent(AlarmContract.Intent.ToggleSmartAlarm)
        runCurrent()

        assertTrue(vm.state.value.isSmartAlarmEnabled)
        assertEquals(vm.state.value.smartAlarmRangeList.first(), vm.state.value.selectedSmartAlarmRange)
    }

    @Test
    fun `볼륨 변경은 상태를 갱신하고 시스템과 곱한 값으로 플레이어에 적용한다`() = runTest {
        val player = RecordingMusicPlayer()
        val audioSystem = FakeAudioSystem(systemVolume = 0.5f)
        val vm = viewModel(player = player, audioSystem = audioSystem, scope = backgroundScope)
        runCurrent()

        vm.onUserVolumeChange(0.8f)
        runCurrent()

        assertEquals(0.8f, vm.state.value.appVolume)
        assertEquals(0.4f, player.lastVolume) // 0.5 * 0.8
    }

    // ── Fakes ──────────────────────────────────────────────────────────

    private class FakeSleepSettingRepository(
        private val setting: SleepSetting = SleepSetting(
            alarm = Alarm(7, 30, true, false, 15, Alarm.Sound.DEFAULT),
            reminder = Reminder(23, 0, true),
        ),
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

    private class FakeAudioSystem(private val systemVolume: Float = 0.3f) : AudioSystem {
        override fun getSystemAlarmVolume(): Float = systemVolume
        override fun setSystemAlarmVolume(volume: Float) = Unit
        override fun observeVolumeChanges(onChanged: (Float) -> Unit) = Unit
        override fun unregisterVolumeObserver() = Unit
    }

    private class FakeBedtimeReminderScheduler : BedtimeReminderScheduler {
        override fun schedule(hour: Int, minute: Int) = Unit
        override fun cancel() = Unit
    }

    private class RecordingMusicPlayer : MusicPlayer {
        var lastVolume: Float = -1f
        override val isPlaying: Boolean = false
        override suspend fun play(musicName: String, type: SoundType, startSeconds: Int, volume: Float) = Unit
        override suspend fun pause() = Unit
        override suspend fun resume() = Unit
        override suspend fun seek(seconds: Int) = Unit
        override fun stop() = Unit
        override fun setVolume(volume: Float) {
            lastVolume = volume
        }
        override suspend fun loadMusic(musicName: String?) = null
    }

    private class FakeTrackingManager(
        initialState: TrackingContract.State = TrackingContract.State(),
        private val finishedSessionIdOnFinish: String? = null,
    ) : TrackingManager {
        private val _trackingState = MutableStateFlow(initialState)
        override val trackingState = _trackingState.asStateFlow()
        override val wakeAlarmEvent = MutableSharedFlow<String>()
        override val interruptedSessionEvent = MutableSharedFlow<String>()
        var finishCalls = 0

        override fun attachCallbacks(onNotificationUpdate: (String) -> Unit, onRequestStopForeground: () -> Unit) = Unit
        override fun start(sessionId: String, durationMillis: Long, musicName: String?) = Unit
        override fun finish(sessionId: String, musicName: String?) {
            finishCalls++
            _trackingState.update {
                it.copy(isFinished = true, finishedSessionId = finishedSessionIdOnFinish)
            }
        }
        val endTimeUpdates = mutableListOf<Pair<Int, Int>>()
        override fun updateEndTime(hour: Int, minute: Int) {
            endTimeUpdates += hour to minute
        }
        val wakeAlarmToggles = mutableListOf<Boolean>()
        override fun setWakeAlarmEnabled(enabled: Boolean, hour: Int, minute: Int) {
            wakeAlarmToggles += enabled
        }
    }

    @Test
    fun `측정 중 알람을 끄면 지금 세션의 기상 알람도 끈다`() = runTest {
        val tracking = FakeTrackingManager(TrackingContract.State(isTracking = true))
        val vm = viewModel(
            sleepSettingRepository = FakeSleepSettingRepository(defaultSetting()),
            trackingManager = tracking,
            scope = backgroundScope,
        )
        runCurrent()
        vm.sendIntent(AlarmContract.Intent.ToggleAlarm)
        runCurrent()
        assertEquals(listOf(false), tracking.wakeAlarmToggles)
    }

    @Test
    fun `측정 중이 아니면 알람 토글은 설정만 바꾼다`() = runTest {
        val tracking = FakeTrackingManager()
        val vm = viewModel(
            sleepSettingRepository = FakeSleepSettingRepository(defaultSetting()),
            trackingManager = tracking,
            scope = backgroundScope,
        )
        runCurrent()
        vm.sendIntent(AlarmContract.Intent.ToggleAlarm)
        runCurrent()
        assertTrue(tracking.wakeAlarmToggles.isEmpty())
    }

    @Test
    fun `알람 대기 중 알람 시각을 바꾸면 걸려 있는 알람 시각도 바로 바꾼다`() = runTest {
        val tracking = FakeTrackingManager(TrackingContract.State(isTracking = false, isAlarmStandby = true))
        val vm = viewModel(
            sleepSettingRepository = FakeSleepSettingRepository(defaultSetting()),
            trackingManager = tracking,
            scope = backgroundScope,
        )
        runCurrent()
        vm.sendIntent(AlarmContract.Intent.SetAlarmTime(6, 30, enable = true))
        runCurrent()
        assertEquals(listOf(6 to 30), tracking.endTimeUpdates)
    }

    @Test
    fun `알람 대기 중 알람을 끄면 대기 알람도 끈다`() = runTest {
        val tracking = FakeTrackingManager(TrackingContract.State(isTracking = false, isAlarmStandby = true))
        val vm = viewModel(
            sleepSettingRepository = FakeSleepSettingRepository(defaultSetting()),
            trackingManager = tracking,
            scope = backgroundScope,
        )
        runCurrent()
        vm.sendIntent(AlarmContract.Intent.ToggleAlarm)
        runCurrent()
        assertEquals(listOf(false), tracking.wakeAlarmToggles)
    }

    @Test
    fun `측정도 대기도 아니면 알람 시각 변경은 설정만 저장한다`() = runTest {
        val tracking = FakeTrackingManager()
        val vm = viewModel(
            sleepSettingRepository = FakeSleepSettingRepository(defaultSetting()),
            trackingManager = tracking,
            scope = backgroundScope,
        )
        runCurrent()
        vm.sendIntent(AlarmContract.Intent.SetAlarmTime(6, 30, enable = true))
        runCurrent()
        assertTrue(tracking.endTimeUpdates.isEmpty())
    }
}
