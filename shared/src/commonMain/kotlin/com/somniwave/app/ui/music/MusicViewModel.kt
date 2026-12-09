package com.somniwave.app.ui.music

import com.somniwave.app.enum_.PredictionStageType
import com.somniwave.app.ui.common.AppScopedScreenModel
import com.russhwolf.settings.ObservableSettings
import com.somniwave.app.platform.MusicPlayer
import kotlinx.coroutines.flow.combine
import com.somniwave.app.domain.model.SeedMusic
import com.somniwave.app.domain.repository.SleepMusicRepository
import com.somniwave.app.domain.premium.PremiumGate
import com.somniwave.app.platform.SoundType
import com.somniwave.app.platform.TrackingManager
import com.somniwave.app.util.DateTimeUtil.tickerFlow
import com.somniwave.app.util.PreferencesKeys
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import com.somniwave.app.util.qa.QaEvent
import com.somniwave.app.util.qa.QaLog

/** 수면 음악 재생·타이머를 담당하는 ViewModel. 마지막 재생 상태를 저장해 앱을 다시 열어도 이어 간다. */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTime::class)
class MusicViewModel(
    private val settings: ObservableSettings,
    private val musicRepository: SleepMusicRepository,
    private val musicPlayer: MusicPlayer,
    private val trackingManager: TrackingManager,
    private val premiumGate: PremiumGate,
    scope: CoroutineScope? = null,
    /** 모노럴비트 레이어 엔진. 없으면(데스크톱·테스트) 기능을 숨긴다. */
)  : AppScopedScreenModel(scope) {

    private val _state = MutableStateFlow(MusicContract.State())
    val state = _state.asStateFlow()

    private val _intentChannel = Channel<MusicContract.Intent>(Channel.BUFFERED)
    private val _effectChannel = Channel<MusicContract.Effect>(Channel.BUFFERED)
    val effect = _effectChannel.receiveAsFlow()
    private val elapsedSleepMusicSecondsFlow = _state
        // 키의 첫 원소가 State 전체였다. 그러면 distinctUntilChanged 가 사실상 아무것도 막지
        // 못해 remainingSeconds 가 1초마다 바뀔 때마다(그리고 musicList 가 다시 흐를 때마다)
        // flatMapLatest 가 ticker 를 통째로 재생성했고, 초 경계가 매번 다시 앵커링돼
        // 표시되는 초가 건너뛰거나 멈춘 것처럼 보였다. 실제로 ticker 수명을 가르는 값만 본다.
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
            // 예전에는 trackingState 전체를 받았다. 그 상태는 elapsedMillis 때문에 1초마다
            // 바뀌므로, 잠들었다는 판정이 한 번만 나와도 3초 만에 연속 3회가 채워져
            // 디바운스가 사실상 없는 것과 같았다. 단계가 실제로 바뀔 때만 받는다.
            //
            // 그런데 그걸 고치면서 **횟수를 세게** 만든 것이 또 다른 버그였다.
            // distinctUntilChanged 는 같은 값을 걸러내므로 30초마다 오는 연속 N3 가 한 번의
            // 방출로 합쳐진다. 즉 "연속 3회"를 채우려면 N3 → 다른 단계 → N3 → 다른 단계 → N3
            // 처럼 **깊은 잠에 세 번 따로 들어가야** 했고, 밤새 깊게 자도 음악이 꺼지지 않았다.
            //
            // 셀 것은 횟수가 아니라 지속 시간이다. collectLatest 를 쓰면 단계가 바뀌는 순간
            // 이전 블록이 취소되므로, 대기 중이던 타이머도 같이 사라진다.
            trackingManager.trackingState
                .map { it.isTracking to it.currentSleepStageType }
                .distinctUntilChanged()
                .collectLatest { (isTracking, stage) ->
                    if (!isTracking) {
                        _state.update { it.copy(isPlaying = false) }
                        return@collectLatest
                    }
                    if (!_state.value.isAutoStopEnabled) return@collectLatest
                    if (stage != PredictionStageType.N3) return@collectLatest

                    delay(AUTO_STOP_DEEP_SLEEP_HOLD)
                    // 깊은 잠이 유지됐으니 음악은 제 역할을 다했다. 자동 모드 자체는 유지해
                    // 다음 측정에서도 같은 방식으로 동작하게 둔다.
                    sendIntent(MusicContract.Intent.StopPlaying)
                }
        }
        // 측정 중 음악은 AndroidTrackingManager 가 MusicViewModel 을 거치지 않고 직접 튼다.
        // 그래서 isPlaying 이 false 로 남아 카드의 경과 시간이 00:00 에 얼어붙고 종료 타이머도
        // 영영 발동하지 않았다. 측정 상태를 보고 "지금 음악이 울리고 있다"는 사실을 되돌려 받는다.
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
                            // 측정 시작도 재생 시작이므로 선택해 둔 종료 타이머를 건다.
                            remainingSeconds = s.remainingSeconds ?: s.timerMinutes?.let { m -> m * 60 },
                        )
                    }
                }
        }
        // 🐛 버그 수정: 화면의 재생 표시는 이 ViewModel 의 isPlaying 만 보고 있어서, 플레이어가 실제로
        // 멈춰도(재생 오류, 측정 매니저의 정지 등) "재생 중"으로 남았다. 플레이어의 실제 상태가
        // 재생 → 정지로 바뀌면 화면도 따라 내린다. (정지 → 재생은 버퍼링 중 잠깐 false 가 보일 수 있어
        // 화면이 먼저 올린 값을 그대로 둔다.)
        musicPlayer.sleepMusicPlayingFlow?.let { playingFlow ->
            modelScope.launch {
                playingFlow.collectLatest { playing ->
                    if (playing) return@collectLatest
                    // 곡 전환은 "이전 플레이어 해제(false) → 새 플레이어 재생(true)"을 거친다.
                    // 잠깐의 false 로 화면을 내리지 않도록 잠시 기다렸다가 그래도 멈춰 있으면 반영한다.
                    delay(PLAYER_STOP_SYNC_GRACE)
                    if (!playingFlow.value && _state.value.isPlaying) {
                        val elapsed = elapsedSleepMusicSeconds.value
                        _state.update { it.copy(isPlaying = false, elapsedSeconds = elapsed) }
                    }
                }
            }
        }
        // 💡 타이머 처리: 1초마다 남은 시간 감소 및 자동 종료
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
        // 자동 정지 설정은 메모리에만 있어서 앱을 껐다 켜면 매번 초기화됐다.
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

    /** 화면 동작을 받아 순서대로 처리한다. */
    fun sendIntent(intent: MusicContract.Intent) {
        modelScope.launch {
            _intentChannel.send(intent)
        }
    }

    /** 인텐트 하나를 처리한다. */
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
                // 끄면 홈에서 미리 듣던 음악도 멈춘다 — "음악 없이 수면"인데 소리가 계속 나면 안 된다.
                if (!intent.enabled) processIntent(MusicContract.Intent.StopPlaying)
            }
            is MusicContract.Intent.MusicSelected -> {
                val music = intent.music
                if (music != null && !premiumGate.canPlay(music)) {
                    _effectChannel.send(MusicContract.Effect.NavigateToPaywall)
                    return
                }
                if (music == null) {
                    // 🐛 버그 수정: 이전에는 intent.music?.let{...}으로 감싸져 있어
                    // MusicSelected(null)(카드 재클릭으로 선택 해제)이 아무 동작도 하지 않는
                    // no-op이었습니다. 선택 해제 시 재생을 멈추고 상태를 초기화합니다.
                    // 선택이 비는 상태는 없으므로 기본 곡으로 돌아간다.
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
                // 곡을 직접 골랐다면 음악을 듣겠다는 뜻이다 — "음악 끔" 상태였으면 다시 켠다.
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
                        // 세그먼트에는 "30분"이 선택돼 보이는데 remainingSeconds 가 null 이라
                        // 카운트다운이 돌지 않았다 — 즉 기본 타이머가 한 번도 발동하지 않았다.
                        remainingSeconds = if (intent.isAutoPlay) it.timerMinutes?.let { m -> m * 60 }
                        else it.remainingSeconds,
                    )
                }

                if (intent.isAutoPlay) {
                    musicPlayer.loadMusic(music.musicName)
                    musicPlayer.play(music.musicName, type = SoundType.SLEEP, startSeconds = 0)

                    settings.putString(PreferencesKeys.SleepMusic.LAST_PLAYED_MUSIC_NAME, music.musicName)
                    settings.putBoolean(PreferencesKeys.SleepMusic.WAS_PLAYING, true)
                    settings.putInt(PreferencesKeys.SleepMusic.LAST_PLAYED_POSITION_SECONDS, 0)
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
                    // 🐛 버그 수정: 예전에는 seek(pausedAt) 후 play()가 플레이어를 새로 만들어
                    // 위치가 날아갔고(pausedAt 은 곡 위치가 아니라 누적 청취 시간이다), 측정 중엔
                    // 다시 들리지도 않았다. 같은 곡이 준비돼 있으면 플레이어가 멈춘 자리에서 이어 튼다.
                    musicPlayer.play(currentMusic, type = SoundType.SLEEP, startSeconds = 0)

                    settings.putBoolean(PreferencesKeys.SleepMusic.WAS_PLAYING, true)
                    settings.putInt(PreferencesKeys.SleepMusic.LAST_PLAYED_POSITION_SECONDS, pausedAt)
                }
            }
            is MusicContract.Intent.StopPlaying -> {
                // 이미 멈춰 있으면 아무 일도 하지 않는다. 토글과 다른 점이 바로 이것이다.
                if (state.value.isPlaying) {
                    val currentElapsed = elapsedSleepMusicSeconds.value
                    _state.update { it.copy(isPlaying = false, elapsedSeconds = currentElapsed) }
                    settings.putBoolean(PreferencesKeys.SleepMusic.WAS_PLAYING, false)
                    settings.putInt(
                        PreferencesKeys.SleepMusic.LAST_PLAYED_POSITION_SECONDS,
                        currentElapsed
                    )
                }
                // 측정 중에는 트래킹 매니저가 직접 틀어 둔 재생이 돌고 있을 수 있다.
                // 그쪽은 이 플래그를 보지 않으므로 플레이어를 직접 멈춰야 실제로 꺼진다.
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

    /**
     * 앱을 다시 켰을 때 마지막으로 듣던 곡을 카드에 되돌려 놓는다.
     *
     * 예전에는 이 복원이 HomeViewModel 에 있으면서 **MusicPlayer 만** 건드렸다. 그래서
     * 소리는 나는데 MusicViewModel 의 selectedMusic 은 null 이라, 현재 재생 카드가 "어떤
     * 음악과 함께 잠들어볼까요?" 빈 상태로 떠 있었다. 재생 상태를 쥐고 있는 쪽이 여기이므로
     * 복원도 여기서 한다.
     */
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

            // 이미 다른 경로(측정 중 재생 등)로 소리가 나고 있으면 건드리지 않는다.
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
                    // 경과 시간은 startTime 기준으로 계산된다. 저장해 둔 위치만큼 뒤로
                    // 물려 두지 않으면 복원 직후 00:00 부터 다시 센다.
                    elapsedSeconds = position,
                    startTime = if (wasPlaying) nowMinusSeconds(position) else null,
                )
            }
        }
    }

    /** 지금으로부터 [seconds]초 전 시각(이어 재생 시 시작 시각 복원용). */
    private fun nowMinusSeconds(seconds: Int) =
        Clock.System.now().minus(seconds.seconds)
            .toLocalDateTime(TimeZone.currentSystemDefault())

    /** 카탈로그를 구독해 목록과 선택 곡 정보를 최신으로 유지한다. */
    private fun loadMusicList() {
        modelScope.launch {
            musicRepository.getAllMusic().collect { musicList ->
                QaLog.log(
                    QaEvent.MUSIC_PLAYER, "event" to "list_loaded", "count" to musicList.size,
                    "premiumTracks" to musicList.count { it.isPremium },
                    "withoutTitle" to musicList.count { it.title.isBlank() },
                    "withoutImage" to musicList.count { it.imageName.isBlank() },
                )
                // 선택 곡도 같은 이름의 최신 행으로 바꿔 끼운다. 기본 곡(DEFAULT_MUSIC)은 제목·즐겨찾기가
                // 비어 있어 그대로 두면 목록의 같은 곡과 equals 가 맞지 않아 선택 표시가 빠진다.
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

    /** 선택을 풀 때 돌아갈 곡. 카탈로그에 기본 곡 행이 있으면 그 행을, 없으면 [MusicContract.DEFAULT_MUSIC]을 쓴다. */
    private fun defaultSelection(musicList: List<SeedMusic>): SeedMusic =
        musicList.firstOrNull { it.musicName == MusicContract.DEFAULT_MUSIC.musicName }
            ?: MusicContract.DEFAULT_MUSIC

    private companion object {
        /**
         * 깊은 잠 판정이 이만큼 **유지**되면 음악을 끈다.
         *
         * 단계 판정은 30초에 한 번 나오고 한두 번씩 튄다. 한 번 잡혔다고 바로 끄면 아직
         * 깨어 있는데 음악이 멈춘다. 예전 코드는 이걸 "연속 3회"로 셌는데, 상류의
         * distinctUntilChanged 가 같은 값을 합쳐 버려 조건이 성립하지 않았다.
         */
        val AUTO_STOP_DEEP_SLEEP_HOLD = 90.seconds

        /** 모노럴비트 레이어 볼륨(0~1). 음원을 가리지 않고 아래에 깔리는 정도. */

        /** 플레이어가 멈춘 뒤 화면의 재생 표시를 내리기까지 기다리는 시간(곡 전환·버퍼링 흡수). */
        val PLAYER_STOP_SYNC_GRACE = 3.seconds
    }
}
