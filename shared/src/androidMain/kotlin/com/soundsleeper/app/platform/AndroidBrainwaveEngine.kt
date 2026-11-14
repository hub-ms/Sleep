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
 */
class AndroidBrainwaveEngine : BrainwaveEngine {
    private val sampleRate = 44_100
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var audioTrack: AudioTrack? = null
    private var job: Job? = null

    @Volatile private var volume = DEFAULT_VOLUME
    @Volatile private var paused = false

    override fun play(musicName: String, volume: Float) {
        val preset = BrainwavePreset.fromMusicName(musicName) ?: return
        stop()

        this.volume = volume.coerceIn(0f, 1f)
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
            generateAndWrite(track, preset)
        }
    }

    private suspend fun CoroutineScope.generateAndWrite(track: AudioTrack, preset: BrainwavePreset) {
        val leftHz = preset.carrierHz.toDouble()
        val rightHz = (preset.carrierHz + preset.beatHz).toDouble()
        val twoPi = 2.0 * PI
        val framesPerChunk = 2_048
        val chunk = ShortArray(framesPerChunk * 2)

        var phaseLeft = 0.0
        var phaseRight = 0.0

        while (isActive) {
            if (paused) {
                delay(100)
                continue
            }
            for (i in 0 until framesPerChunk) {
                chunk[i * 2] = (sin(phaseLeft) * Short.MAX_VALUE * volume).toInt().toShort()
                chunk[i * 2 + 1] = (sin(phaseRight) * Short.MAX_VALUE * volume).toInt().toShort()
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
    }
}
