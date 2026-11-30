package com.soundsleeper.app.platform

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/**
 * [BrainwaveEngine]의 Android 구현. 에셋 파일 없이 AudioTrack 스트리밍 모드로 좌/우
 * 채널에 서로 다른 주파수의 사인파를 실시간 생성해 바이노럴 비트를 만든다.
 *
 * 주파수와 볼륨은 목표값([targetLeftHz] 등)만 바꾸고, 생성 루프가 샘플마다 조금씩 따라가게
 * 해서(글라이드) 프리셋·단계가 바뀌어도 소리가 툭 끊기거나 튀지 않는다. 시작할 때는 무음에서
 * 서서히 커진다(페이드인).
 */
class AndroidBrainwaveEngine : BrainwaveEngine {
    private val sampleRate = 44_100
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var audioTrack: AudioTrack? = null
    private var job: Job? = null

    @Volatile private var targetVolume = DEFAULT_VOLUME
    @Volatile private var targetLeftHz = 136.0
    @Volatile private var targetRightHz = 146.0
    @Volatile private var paused = false

    override fun play(musicName: String, volume: Float) {
        val preset = BrainwavePreset.fromMusicName(musicName) ?: return
        // 프리셋 재생은 예전처럼 곧바로 새 소리로 바꾼다(사용자가 직접 고른 트랙).
        stop()
        start(preset.carrierHz, preset.beatHz, volume)
    }

    override fun playAdaptive(carrierHz: Float, beatHz: Float, volume: Float) {
        if (job?.isActive == true && audioTrack != null) {
            // 재생 중 — 목표만 바꾸면 생성 루프가 부드럽게 옮겨 간다.
            targetLeftHz = carrierHz.toDouble()
            targetRightHz = (carrierHz + beatHz).toDouble()
            targetVolume = volume.coerceIn(0f, 1f)
            return
        }
        start(carrierHz, beatHz, volume)
    }

    private fun start(carrierHz: Float, beatHz: Float, volume: Float) {
        targetVolume = volume.coerceIn(0f, 1f)
        targetLeftHz = carrierHz.toDouble()
        targetRightHz = (carrierHz + beatHz).toDouble()
        paused = false

        val minBufferSize = AudioTrack.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT
        )
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
            )
            .setBufferSizeInBytes(minBufferSize * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        audioTrack = track
        track.play()

        job = scope.launch {
            generateAndWrite(track)
        }
    }

    /** 목표 주파수·볼륨을 따라가며 사인파 PCM을 계속 만들어 [track]에 쓴다. 코루틴이 취소될 때까지 반복한다. */
    private suspend fun CoroutineScope.generateAndWrite(track: AudioTrack) {
        val twoPi = 2.0 * PI
        val framesPerChunk = 2_048
        val chunk = ShortArray(framesPerChunk * 2)
        // 한 샘플마다 목표에 다가가는 비율. 약 2~3초면 거의 다 옮겨 간다.
        val glide = 1.0 / (sampleRate * GLIDE_SECONDS)

        var leftHz = targetLeftHz
        var rightHz = targetRightHz
        var currentVolume = 0.0 // 무음에서 페이드인
        var phaseLeft = 0.0
        var phaseRight = 0.0

        while (isActive) {
            if (paused) {
                delay(100)
                continue
            }
            val tl = targetLeftHz
            val tr = targetRightHz
            val tv = targetVolume.toDouble()
            for (i in 0 until framesPerChunk) {
                leftHz += (tl - leftHz) * glide
                rightHz += (tr - rightHz) * glide
                currentVolume += (tv - currentVolume) * glide
                chunk[i * 2] = (sin(phaseLeft) * Short.MAX_VALUE * currentVolume).toInt().toShort()
                chunk[i * 2 + 1] = (sin(phaseRight) * Short.MAX_VALUE * currentVolume).toInt().toShort()
                phaseLeft = (phaseLeft + twoPi * leftHz / sampleRate) % twoPi
                phaseRight = (phaseRight + twoPi * rightHz / sampleRate) % twoPi
            }
            track.write(chunk, 0, chunk.size)
        }
    }

    override fun pause() {
        paused = true
        audioTrack?.pause()
    }

    override fun resume() {
        paused = false
        audioTrack?.play()
    }

    override fun stop() {
        job?.cancel()
        job = null
        audioTrack?.apply {
            runCatching { stop() }
            release()
        }
        audioTrack = null
    }

    private companion object {
        const val DEFAULT_VOLUME = 0.25f
        /** 목표 주파수·볼륨으로 옮겨 가는 시간 상수(초). */
        const val GLIDE_SECONDS = 0.8
    }
}
