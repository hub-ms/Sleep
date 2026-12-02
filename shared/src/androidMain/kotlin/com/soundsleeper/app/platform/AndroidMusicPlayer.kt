package com.soundsleeper.app.platform

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.soundsleeper.app.data.local.generated.SleepDatabase
import com.soundsleeper.app.data.local.mapper.toSleepMusicDomain
import com.soundsleeper.app.domain.model.SleepMusic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import com.soundsleeper.app.util.qa.QaEvent
import com.soundsleeper.app.util.qa.QaLog

/**
 * ExoPlayer로 번들 음원(`files/<접두사><이름>.ogg`)을 반복 재생하는 [MusicPlayer].
 *
 * 🐛 버그 수정(측정 시작 후 음악이 멈췄는데 화면은 재생 중, 일시정지→재생해도 소리 없음):
 *  - 재생 상태를 화면이 되돌려 받을 길이 없어 ViewModel 의 isPlaying 만 믿었다.
 *    → ExoPlayer Listener 로 [sleepMusicPlayingFlow]를 노출하고, 재생 오류 시 false 로 내린다.
 *  - 일시정지 후 재생이 매번 ExoPlayer 를 새로 만들고, 넘겨받은 위치로 seek 하지도 않았다.
 *    → 같은 곡이 이미 준비돼 있으면 인스턴스를 그대로 두고 이어서 재생한다.
 *  - ExoPlayer 는 만든 스레드(메인)에서만 다뤄야 하는데 측정 종료 경로가 Default 스레드에서
 *    stop()을 불러 예외가 runCatching 에 묻혔다. → 모든 조작을 메인 스레드로 보낸다.
 *  - AudioAttributes 를 지정하지 않았다. → 수면 음악은 MEDIA/MUSIC, 알람은 ALARM 으로 명시.
 */
class AndroidMusicPlayer : MusicPlayer, KoinComponent {
    private val context: Context by inject()
    private val database: SleepDatabase by inject()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var player: ExoPlayer? = null
    private var currentFileName: String? = null
    private var currentType: SoundType? = null
    /** 준비가 끝나면 적용할 시작 위치(초). 반복 재생 곡은 길이를 알아야 나머지 연산을 할 수 있다. */
    private var pendingStartSeconds: Int? = null

    private val _sleepMusicPlaying = MutableStateFlow(false)
    override val sleepMusicPlayingFlow: StateFlow<Boolean> = _sleepMusicPlaying.asStateFlow()

