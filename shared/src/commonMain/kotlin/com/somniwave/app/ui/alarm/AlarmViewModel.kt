package com.somniwave.app.ui.alarm

import kotlinx.coroutines.flow.StateFlow
import com.somniwave.app.ui.common.AppScopedScreenModel
import com.somniwave.app.ui.tracking.isTooShortForReport
import com.russhwolf.settings.ObservableSettings
import com.somniwave.app.domain.repository.SleepSettingRepository
import com.somniwave.app.platform.AudioSystem
import com.somniwave.app.platform.BedtimeReminderScheduler
import com.somniwave.app.platform.MusicPlayer
import com.somniwave.app.platform.SoundType
import com.somniwave.app.platform.TrackingManager
import com.somniwave.app.util.PreferencesKeys.Settings.KEY_REMINDER_ENABLED
import com.somniwave.app.util.PreferencesKeys.Settings.KEY_REMINDER_HOUR
import com.somniwave.app.util.PreferencesKeys.Settings.KEY_REMINDER_MINUTE
import com.somniwave.app.util.PreferencesKeys.Onboarding
import io.github.aakira.napier.Napier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds
import com.somniwave.app.util.qa.QaEvent
import com.somniwave.app.util.qa.QaLog

/**
 * 알람·취침 알림 설정과 기상 알람 끄기를 담당하는 ViewModel. 설정은 로컬 DB에 바로 저장하고,
 * 측정 중 알람 시각을 바꾸면 측정 관리자에도 알린다.
 */
