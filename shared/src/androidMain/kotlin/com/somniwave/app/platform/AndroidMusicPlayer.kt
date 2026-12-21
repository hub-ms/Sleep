package com.somniwave.app.platform

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.io.File
import java.io.IOException
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.somniwave.app.data.local.generated.SleepDatabase
import com.somniwave.app.data.local.mapper.toSleepMusicDomain
import com.somniwave.app.domain.model.SeedMusic
import com.somniwave.app.resources.Res
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import com.somniwave.app.util.qa.QaEvent
import com.somniwave.app.util.qa.QaLog

/**
 * ExoPlayer로 공통 Compose 리소스(files/*.ogg)에 번들된 수면음·알람음을 캐시에 풀어 반복 재생하는 [MusicPlayer].
 *
 * 🐛 버그 수정(측정 시작 후 음악이 멈췄는데 화면은 재생 중, 일시정지→재생해도 소리 없음):
 *  - 재생 상태를 화면이 되돌려 받을 길이 없어 ViewModel 의 isPlaying 만 믿었다.
 *    → ExoPlayer Listener 로 [sleepMusicPlayingFlow]를 노출하고, 재생 오류 시 false 로 내린다.
 *  - 일시정지 후 재생이 매번 ExoPlayer 를 새로 만들고, 넘겨받은 위치로 seek 하지도 않았다.
 *    → 같은 곡이 이미 준비돼 있으면 인스턴스를 그대로 두고 이어서 재생한다.
 *  - ExoPlayer 는 만든 스레드(메인)에서만 다뤄야 하는데 측정 종료 경로가 Default 스레드에서
 *    stop()을 불러 예외가 runCatching 에 묻혔다. → 모든 조작을 메인 스레드로 보낸다.
 *  - AudioAttributes 를 지정하지 않았다. → 수면 음악은 MEDIA/MUSIC, 알람은 ALARM 으로 명시.
 */ **/
