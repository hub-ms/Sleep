package com.somniwave.app.ui.music

import com.russhwolf.settings.ObservableSettings
import com.somniwave.app.domain.model.SeedMusic
import com.somniwave.app.domain.premium.PremiumGate
import com.somniwave.app.domain.repository.SleepMusicRepository
import com.somniwave.app.enum_.PredictionStageType
import com.somniwave.app.platform.MusicPlayer
import com.somniwave.app.platform.SoundType
import com.somniwave.app.platform.TrackingManager
import com.somniwave.app.ui.common.AppScopedScreenModel
import com.somniwave.app.util.DateTimeUtil.tickerFlow
import com.somniwave.app.util.PreferencesKeys
import com.somniwave.app.util.qa.QaEvent
import com.somniwave.app.util.qa.QaLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime

@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTime::class)
class MusicViewModel(
    private val settings: ObservableSettings,
    private val musicRepository: SleepMusicRepository,
    private val musicPlayer: MusicPlayer,
    private val trackingManager: TrackingManager,
    private val premiumGate: PremiumGate,
    scope: CoroutineScope? = null,
) : AppScopedScreenModel(scope) {

    private val _state = MutableStateFlow(MusicContract.State())
    val state = _state.asStateFlow()

    private val _intentChannel = Channel<MusicContract.Intent>(Channel.BUFFERED)
    private val _effectChannel = Channel<MusicContract.Effect>(Channel.BUFFERED)
    val effect = _effectChannel.receiveAsFlow()

    private val elapsedSleepMusicSecondsFlow = _state
        .map { Triple(it.isPlaying, it.startTime, it.elapsedSeconds) }
        .distinctUntilChanged()
        .flatMapLatest { (isPlaying, startTime, pausedElapsed) ->
            if (!isPlaying || startTime == null) {
                flowOf(pausedElapsed)
            } else {
                tickerFlow(1000.milliseconds).map {
                    val now = Clock.System.now()
                    val startInstant = startTime.toInstant(TimeZone.currentSystemDefault())
                    (now - startInstant).inWholeSeconds.toInt().coerceAtLeast(0)
                }
            }
        }
        .stateIn(
            scope = modelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 0
        )
    val elapsedSleepMusicSeconds: StateFlow<Int> = elapsedSleepMusicSecondsFlow

    init {
        modelScope.launch {
            _intentChannel.receiveAsFlow().collect { intent ->
                processIntent(intent)
            }
        }
        modelScope.launch {
            trackingManager.trackingState
                .map { it.isTracking to it.currentSleepStageType }
                .distinctUntilChanged()
                .collectLatest { (isTracking, stage) ->
                    if (!isTracking) {
                        _state.update { it.copy(isPlaying = false) }
                        return@collectLatest
                    }

                    // 프리미엄: 수면 단계에 따라 음원 볼륨 자동 조절
                    if (premiumGate.isPremium.value && _state.value.isPlaying && stage != null) {
                        val baseVolume = _state.value.selectedMusic.volume.coerceIn(0.1f, 1f)
                        val targetMultiplier = when (stage) {
                            PredictionStageType.AWAKE -> 1.0f
                            PredictionStageType.N1 -> 0.85f
                            PredictionStageType.N2 -> 0.65f
                            PredictionStageType.REM -> 0.55f
                            PredictionStageType.N3 -> 0.35f
                        }
                        musicPlayer.setVolume((baseVolume * targetMultiplier).coerceIn(0.05f, 1f))
                    }

                    if (!_state.value.isAutoStopEnabled) return@collectLatest
                    if (stage != PredictionStageType.N3) return@collectLatest

                    delay(AUTO_STOP_DEEP_SLEEP_HOLD)
                    sendIntent(MusicContract.Intent.StopPlaying)
                }
        }
        modelScope.launch {
            trackingManager.trackingState
                .map { Triple(it.isTracking, it.musicName, it.trackingStartTime) }
                .distinctUntilChanged()
                .collect { (isTracking, musicName, startedAt) ->
                    if (!isTracking || musicName == null) return@collect
                    _state.update { s ->
                        if (s.isPlaying) s
                        else s.copy(
                            isPlaying = true,
                            startTime = startedAt,
                            elapsedSeconds = 0,
                            remainingSeconds = s.remainingSeconds ?: s.timerMinutes?.let { m -> m * 60 },
                        )
                    }
                }
        }
        musicPlayer.sleepMusicPlayingFlow?.let { playingFlow ->
            modelScope.launch {
                playingFlow.collectLatest { playing ->
                    if (playing) return@collectLatest
                    delay(PLAYER_STOP_SYNC_GRACE)
                    if (!playingFlow.value && _state.value.isPlaying) {
                        val elapsed = elapsedSleepMusicSeconds.value
                        _state.update { it.copy(isPlaying = false, elapsedSeconds = elapsed) }
                    }
                }
            }
        }
        modelScope.launch {
            tickerFlow(1.seconds).collect {
                val currentState = _state.value
                if (currentState.isPlaying && currentState.remainingSeconds != null) {
                    val nextSeconds = (currentState.remainingSeconds - 1).coerceAtLeast(0)

                    if (nextSeconds == 0) {
                        QaLog.log(
                            QaEvent.MUSIC_TIMER, "event" to "fired", "timerMin" to currentState.timerMinutes,
                            "music" to currentState.selectedMusic.musicName, "action" to "stop_playing",
                        )
                        sendIntent(MusicContract.Intent.StopPlaying)
                        _state.update { it.copy(timerMinutes = null, remainingSeconds = null) }
                    } else {
                        _state.update { it.copy(remainingSeconds = nextSeconds) }
                    }
                }
            }
        }
        _state.update {
            it.copy(
                isAutoStopEnabled = settings.getBoolean(
                    PreferencesKeys.SleepMusic.AUTO_STOP_ENABLED, true
                ),
                isMusicEnabled = settings.getBoolean(PreferencesKeys.SleepMusic.MUSIC_ENABLED, true),
            )
        }
        loadMusicList()
        restoreLastPlayedMusic()
    }

    fun sendIntent(intent: MusicContract.Intent) {
        modelScope.launch {
            _intentChannel.send(intent)
        }
    }

    private suspend fun processIntent(intent: MusicContract.Intent) {
        when (intent) {
            is MusicContract.Intent.SetTimer -> {
                QaLog.log(
                    QaEvent.MUSIC_TIMER, "event" to "set", "timerMin" to intent.minutes,
                    "expectedStopAt" to intent.minutes?.let { Clock.System.now().toEpochMilliseconds() + it * 60_000L },
                )
                _state.update {
                    it.copy(
                        timerMinutes = intent.minutes,
                        remainingSeconds = intent.minutes?.let { m -> m * 60 },
                        isAutoStopEnabled = false
                    )
                }
                settings.putBoolean(PreferencesKeys.SleepMusic.AUTO_STOP_ENABLED, false)
            }
            is MusicContract.Intent.SetAutoStopTimer -> {
                QaLog.log(QaEvent.MUSIC_TIMER, "event" to "auto_stop_mode")
                settings.putBoolean(PreferencesKeys.SleepMusic.AUTO_STOP_ENABLED, true)
                _state.update {
                    it.copy(
                        timerMinutes = null,
                        remainingSeconds = null,
                        isAutoStopEnabled = true
                    )
                }
            }
            is MusicContract.Intent.SetMusicEnabled -> {
                settings.putBoolean(PreferencesKeys.SleepMusic.MUSIC_ENABLED, intent.enabled)
                _state.update { it.copy(isMusicEnabled = intent.enabled) }
                if (!intent.enabled) processIntent(MusicContract.Intent.StopPlaying)
            }
            is MusicContract.Intent.MusicSelected -> {
                val music = intent.music
                if (music != null && !premiumGate.canPlay(music)) {
                    _effectChannel.send(MusicContract.Effect.NavigateToPaywall)
                    return
                }
                if (music == null) {
                    musicPlayer.stop()
                    _state.update {
                        it.copy(
                            selectedMusic = defaultSelection(it.musicList),
                            isPlaying = false,
                            startTime = null,
                            elapsedSeconds = 0
                        )
                    }
                    settings.putBoolean(PreferencesKeys.SleepMusic.WAS_PLAYING, false)
                    return
                }

                val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
                if (!_state.value.isMusicEnabled) {
                    settings.putBoolean(PreferencesKeys.SleepMusic.MUSIC_ENABLED, true)
                }
                _state.update {
                    it.copy(
                        isMusicEnabled = true,
                        selectedMusic = music,
                        isPlaying = intent.isAutoPlay,
                        startTime = if (intent.isAutoPlay) now else null,
                        elapsedSeconds = 0,
                        remainingSeconds = if (intent.isAutoPlay) it.timerMinutes?.let { m -> m * 60 }
                        else it.remainingSeconds,
                    )
                }

                // 선택한 음원은 재생 여부와 관계없이 다음 실행에서도 유지한다.
                // 리포트의 '오늘 밤 수면 유도 음악으로 설정'은 즉시 재생하지 않고 선택만 저장한다.
                settings.putString(PreferencesKeys.SleepMusic.LAST_PLAYED_MUSIC_NAME, music.musicName)
                settings.putInt(PreferencesKeys.SleepMusic.LAST_PLAYED_POSITION_SECONDS, 0)
                settings.putBoolean(PreferencesKeys.SleepMusic.WAS_PLAYING, intent.isAutoPlay)

                if (intent.isAutoPlay) {
                    musicPlayer.loadMusic(music.musicName)
                    musicPlayer.play(music.musicName, type = SoundType.SLEEP, startSeconds = 0)
                } else {
                    musicPlayer.stop()
                }
            }
            is MusicContract.Intent.TogglePlaying -> {
                val currentIsPlaying = state.value.isPlaying
                if (!currentIsPlaying && !premiumGate.canPlay(state.value.selectedMusic)) {
                    _effectChannel.send(MusicContract.Effect.NavigateToPaywall)
                    return
                }
                val currentElapsed = elapsedSleepMusicSeconds.value
                val currentMusic = state.value.selectedMusic.musicName

                if (currentIsPlaying) {
                    _state.update {
                        it.copy(
                            isPlaying = false,
                            elapsedSeconds = currentElapsed,
                        )
                    }
                    musicPlayer.pause()

                    settings.putBoolean(PreferencesKeys.SleepMusic.WAS_PLAYING, false)
                    settings.putInt(PreferencesKeys.SleepMusic.LAST_PLAYED_POSITION_SECONDS, currentElapsed)
                } else {
                    val pausedAt = state.value.elapsedSeconds
                    val now = Clock.System.now()
                    val adjustedStartTime = now.minus(pausedAt.seconds).toLocalDateTime(TimeZone.currentSystemDefault())

                    _state.update {
                        it.copy(
                            isPlaying = true,
                            startTime = adjustedStartTime,
                            remainingSeconds = it.remainingSeconds
                                ?: it.timerMinutes?.let { m -> m * 60 },
                        )
                    }
                    musicPlayer.play(currentMusic, type = SoundType.SLEEP, startSeconds = 0)

                    settings.putBoolean(PreferencesKeys.SleepMusic.WAS_PLAYING, true)
                    settings.putInt(PreferencesKeys.SleepMusic.LAST_PLAYED_POSITION_SECONDS, pausedAt)
                }
            }
            is MusicContract.Intent.StopPlaying -> {
                if (state.value.isPlaying) {
                    val currentElapsed = elapsedSleepMusicSeconds.value
                    _state.update { it.copy(isPlaying = false, elapsedSeconds = currentElapsed) }
                    settings.putBoolean(PreferencesKeys.SleepMusic.WAS_PLAYING, false)
                    settings.putInt(
                        PreferencesKeys.SleepMusic.LAST_PLAYED_POSITION_SECONDS,
                        currentElapsed
                    )
                }
                musicPlayer.pause()
            }
            is MusicContract.Intent.ToggleFavorite -> {
                val targetMusic = intent.music
                if (!premiumGate.canPlay(targetMusic)) {
                    _effectChannel.send(MusicContract.Effect.NavigateToPaywall)
                    return
                }
                modelScope.launch {
                    musicRepository.toggleFavorite(targetMusic.musicName)
                }
                _state.update { s ->
                    val newList = s.musicList.map { m ->
                        if (m.musicName == targetMusic.musicName) m.copy(isFavorite = !m.isFavorite)
                        else m
                    }
                    val newSelected = if (s.selectedMusic.musicName == targetMusic.musicName) {
                        s.selectedMusic.copy(isFavorite = !s.selectedMusic.isFavorite)
                    } else s.selectedMusic
                    s.copy(musicList = newList, selectedMusic = newSelected)
                }
            }
        }
    }

    private fun restoreLastPlayedMusic() {
        modelScope.launch {
            premiumGate.awaitResolved()
            val lastName = settings.getStringOrNull(
                PreferencesKeys.SleepMusic.LAST_PLAYED_MUSIC_NAME
            ) ?: return@launch
            val music = musicRepository.getMusicByMusicName(lastName) ?: return@launch
            if (!premiumGate.canPlay(music)) {
                settings.putBoolean(PreferencesKeys.SleepMusic.WAS_PLAYING, false)
                return@launch
            }
            val wasPlaying = settings.getBoolean(PreferencesKeys.SleepMusic.WAS_PLAYING, false)
            val position = settings.getInt(
                PreferencesKeys.SleepMusic.LAST_PLAYED_POSITION_SECONDS, 0
            )

            if (musicPlayer.isPlaying) return@launch

            musicPlayer.loadMusic(music.musicName)
            if (wasPlaying) {
                musicPlayer.seek(position)
                musicPlayer.play(
                    musicName = music.musicName,
                    type = SoundType.SLEEP,
                    startSeconds = position,
                )
            }
            _state.update {
                it.copy(
                    selectedMusic = music,
                    isPlaying = wasPlaying,
                    elapsedSeconds = position,
                    startTime = if (wasPlaying) nowMinusSeconds(position) else null,
                )
            }
        }
    }

    private fun nowMinusSeconds(seconds: Int) =
        Clock.System.now().minus(seconds.seconds)
            .toLocalDateTime(TimeZone.currentSystemDefault())

    private fun loadMusicList() {
        modelScope.launch {
            musicRepository.getAllMusic().collect { musicList ->
                QaLog.log(
                    QaEvent.MUSIC_PLAYER, "event" to "list_loaded", "count" to musicList.size,
                    "premiumTracks" to musicList.count { it.isPremium },
                    "withoutTitle" to musicList.count { it.title.isBlank() },
                    "withoutImage" to musicList.count { it.imageName.isBlank() },
                )
                _state.update { s ->
                    s.copy(
                        musicList = musicList,
                        selectedMusic = musicList.firstOrNull { it.musicName == s.selectedMusic.musicName }
                            ?: s.selectedMusic,
                    )
                }
            }
        }
    }

    private fun defaultSelection(musicList: List<SeedMusic>): SeedMusic =
        musicList.firstOrNull { it.musicName == MusicContract.DEFAULT_MUSIC.musicName }
            ?: MusicContract.DEFAULT_MUSIC

    private companion object {
        val AUTO_STOP_DEEP_SLEEP_HOLD = 90.seconds
        val PLAYER_STOP_SYNC_GRACE = 3.seconds
    }
}