class AlarmViewModel(
    private val sleepSettingRepository: SleepSettingRepository,
    private val player: MusicPlayer,
    private val audioSystem: AudioSystem,
    private val trackingManager: TrackingManager,
    private val settings: ObservableSettings,
    private val reminderScheduler: BedtimeReminderScheduler,
    scope: CoroutineScope? = null,
    /** [com.somniwave.app.LaunchFeatures.smartAlarm]. */
    private val smartAlarmAvailable: Boolean = true,
    /** 스마트 알람은 프리미엄 전용. null(테스트)이면 제한하지 않는다. */
    private val isPremium: StateFlow<Boolean>? = null,
)  : AppScopedScreenModel(scope) {
    private val _state = MutableStateFlow(AlarmContract.State())
    val state = _state.asStateFlow()

    // 버퍼가 없으면 수집자가 없는 순간의 emit 이 영원히 멈춘다. 화면 전환 중에는
    // 수집자가 잠깐 사라지므로 한 칸은 남겨 둔다.
    private val _effect = MutableSharedFlow<AlarmContract.Effect>(extraBufferCapacity = 1)
    val effect = _effect.asSharedFlow()

    private val _intentChannel = Channel<AlarmContract.Intent>(Channel.BUFFERED)

    private val isUserChangingVolume = MutableStateFlow(false)
    private var lastCycle: Int? = null

    init {
        Napier.i("AlarmViewModel initialized")
        // 무료 사용자는 스마트 알람을 쓸 수 없다. 구독이 끝났거나 무료 상태로 켜져 있던 값은 저장소에서도 꺼서
        // 측정 엔진(performStart 가 저장된 설정을 읽음)이 정시 알람만 울리게 한다.
        isPremium?.let { premium ->
            modelScope.launch {
                premium.collect { isPremiumUser ->
                    _state.update { it.copy(isSmartAlarmLocked = !isPremiumUser) }
                    if (!isPremiumUser && sleepSettingRepository.observeSettings().first().alarm.isSmartAlarmEnabled) {
                        _state.update { it.copy(isSmartAlarmEnabled = false) }
                        sleepSettingRepository.updateSmartAlarmEnabled(false)
                    }
                }
            }
        }
        modelScope.launch {
            val savedSleepSetting = sleepSettingRepository.observeSettings().first()
            _state.update {
                it.copy(
                    alarmHour = savedSleepSetting.alarm.hour,
                    alarmMinute = savedSleepSetting.alarm.minute,
                    isAlarmEnabled = savedSleepSetting.alarm.isEnabled,
                    isSmartAlarmEnabled = smartAlarmAvailable && savedSleepSetting.alarm.isSmartAlarmEnabled,
                    isSmartAlarmAvailable = smartAlarmAvailable,
                    selectedSmartAlarmRange = savedSleepSetting.alarm.smartAlarmRange,
                    // 예전에는 저장된 소리를 읽지 않아 다시 들어오면 늘 첫 소리(새소리)가 선택돼 보였다.
                    selectedAlarmSound = it.alarmSounds.firstOrNull { s -> s.id == savedSleepSetting.alarm.sound.id }
                        ?: it.selectedAlarmSound,
                    isVibrationEnabled = savedSleepSetting.alarm.sound.vibrate,
                    appVolume = if (savedSleepSetting.alarm.sound.vibrate) 0f
                    else savedSleepSetting.alarm.sound.volume.coerceIn(
                        AlarmContract.MIN_ALARM_VOLUME,
                        1f,
                    ),
                    systemVolume = audioSystem.getSystemAlarmVolume()
                )
            }
            // 온보딩에서 고른 목표 기상 시각은 사용자가 앱에서 알람을 조정하기 전에 최초 한 번만 반영한다.
            // 이후 실행에서는 기존 알람 설정을 존중해 사용자가 바꾼 시각을 덮어쓰지 않는다.
            if (!settings.getBoolean(Onboarding.TARGET_WAKE_TIME_APPLIED, false)) {
                val preferredTime = settings
                    .getStringOrNull(Onboarding.surveyAnswerKey("target_wake_time"))
                    ?.split(":")
                val preferredHour = preferredTime?.getOrNull(0)?.toIntOrNull()?.takeIf { it in 0..23 }
                val preferredMinute = preferredTime?.getOrNull(1)?.toIntOrNull()?.takeIf { it in 0..59 }
                if (preferredHour != null && preferredMinute != null) {
                    updateAlarmTime(preferredHour, preferredMinute)
                    _state.update { it.copy(alarmHour = preferredHour, alarmMinute = preferredMinute) }
                }
                settings.putBoolean(Onboarding.TARGET_WAKE_TIME_APPLIED, true)
            }
        }
        run {
            val isReminderEnabled = settings.getBoolean(KEY_REMINDER_ENABLED, true)
            val reminderHour = settings.getInt(KEY_REMINDER_HOUR, 23)
            val reminderMinute = settings.getInt(KEY_REMINDER_MINUTE, 0)
            _state.update {
                it.copy(
                    isReminderEnabled = isReminderEnabled,
                    reminderHour = reminderHour,
                    reminderMinute = reminderMinute
                )
            }
            if (isReminderEnabled) {
                reminderScheduler.schedule(reminderHour, reminderMinute)
            } else {
                reminderScheduler.cancel()
            }
        }
        audioSystem.observeVolumeChanges { systemVolume ->
            if (isUserChangingVolume.value) return@observeVolumeChanges

            val currentAppVolume = _state.value.appVolume
            if (currentAppVolume != systemVolume) {
                _state.update { it.copy(systemVolume = systemVolume) }
                // 🐛 버그 수정: 플레이어는 수면 음악과 공유된다. 알람이 울리지 않을 때도 볼륨을
                // 덮어써서, 측정 중 시스템 음량이 바뀌면 수면 음악 볼륨이 엉뚱한 값으로 바뀌었다.
                val s = _state.value
                if (s.isAlarmPlaying || s.isAlarmPreviewPlaying) {
                    player.setVolume(systemVolume * currentAppVolume)
                }
            }
        }
        modelScope.launch {
            _intentChannel.receiveAsFlow().collect { intent ->
                Napier.d(tag = "AlarmVM", message = "Received intent: $intent")
                processIntent(intent)
            }
        }
    }

    /** 화면 동작을 받아 순서대로 처리한다. */
    fun sendIntent(intent: AlarmContract.Intent) {
        modelScope.launch {
            _intentChannel.send(intent)
        }
    }

    /** 인텐트 하나를 처리한다. */
    private suspend fun processIntent(intent: AlarmContract.Intent) {
        when (intent) {
            is AlarmContract.Intent.ToggleAlarm -> {
                val newStatus = !_state.value.isAlarmEnabled
                _state.update { it.copy(isAlarmEnabled = newStatus) }
                sleepSettingRepository.updateAlarmEnabled(newStatus)
                // 측정 중이거나 알람 대기 중이면 지금 걸린 기상 알람에도 바로 반영한다(예약·백업 알람 포함).
                if (hasLiveWakeAlarm()) {
                    trackingManager.setWakeAlarmEnabled(newStatus, _state.value.alarmHour, _state.value.alarmMinute)
                }
            }
            is AlarmContract.Intent.SetAlarmTime -> {
                val turnOn = intent.enable && !_state.value.isAlarmEnabled
                _state.update { it.copy(alarmHour = intent.hour, alarmMinute = intent.minute) }
                lastCycle = null
                updateAlarmTime(hour = intent.hour, minute = intent.minute)
                if (turnOn) {
                    _state.update { it.copy(isAlarmEnabled = true) }
                    sleepSettingRepository.updateAlarmEnabled(true)
                    if (hasLiveWakeAlarm()) {
                        trackingManager.setWakeAlarmEnabled(true, intent.hour, intent.minute)
                    }
                }
            }
            is AlarmContract.Intent.ChangeAlarmHour -> {
                _state.update {
                    it.copy(alarmHour = intent.hour)
                }
                lastCycle = null
                updateAlarmTime(
                    hour = intent.hour,
                    minute = _state.value.alarmMinute
                )
            }
            is AlarmContract.Intent.ChangeAlarmMinute -> {
                val finalHour = calculateHour(
                    currentHour = _state.value.alarmHour,
                    globalIndex = intent.globalIndex
                )
                _state.update {
                    it.copy(
                        alarmHour = finalHour,
                        alarmMinute = intent.minute
                    )
                }
                updateAlarmTime(
                    hour = finalHour,
                    minute = intent.minute
                )
            }
            is AlarmContract.Intent.ChangeReminderHour -> {
                _state.update {
                    it.copy(reminderHour = intent.hour)
                }
                lastCycle = null
                updateReminderTime(
                    hour = intent.hour,
                    minute = _state.value.reminderMinute
                )
            }
            is AlarmContract.Intent.ChangeReminderMinute -> {
                val finalHour = calculateHour(
                    currentHour = _state.value.reminderHour,
                    globalIndex = intent.globalIndex
                )
                _state.update {
                    it.copy(
                        reminderHour = finalHour,
                        reminderMinute = intent.minute
                    )
                }
                updateReminderTime(
                    hour = finalHour,
                    minute = intent.minute
                )
            }

            is AlarmContract.Intent.SelectAlarmSound -> {
                _state.update {
                    it.copy(
                        selectedAlarmSound = intent.sound,
                        isAlarmPreviewPlaying = true
                    )
                }
                // 목록의 소리는 음량이 0.8 고정이다. 사용자가 고른 음량·진동을 덮어쓰지 않게 현재 값으로 저장한다.
                saveSound()

                val finalVolume = _state.value.systemVolume * _state.value.appVolume

                player.stop()
                player.setVolume(finalVolume)
                player.play(intent.sound.id, type = SoundType.ALARM)
            }

            is AlarmContract.Intent.StopAlarmPreview -> {
                player.stop()
                _state.update { it.copy(isAlarmPreviewPlaying = false) }
            }

            is AlarmContract.Intent.StopAlarm -> {
                val trackingSnapshot = trackingManager.trackingState.value
                val currentSessionId = trackingSnapshot.sessionId ?: ""
                val currentMusicName = trackingSnapshot.musicName

                // 알람 대기 모드: 측정·리포트 저장은 이미 끝났고 알람만 남아 있었다. 끄고 홈으로 간다.
                if (trackingSnapshot.isAlarmStandby) {
                    _state.update { it.copy(isAlarmPlaying = false) }
                    QaLog.log(QaEvent.ALARM_STOP, "sessionId" to currentSessionId, "next" to "home_standby")
                    trackingManager.stopStandbyAlarm()
                    _effect.emit(AlarmContract.Effect.NavigateToHome)
                    return
                }

                // 예전에는 이 클래스의 _trackingState(어디서도 쓰기가 일어나지 않던 죽은 필드)를 읽어
                // 항상 기본값 23:00~07:00, 즉 8시간 고정으로 계산했다. 그 탓에 아래 단축 수면 분기가
                // 한 번도 발동하지 못하고 짧게 끝난 세션까지 리포트로 보냈다.
                // 측정 화면과 같은 기준인 실제 경과 시간을 쓴다.


                _state.update {
                    it.copy(isAlarmPlaying = false)
                }
                QaLog.log(
                    QaEvent.ALARM_STOP, "sessionId" to currentSessionId,
                    "elapsedMin" to trackingSnapshot.elapsedMillis / 60_000,
                    "next" to if (isTooShortForReport(trackingSnapshot.elapsedMillis)) "home_too_short" else "report",
                )

                if (isTooShortForReport(trackingSnapshot.elapsedMillis)) {
                    // 🐛 버그 수정: 예전에는 기준 시간 미만이면 finish() 없이 홈으로만 가서, 측정 서비스·센서·
                    // 알람 소리가 계속 돌았다. 측정은 끝내되(매니저가 짧은 세션은 저장 없이 정리한다)
                    // 리포트로 보내지 않고 홈으로 간다.
                    trackingManager.finish(currentSessionId, currentMusicName)
                    _effect.emit(AlarmContract.Effect.NavigateToHome)
                    return
                }

                trackingManager.finish(currentSessionId, currentMusicName)
                val finishedState = withTimeoutOrNull(10_000L.milliseconds) {
                    trackingManager.trackingState.first { it.isFinished }
                }
                // 🐛 버그 수정: 분석 결과와 상관없이 finish() 호출 전 sessionId를 그대로 넘겨서,
                // 분석이 실패해 DB에 저장되지 않은 세션으로 이동한 뒤 리포트 화면이 10초간
                // 재시도만 하다 최신 세션으로 대체되는 낭비가 있었다. 분석이 끝난 뒤의 실제
                // 결과(finishedSessionId, 실패 시 null)를 쓴다. 타임아웃으로 끝내 결과를 못
                // 받았을 때만 원래 sessionId로 최선 추정한다.
                val resolvedSessionId = if (finishedState != null) finishedState.finishedSessionId
                    else currentSessionId.ifBlank { null }
                _effect.emit(AlarmContract.Effect.NavigateToReport(resolvedSessionId))
            }

            is AlarmContract.Intent.ToggleVibration -> {
                val s = _state.value
                if (s.isVibrationEnabled) {
                    _state.update { it.copy(isVibrationEnabled = false, appVolume = volumeBeforeVibration) }
                } else {
                    volumeBeforeVibration = s.appVolume.coerceAtLeast(AlarmContract.MIN_ALARM_VOLUME)
                    _state.update { it.copy(isVibrationEnabled = true, appVolume = 0f) }
                }
                if (_state.value.isAlarmPreviewPlaying) player.setVolume(_state.value.systemVolume * _state.value.appVolume)
                saveSound()
            }

            is AlarmContract.Intent.ChangeVolume -> {
                if (_state.value.isVibrationEnabled) return
                onUserVolumeChange(intent.volume)
            }

            is AlarmContract.Intent.ToggleSmartAlarm -> {
                if (!smartAlarmAvailable) return
                if (_state.value.isSmartAlarmLocked) {
                    _effect.tryEmit(AlarmContract.Effect.NavigateToPaywall)
                    return
                }
                val newStatus = !_state.value.isSmartAlarmEnabled
                val currentRange = _state.value.selectedSmartAlarmRange
                // 🐛 버그 수정: SleepSettingLocalMapper.toDomain()이 꺼진 상태에서는
                // smartAlarmRange를 0으로 지워 버려서, 처음 켤 때 선택값이 0(목록에 없는
                // 값)이 되어 SegmentedControl에 아무것도 선택되지 않은 것처럼 보였다.
                // 켜는 순간 유효하지 않은 값이면 목록의 첫 값(15분)으로 되돌린다.
                val validRange = if (newStatus && currentRange !in _state.value.smartAlarmRangeList) {
                    _state.value.smartAlarmRangeList.first()
                } else {
                    currentRange
                }
                _state.update {
                    it.copy(isSmartAlarmEnabled = newStatus, selectedSmartAlarmRange = validRange)
                }
                sleepSettingRepository.updateSmartAlarmEnabled(newStatus)
                if (validRange != currentRange) {
                    sleepSettingRepository.updateSmartAlarmRange(validRange)
                }
                trackingManager.setSmartAlarm(newStatus, validRange)
            }

            is AlarmContract.Intent.SelectSmartAlarmRange -> {
                val range = intent.range.coerceIn(15, 60)
                _state.update { it.copy(selectedSmartAlarmRange = range) }
                sleepSettingRepository.updateSmartAlarmRange(range)
                trackingManager.setSmartAlarm(_state.value.isSmartAlarmEnabled, range)
            }
            is AlarmContract.Intent.SetBedtimeReminder -> {
                settings.putBoolean(KEY_REMINDER_ENABLED, true)
                _state.update {
                    it.copy(reminderHour = intent.hour, reminderMinute = intent.minute, isReminderEnabled = true)
                }
                lastCycle = null
                updateReminderTime(hour = intent.hour, minute = intent.minute)
            }
            is AlarmContract.Intent.ToggleSleepReminder -> {
                settings.putBoolean(KEY_REMINDER_ENABLED, intent.enabled)
                _state.update { it.copy(isReminderEnabled = intent.enabled) }
                if (intent.enabled) {
                    reminderScheduler.schedule(_state.value.reminderHour, _state.value.reminderMinute)
                } else {
                    reminderScheduler.cancel()
                }
            }
        }
    }
    /** 분 피커가 한 바퀴(12칸) 넘어갈 때마다 시를 하나 올리거나 내린다. */
    private fun calculateHour(
        currentHour: Int,
        globalIndex: Int
    ): Int {
        val newCycle = globalIndex / 12
        val prevCycle = lastCycle
        lastCycle = newCycle
        if (prevCycle == null) return currentHour
        val diff = newCycle - prevCycle
        return (currentHour + diff + 24) % 24
    }
    /**
     * 지금 걸려 있는 기상 알람이 있는지 — 측정 중이거나, 측정은 끝났지만 알람만 기다리는 대기 모드.
     * 이때 설정 화면에서 바꾼 알람 시각·켜고 끄기는 저장만 하지 않고 걸린 알람에도 즉시 반영한다.
     */
    private fun hasLiveWakeAlarm(): Boolean =
        trackingManager.trackingState.value.let { it.isTracking || it.isAlarmStandby }

    /** 알람 시각을 저장하고, 측정 중이거나 알람 대기 중이면 걸려 있는 기상 알람 시각도 바꾼다. */
    private suspend fun updateAlarmTime(
        hour: Int,
        minute: Int
    ) {
        sleepSettingRepository.updateAlarmTime(hour, minute)
        val live = hasLiveWakeAlarm()
        QaLog.log(QaEvent.ALARM_SCHEDULE, "kind" to "alarm_setting", "hour" to hour, "minute" to minute, "reschedulesActiveSession" to live)
        if (live) trackingManager.updateEndTime(hour, minute)
    }
    /** 취침 알림 시각을 저장하고, 켜져 있으면 다시 예약한다. */
    private suspend fun updateReminderTime(
        hour: Int,
        minute: Int
    ) {
        sleepSettingRepository.updateReminderTime(hour, minute)
        if (_state.value.isReminderEnabled) reminderScheduler.schedule(hour, minute)
    }
    /** 사용자가 슬라이더로 음량을 바꿨다. 잠시 시스템 음량 변경 알림을 무시해 슬라이더가 되튀지 않게 한다. */
    fun onUserVolumeChange(volume: Float) {
        val boundedVolume = volume.coerceIn(AlarmContract.MIN_ALARM_VOLUME, 1f)
        isUserChangingVolume.value = true
        _state.update { it.copy(appVolume = boundedVolume) }
        applyVolume()
        modelScope.launch {
            delay(300.milliseconds)
            isUserChangingVolume.value = false
        }
        // 예전에는 슬라이더 값을 어디에도 저장하지 않아, 실제 알람은 늘 목록의 기본 음량(0.8)으로 울렸다.
        volumeSaveJob?.cancel()
        volumeSaveJob = modelScope.launch {
            delay(400.milliseconds)
            saveSound()
        }
    }

    private var volumeSaveJob: Job? = null
    private var volumeBeforeVibration: Float = 0.8f

    /** 고른 소리 + 현재 음량 + 진동 여부를 한 번에 저장한다(측정 엔진이 알람을 울릴 때 이 값을 읽는다). */
    private suspend fun saveSound() {
        val s = _state.value
        sleepSettingRepository.updateSound(
            s.selectedAlarmSound.copy(volume = s.appVolume, vibrate = s.isVibrationEnabled)
        )
    }

    /** 시스템 음량 × 앱 음량을 플레이어에 적용한다. */
    private fun applyVolume() {
        val system = _state.value.systemVolume
        val app = _state.value.appVolume
        val final = system * app
        player.setVolume(final)
        syncSystemVolumeIfNeeded(system)
    }

    /** 시스템 알람 음량을 맞춘다. */
    private fun syncSystemVolumeIfNeeded(systemVolume: Float) {
        audioSystem.setSystemAlarmVolume(systemVolume)
    }

    override fun onDispose() {
        player.stop()
        super.onDispose()
    }
}
