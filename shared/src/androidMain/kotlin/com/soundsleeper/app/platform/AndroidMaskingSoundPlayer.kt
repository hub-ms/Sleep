package com.soundsleeper.app.platform

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.random.Random

/**
 * [MaskingSoundPlayer]의 Android 구현: 핑크 노이즈(Paul Kellet 필터)를 AudioTrack 으로 실시간 생성한다.
 *
 * 볼륨 엔벌로프(페이드인 → 유지 → 페이드아웃)는 생성 루프가 샘플마다 계산하므로 소리가 툭 끊기거나
 * 튀지 않는다. 재생 중에 다시 불리면 지금 볼륨에서 이어서 유지 시간만 다시 늘린다.
 */
class AndroidMaskingSoundPlayer : MaskingSoundPlayer {
    private val sampleRate = 44_100
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var track: AudioTrack? = null
    private var job: Job? = null

    @Volatile private var targetVolume = 0f
    @Volatile private var fadeInMillis = 1_500L
    @Volatile private var fadeOutMillis = 15_000L
    /** 유지가 끝나는 시각(elapsedRealtime). 이 뒤로 페이드아웃이 시작된다. */
    @Volatile private var holdUntil = 0L

    @Synchronized
    override fun shield(volume: Float, fadeInMillis: Long, holdMillis: Long, fadeOutMillis: Long) {
        targetVolume = volume.coerceIn(0f, 1f)
        this.fadeInMillis = fadeInMillis.coerceAtLeast(1)
        this.fadeOutMillis = fadeOutMillis.coerceAtLeast(1)
        holdUntil = SystemClock.elapsedRealtime() + fadeInMillis + holdMillis
        if (job?.isActive == true) return
        start()
    }

    private fun start() {
        val minBuffer = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val t = AudioTrack.Builder()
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
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuffer * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track = t
        t.play()
        job = scope.launch { generate(t) }
    }

    private suspend fun CoroutineScope.generate(t: AudioTrack) {
        val chunk = ShortArray(2_048)
        val random = Random.Default
        var b0 = 0.0; var b1 = 0.0; var b2 = 0.0; var b3 = 0.0; var b4 = 0.0; var b5 = 0.0; var b6 = 0.0
        var volume = 0.0
        val chunkMillis = chunk.size * 1000.0 / sampleRate
        while (isActive) {
            val now = SystemClock.elapsedRealtime()
            val target: Double
            val stepMillis: Double
            if (now < holdUntil) {
                target = targetVolume.toDouble()
                stepMillis = fadeInMillis.toDouble()
            } else {
                target = 0.0
                stepMillis = fadeOutMillis.toDouble()
            }
            // 이 청크 동안 목표까지 선형으로 옮겨 가는 양.
            val maxStep = targetVolume.toDouble() * chunkMillis / stepMillis
            volume = when {
                volume < target -> minOf(target, volume + maxStep)
                volume > target -> maxOf(target, volume - maxStep)
                else -> volume
            }
            if (now >= holdUntil && volume <= 0.0) break
            for (i in chunk.indices) {
                val white = random.nextDouble() * 2 - 1
                b0 = 0.99886 * b0 + white * 0.0555179
                b1 = 0.99332 * b1 + white * 0.0750759
                b2 = 0.96900 * b2 + white * 0.1538520
                b3 = 0.86650 * b3 + white * 0.3104856
                b4 = 0.55000 * b4 + white * 0.5329522
                b5 = -0.7616 * b5 - white * 0.0168980
                val pink = (b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362) * 0.11
                b6 = white * 0.115926
                chunk[i] = (pink.coerceIn(-1.0, 1.0) * Short.MAX_VALUE * volume).toInt().toShort()
            }
            // stop()이 다른 스레드에서 트랙을 해제했으면 쓰기가 실패한다 — 조용히 끝낸다.
            if (runCatching { t.write(chunk, 0, chunk.size) }.isFailure) break
        }
        release(t)
    }

    @Synchronized
    private fun release(t: AudioTrack) {
        if (track !== t) return
        runCatching { t.stop() }
        t.release()
        track = null
        job = null
    }

    @Synchronized
    override fun stop() {
        job?.cancel()
        job = null
        track?.let {
            runCatching { it.stop() }
            it.release()
        }
        track = null
        holdUntil = 0L
    }
}
