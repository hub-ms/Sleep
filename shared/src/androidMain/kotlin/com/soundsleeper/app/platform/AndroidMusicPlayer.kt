package com.soundsleeper.app.platform

import android.content.Context
import android.util.Log
import androidx.media3.exoplayer.ExoPlayer
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.soundsleeper.app.data.local.generated.SleepDatabase
import com.soundsleeper.app.data.local.mapper.toSleepMusicDomain
import com.soundsleeper.app.domain.model.SleepMusic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.getValue

actual fun createMusicPlayer(): MusicPlayer = AndroidMusicPlayer()

class AndroidMusicPlayer: MusicPlayer, KoinComponent {
    private val context: Context by inject()
    private val database: SleepDatabase by inject()
    private var player: ExoPlayer? = null

    private var currentMusicName: String? = null
    private var pausedPosition = 0

    override val isPlaying get() = player?.isPlaying ?: false

    override suspend fun play(
        musicName: String,
        type: SoundType,
        startSeconds: Int,
        volume: Float
    ) {
        // musicName은 항상 prefix 없는 순수 이름: "bird", "rain" 등
        val fileName = "${type.prefix}$musicName" // "alarm_bird" 또는 "sleep_rain"
        currentMusicName = fileName
        pausedPosition = startSeconds

        release()
        Log.d("AndroidMusicPlayer", "음악 재생: $fileName (type=$type)")
        player = ExoPlayer.Builder(context).build().apply {
            // 기상 알람(SoundType.ALARM)은 ALARM 스트림으로 재생해야 한다. 기본값(USAGE_MEDIA)으로
            // 두면 미디어 볼륨이 0이거나 방해금지 모드일 때 알람 소리가 전혀 나지 않는다.
            setMediaItem(
                MediaItem.fromUri(
                    "asset:///composeResources/com.soundsleeper.app.resources/files/$fileName.ogg"
                )
            )
            repeatMode = Player.REPEAT_MODE_ONE
            this.volume = volume.coerceIn(0f, 1f)
            prepare()
            playWhenReady = true
        }
    }
    override suspend fun pause()  {
        player?.currentPosition?.toInt()?.let { pausedPosition = it / 1000 }
        player?.pause()
    }
    override suspend fun resume() {
        player?.seekTo(pausedPosition.toLong() * 1000)
        player?.play()
    }
    override suspend fun seek(seconds: Int) {
        player?.seekTo(seconds.toLong() * 1000)
    }
    override fun stop() { release() }
    override fun setVolume(volume: Float) {
        player?.volume = volume.coerceIn(0f, 1f)
    }
    override suspend fun loadMusic(musicName: String?): SleepMusic? {
        val musicItem = withContext(Dispatchers.IO) {
            musicName?.let {
                database.sleepMusicEntityQueries.getMusicByName(musicName).executeAsOneOrNull()
            }
        } ?: return null

        withContext(Dispatchers.Main) {
            release()
            player = ExoPlayer.Builder(context).build().apply {
                setMediaItem(
                    MediaItem.fromUri(
                        // 🔥 loadMusic은 항상 수면음악 전용이므로 SLEEP prefix 고정
                        "asset:///composeResources/com.soundsleeper.app.resources/files/${SoundType.SLEEP.prefix}${musicItem.musicName}.ogg"
                    )
                )
                repeatMode = Player.REPEAT_MODE_ONE
                volume = musicItem.volume.coerceIn(0f, 1f)
                prepare()
                // playWhenReady = true 였다. loadMusic 은 "준비만" 하는 함수인데 소리가
                // 바로 났고, 그래서 앱을 켤 때 마지막 곡을 복원하기만 해도(= 사용자가
                // 일시정지 상태로 종료했어도) 음악이 저절로 울렸다. 재생은 play() 가 한다.
                playWhenReady = false
            }
        }
        return musicItem.toSleepMusicDomain()
    }
    private fun release() {
        player?.stop()
        player?.release()
        player = null
    }
}