    override val isPlaying get() = player?.isPlaying ?: false

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            QaLog.log(QaEvent.MUSIC_PLAYER, "event" to if (isPlaying) "playing" else "not_playing", "file" to currentFileName)
            publishPlaying()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) applyPendingSeek()
            publishPlaying()
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.e(TAG, "재생 오류: $currentFileName ${error.errorCodeName}", error)
            QaLog.log(QaEvent.MUSIC_PLAYER, "event" to "error", "file" to currentFileName, "errorCode" to error.errorCodeName)
            _sleepMusicPlaying.value = false
        }
    }

    override suspend fun play(
        musicName: String,
        type: SoundType,
        startSeconds: Int,
        volume: Float
    ) = withContext(Dispatchers.Main.immediate) {
        // musicName은 항상 prefix 없는 순수 이름: "bird", "rain" 등
        val fileName = "${type.prefix}$musicName" // "alarm_bird" 또는 "sleep_rain"
        val existing = player
        if (existing != null && currentFileName == fileName && existing.playerError == null) {
            // 같은 곡이 이미 준비돼 있다(loadMusic 직후이거나 일시정지 상태) — 새로 만들지 않고 이어 재생.
            existing.volume = volume.coerceIn(0f, 1f)
            if (startSeconds > 0) seekWrapped(existing, startSeconds) else if (existing.playbackState == Player.STATE_ENDED) existing.seekTo(0)
            existing.playWhenReady = true
            Log.d(TAG, "이어 재생: $fileName (start=$startSeconds)")
            QaLog.log(QaEvent.MUSIC_PLAYER, "event" to "resume_same", "file" to fileName, "type" to type)
            return@withContext
        }
        Log.d(TAG, "음악 재생: $fileName (type=$type)")
        QaLog.log(
            QaEvent.MUSIC_PLAYER, "event" to "play_new", "file" to fileName, "type" to type,
            "previous" to currentFileName, "previousReleased" to (existing != null),
        )
        createPlayer(fileName, type, volume, startSeconds, playWhenReady = true)
    }

    override suspend fun pause() = withContext(Dispatchers.Main.immediate) {
        QaLog.log(QaEvent.MUSIC_PLAYER, "event" to "pause", "file" to currentFileName)
        player?.pause()
        Unit
    }

    override suspend fun resume() = withContext(Dispatchers.Main.immediate) {
        QaLog.log(QaEvent.MUSIC_PLAYER, "event" to "resume", "file" to currentFileName)
        player?.play()
        Unit
    }

    override suspend fun seek(seconds: Int) = withContext(Dispatchers.Main.immediate) {
        player?.let { seekWrapped(it, seconds) }
        Unit
    }

    override fun stop() = onMain {
        if (player != null) QaLog.log(QaEvent.MUSIC_PLAYER, "event" to "stop", "file" to currentFileName)
        release()
    }

    override fun setVolume(volume: Float) = onMain {
        player?.volume = volume.coerceIn(0f, 1f)
    }

    override suspend fun loadMusic(musicName: String?): SleepMusic? {
        val musicItem = withContext(Dispatchers.IO) {
            musicName?.let {
                database.sleepMusicEntityQueries.getMusicByName(musicName).executeAsOneOrNull()
            }
        } ?: return null

        withContext(Dispatchers.Main.immediate) {
            val fileName = "${SoundType.SLEEP.prefix}${musicItem.musicName}"
            // 이미 같은 곡이 재생 중이면(측정 중 재생 등) 끊지 않는다.
            if (currentFileName == fileName && player != null) return@withContext
            // playWhenReady = false: loadMusic 은 "준비만" 한다. 앱을 켤 때 마지막 곡을 복원하기만
            // 해도 음악이 저절로 울리던 문제가 있었다. 재생은 play() 가 한다.
            createPlayer(fileName, SoundType.SLEEP, musicItem.volume, startSeconds = 0, playWhenReady = false)
        }
        return musicItem.toSleepMusicDomain()
    }

    private fun createPlayer(fileName: String, type: SoundType, volume: Float, startSeconds: Int, playWhenReady: Boolean) {
        release()
        currentFileName = fileName
        currentType = type
        pendingStartSeconds = startSeconds.takeIf { it > 0 }
        player = ExoPlayer.Builder(context).build().apply {
            // 기상 알람(SoundType.ALARM)은 ALARM 스트림으로 재생해야 미디어 볼륨 0/방해금지에서도 울린다.
            val attributes = if (type == SoundType.ALARM) {
                AudioAttributes.Builder().setUsage(C.USAGE_ALARM).setContentType(C.AUDIO_CONTENT_TYPE_SONIFICATION).build()
            } else {
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()
            }
            // 수면 음악만 오디오 포커스를 다룬다: 전화가 오거나 다른 앱이 음악을 틀면 멈추고(통화가
            // 끝나면 ExoPlayer 가 이어서 재생), 이어폰·블루투스가 빠지면 스피커로 크게 새지 않게 멈춘다.
            // 초음파 캐리어는 별도 AudioTrack 이라 포커스를 요청하지 않으므로 이 설정과 무관하게 섞인다.
            // 알람은 포커스를 잃어도 멈추면 안 되므로 그대로 둔다.
            val isAlarm = type == SoundType.ALARM
            setAudioAttributes(attributes, !isAlarm)
            setHandleAudioBecomingNoisy(!isAlarm)
            addListener(listener)
            setMediaItem(
                MediaItem.fromUri("asset:///composeResources/com.soundsleeper.app.resources/files/$fileName.ogg")
            )
            repeatMode = Player.REPEAT_MODE_ONE
            this.volume = volume.coerceIn(0f, 1f)
            prepare()
            this.playWhenReady = playWhenReady
        }
    }

    /** 반복 재생 곡이라 누적 재생 시간이 곡 길이보다 길 수 있다 — 길이로 나눈 나머지 위치로 옮긴다. */
    private fun seekWrapped(target: ExoPlayer, seconds: Int) {
        val durationMs = target.duration
        if (durationMs == C.TIME_UNSET || durationMs <= 0) {
            pendingStartSeconds = seconds
            return
        }
        target.seekTo((seconds.toLong() * 1000) % durationMs)
    }

    private fun applyPendingSeek() {
        val seconds = pendingStartSeconds ?: return
        pendingStartSeconds = null
        player?.let { seekWrapped(it, seconds) }
    }

    private fun publishPlaying() {
        _sleepMusicPlaying.value = currentType == SoundType.SLEEP && player?.isPlaying == true
    }

    /** ExoPlayer를 해제한다(다음 곡을 준비하기 전, 정지 시). */
    private fun release() {
        player?.removeListener(listener)
        player?.stop()
        player?.release()
        player = null
        currentFileName = null
        currentType = null
        pendingStartSeconds = null
        _sleepMusicPlaying.value = false
    }

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
    }

    private companion object {
        const val TAG = "AndroidMusicPlayer"
    }
}