class AndroidMusicPlayer : MusicPlayer, KoinComponent {
    private val context: Context by inject()
    private val database: SleepDatabase by inject()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val brainwaveTone = AndroidBrainwaveToneGenerator()
    private var brainwaveBeatFrequencyHz: Float? = null
    private var brainwaveOutputLevel: Float = 0.018f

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
            if (isPlaying && currentType == SoundType.SLEEP) {
                startConfiguredBrainwaveLayer()
            } else {
                // 수면 음악이 멈추거나 알람으로 전환되면 별도 AudioTrack도 즉시 멈춘다.
                brainwaveTone.stop()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) applyPendingSeek()
            publishPlaying()
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.e(TAG, "재생 오류: $currentFileName ${error.errorCodeName}", error)
            QaLog.log(QaEvent.MUSIC_PLAYER, "event" to "error", "file" to currentFileName, "errorCode" to error.errorCodeName)
            _sleepMusicPlaying.value = false
            brainwaveTone.stop()
        }
    }

    override suspend fun play(
        musicName: String,
        type: SoundType,
        startSeconds: Int,
        volume: Float
    ) {
        // 신규 OGG 25곡/7곡 ID를 그대로 재생하고, 구버전 알람 ID만 새 ID로 호환한다.
        val resolvedMusicName = when (type) {
            SoundType.SLEEP -> if (musicName in SLEEP_TRACK_IDS) musicName else "crackling_fire"
            SoundType.ALARM -> resolveAlarmTrack(musicName)
        }
        if (resolvedMusicName != musicName) {
            Log.w(TAG, "지원하지 않는/구버전 음원 키 '$musicName' — '$resolvedMusicName' 음원으로 대체")
        }
        val fileName = "${type.prefix}$resolvedMusicName"
        val audioFile = bundledOggFile(resolvedMusicName)
        val mediaUri = Uri.fromFile(audioFile)
        withContext(Dispatchers.Main.immediate) {
            val existing = player
            if (existing != null && currentFileName == fileName && existing.playerError == null) {
                existing.volume = volume.coerceIn(0f, 1f)
                if (startSeconds > 0) seekWrapped(existing, startSeconds)
                else if (existing.playbackState == Player.STATE_ENDED) existing.seekTo(0)
                existing.playWhenReady = true
                Log.d(TAG, "이어 재생: $fileName (start=$startSeconds)")
                QaLog.log(QaEvent.MUSIC_PLAYER, "event" to "resume_same", "file" to fileName, "type" to type)
                return@withContext
            }
            Log.d(TAG, "음원 재생: $fileName (type=$type, uri=$mediaUri)")
            QaLog.log(
                QaEvent.MUSIC_PLAYER, "event" to "play_new", "file" to fileName, "type" to type,
                "previous" to currentFileName, "previousReleased" to (existing != null),
            )
            createPlayer(fileName, type, volume, startSeconds, playWhenReady = true, mediaUri = mediaUri)
        }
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
        brainwaveBeatFrequencyHz = null
        brainwaveTone.stop()
        release()
    }

    override fun setVolume(volume: Float) = onMain {
        val safeVolume = volume.coerceIn(0f, 1f)
        player?.volume = safeVolume
        if (safeVolume <= 0.001f) {
            brainwaveTone.stop()
        } else {
            startConfiguredBrainwaveLayer()
        }
    }

    override fun setBrainwaveLayer(beatFrequencyHz: Float, outputLevel: Float) = onMain {
        brainwaveBeatFrequencyHz = beatFrequencyHz.coerceIn(1f, 12f)
        brainwaveOutputLevel = outputLevel.coerceIn(0f, 0.04f)
        startConfiguredBrainwaveLayer()
    }

    override fun clearBrainwaveLayer() = onMain {
        brainwaveBeatFrequencyHz = null
        brainwaveTone.stop()
    }

    private fun startConfiguredBrainwaveLayer() {
        val beat = brainwaveBeatFrequencyHz ?: return
        if (currentType != SoundType.SLEEP || player?.isPlaying != true) return
        if ((player?.volume ?: 0f) <= 0.001f) return
        brainwaveTone.startOrUpdate(beat, brainwaveOutputLevel)
    }

    override suspend fun loadMusic(musicName: String?): SeedMusic? {
        val musicItem = withContext(Dispatchers.IO) {
            musicName?.let { database.sleepMusicEntityQueries.getMusicByName(it).executeAsOneOrNull() }
        } ?: return null
        if (musicItem.musicName !in SLEEP_TRACK_IDS) {
            Log.w(TAG, "신규 OGG 카탈로그에 없는 수면 음원 키: ${musicItem.musicName}")
            return null
        }
        val audioFile = bundledOggFile(musicItem.musicName)
        withContext(Dispatchers.Main.immediate) {
            val fileName = "${SoundType.SLEEP.prefix}${musicItem.musicName}"
            // 이미 같은 곡이 재생 중이면(측정 중 재생 등) 끊지 않는다.
            if (currentFileName == fileName && player != null) return@withContext
            // playWhenReady = false: loadMusic 은 준비만 하고 실제 재생은 play() 가 한다.
            createPlayer(
                fileName = fileName,
                type = SoundType.SLEEP,
                volume = musicItem.volume,
                startSeconds = 0,
                playWhenReady = false,
                mediaUri = Uri.fromFile(audioFile),
            )
        }
        return musicItem.toSleepMusicDomain()
    }

    private fun createPlayer(
        fileName: String,
        type: SoundType,
        volume: Float,
        startSeconds: Int,
        playWhenReady: Boolean,
        mediaUri: Uri,
    ) {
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
            // 뇌파 오디오 레이어는 별도 AudioTrack 으로 출력하며, 수면 음악이 재생 중일 때만 함께 동작한다.
            // 알람은 포커스를 잃어도 멈추면 안 되므로 그대로 둔다.
            val isAlarm = type == SoundType.ALARM
            setAudioAttributes(attributes, !isAlarm)
            setHandleAudioBecomingNoisy(!isAlarm)
            addListener(listener)
            // 수면음과 알람음 모두 앱 전용 캐시에 풀어 둔 OGG file:// URI를 사용한다.
            setMediaItem(MediaItem.fromUri(mediaUri))
            repeatMode = Player.REPEAT_MODE_ONE
            this.volume = volume.coerceIn(0f, 1f)
            prepare()
            this.playWhenReady = playWhenReady
        }
    }

    /** Compose 리소스의 OGG 파일을 앱 캐시에 원자적으로 풀어 ExoPlayer에서 재생한다. */
    private suspend fun bundledOggFile(trackId: String): File = withContext(Dispatchers.IO) {
        require(trackId.matches(Regex("[a-z0-9_]+"))) { "잘못된 음원 ID: $trackId" }
        val bytes = Res.readBytes("files/$trackId.ogg")
        check(bytes.isNotEmpty()) { "번들 OGG 음원이 비어 있습니다: $trackId" }
        val directory = File(context.applicationContext.cacheDir, "bundled_audio_v2")
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("음원 캐시 디렉터리를 만들 수 없습니다: ${directory.absolutePath}")
        }
        val output = File(directory, "$trackId.ogg")
        if (!output.isFile || output.length() != bytes.size.toLong()) {
            val temporary = File(directory, "$trackId.ogg.tmp")
            temporary.writeBytes(bytes)
            if (output.exists() && !output.delete()) {
                temporary.delete()
                throw IOException("이전 음원 파일을 교체할 수 없습니다: ${output.name}")
            }
            if (!temporary.renameTo(output)) {
                temporary.delete()
                throw IOException("음원 파일을 캐시 경로로 이동하지 못했습니다: ${output.name}")
            }
        }
        output
    }

    /** 이전 버전에서 저장된 5개 알람 ID도 신규 알람음으로 연결한다. */
    private fun resolveAlarmTrack(id: String): String = when (id) {
        "alarm_bronze_tower", "alarm_celesta_steps", "alarm_crystal_signal",
        "alarm_harmonic_cascade", "alarm_rising_marimba", "alarm_soft_digital", "alarm_warm_horn" -> id
        "fire", "bird" -> "alarm_bronze_tower"
        "snow_steps", "cricket" -> "alarm_celesta_steps"
        "crickets", "piano" -> "alarm_crystal_signal"
        "takeoff", "wave" -> "alarm_harmonic_cascade"
        "lake", "upbeat" -> "alarm_rising_marimba"
        else -> "alarm_bronze_tower"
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
        brainwaveTone.stop()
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
        val SLEEP_TRACK_IDS = setOf(
            "air_purifier_hum", "airplane_takeoff", "amazon_jungle_night", "bach_goldberg_aria",
            "baltimore_harbor_ambience", "beethoven_moonlight_sonata", "blanket_sheets_rustling",
            "cat_purring_grooming", "crackling_fire", "electric_fan_contact_mic", "forest_drop_rain",
            "interior_rain_window", "kervijen_creek", "lake_shore_ambience", "library_ambience",
            "night_crickets", "ocean_waves_punta_allen", "satie_gymnopedie_no1", "sleeper_train_cabin",
            "steps_snow", "swan_saint_saens", "tent_rain", "underwater_bubbles", "winter_window_wind",
            "writing_with_pen",
        )
    }
}
