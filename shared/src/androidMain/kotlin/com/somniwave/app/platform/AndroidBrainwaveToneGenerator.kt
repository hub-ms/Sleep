package com.somniwave.app.platform

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import android.os.Process
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.sin

/**
 * 파일을 사용하지 않고 PCM 샘플을 실시간 생성하는 저레벨 스테레오 비트 톤 엔진.
 * 좌·우 채널에 220Hz와 220Hz + beatHz를 출력해 매우 낮은 레벨의 binaural-style 레이어를 만든다.
 * 이어폰/스테레오 출력에서 채널 분리가 가장 잘 들리며, 스피커에서는 실내 음향에 따라 효과가 달라진다.
 *
 * 샘플 생성은 전용 백그라운드 스레드에서 수행하고, 목표 주파수·레벨 변경은 원자 변수로 전달한다.
 * 단계가 바뀔 때 피치/레벨을 수 초에 걸쳐 부드럽게 이동해 갑작스러운 소리를 줄인다.
 */
internal class AndroidBrainwaveToneGenerator {
    private val running = AtomicBoolean(false)
    private val targetBeatHz = AtomicReference(DEFAULT_BEAT_HZ)
    private val targetLevel = AtomicReference(DEFAULT_LEVEL)

    @Volatile private var audioTrack: AudioTrack? = null
    @Volatile private var renderThread: Thread? = null

    @Synchronized
    fun startOrUpdate(beatFrequencyHz: Float, outputLevel: Float) {
        targetBeatHz.set(beatFrequencyHz.coerceIn(MIN_BEAT_HZ, MAX_BEAT_HZ))
        targetLevel.set(outputLevel.coerceIn(0f, MAX_LEVEL))
        if (running.get()) return
        // 이전 렌더 스레드가 오류 종료 정리 중이면 같은 AudioTrack을 덮어쓰지 않는다.
        // 정리가 끝난 뒤 다음 단계 업데이트에서 새 트랙을 열 수 있다.
        if (audioTrack != null) return

        val minBufferBytes = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBufferBytes <= 0) {
            Log.w(TAG, "AudioTrack 최소 버퍼 크기를 확인할 수 없어 뇌파 레이어를 시작하지 않습니다: $minBufferBytes")
            return
        }

        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(minBufferBytes * 2, FRAMES_PER_CHUNK * CHANNEL_COUNT * BYTES_PER_SAMPLE * 2))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.onFailure { Log.w(TAG, "뇌파 레이어 AudioTrack 생성 실패", it) }.getOrNull() ?: return

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            Log.w(TAG, "뇌파 레이어 AudioTrack 초기화 실패: state=${track.state}")
            runCatching { track.release() }
            return
        }

        try {
            track.setVolume(1f) // 실제 레벨은 PCM 렌더러에서 제한한다.
            track.play()
        } catch (error: Exception) {
            Log.w(TAG, "뇌파 레이어 재생 시작 실패", error)
            runCatching { track.release() }
            return
        }

        audioTrack = track
        running.set(true)
        renderThread = Thread({
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO) }
            render(track)
        }, "SomniWave-BrainwaveTone").apply {
            priority = Thread.NORM_PRIORITY
            start()
        }
        Log.d(TAG, "뇌파 레이어 시작: beat=${targetBeatHz.get()}Hz, level=${targetLevel.get()}")
    }

    /** 출력은 즉시 정지한다. 다음 단계에서 startOrUpdate가 호출되면 새 트랙을 만든다. */
    @Synchronized
    fun stop() {
        running.set(false)
        val oldTrack = audioTrack
        audioTrack = null
        renderThread?.interrupt()
        renderThread = null
        if (oldTrack != null) {
            runCatching { if (oldTrack.playState == AudioTrack.PLAYSTATE_PLAYING) oldTrack.pause() }
            runCatching { oldTrack.flush() }
            runCatching { oldTrack.stop() }
            runCatching { oldTrack.release() }
        }
    }

    private fun render(track: AudioTrack) {
        val pcm = ShortArray(FRAMES_PER_CHUNK * CHANNEL_COUNT)
        var leftPhase = 0.0
        var rightPhase = 0.0
        var currentBeatHz = targetBeatHz.get().toDouble()
        var currentLevel = 0.0
        val frequencySmoothing = 1.0 / (SAMPLE_RATE * FREQUENCY_RAMP_SECONDS)
        val levelSmoothing = 1.0 / (SAMPLE_RATE * GAIN_RAMP_SECONDS)
        val maxShort = Short.MAX_VALUE.toDouble()

        try {
            while (running.get() && !Thread.currentThread().isInterrupted) {
                for (frame in 0 until FRAMES_PER_CHUNK) {
                    val desiredBeat = targetBeatHz.get().toDouble().coerceIn(MIN_BEAT_HZ.toDouble(), MAX_BEAT_HZ.toDouble())
                    val desiredLevel = targetLevel.get().toDouble().coerceIn(0.0, MAX_LEVEL.toDouble())
                    currentBeatHz += (desiredBeat - currentBeatHz) * frequencySmoothing
                    currentLevel += (desiredLevel - currentLevel) * levelSmoothing

                    val left = sin(leftPhase) * currentLevel
                    val right = sin(rightPhase) * currentLevel
                    val baseIndex = frame * CHANNEL_COUNT
                    pcm[baseIndex] = (left * maxShort).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    pcm[baseIndex + 1] = (right * maxShort).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()

                    leftPhase += TWO_PI * CARRIER_HZ / SAMPLE_RATE
                    rightPhase += TWO_PI * (CARRIER_HZ + currentBeatHz) / SAMPLE_RATE
                    if (leftPhase >= TWO_PI) leftPhase -= TWO_PI
                    if (rightPhase >= TWO_PI) rightPhase -= TWO_PI
                }

                var offset = 0
                while (offset < pcm.size && running.get()) {
                    val written = track.write(pcm, offset, pcm.size - offset, AudioTrack.WRITE_BLOCKING)
                    if (written < 0) {
                        Log.w(TAG, "뇌파 레이어 AudioTrack write 실패: $written")
                        running.set(false)
                        break
                    }
                    if (written == 0) {
                        Thread.yield()
                    } else {
                        offset += written
                    }
                }
            }
        } catch (error: IllegalStateException) {
            if (running.get()) Log.w(TAG, "뇌파 레이어 렌더링 중 AudioTrack 상태 오류", error)
        } catch (error: IllegalArgumentException) {
            if (running.get()) Log.w(TAG, "뇌파 레이어 렌더링 입력 오류", error)
        } finally {
            // stop()에서 소유권을 넘겨받아 release한 트랙을 다시 건드리지 않는다.
            if (audioTrack === track) {
                synchronized(this) {
                    if (audioTrack === track) {
                        audioTrack = null
                        running.set(false)
                        if (renderThread === Thread.currentThread()) renderThread = null
                        runCatching { if (track.playState != AudioTrack.PLAYSTATE_STOPPED) track.stop() }
                        runCatching { track.release() }
                    }
                }
            }
        }
    }

    private companion object {
        const val TAG = "BrainwaveTone"
        const val SAMPLE_RATE = 48_000
        const val CHANNEL_COUNT = 2
        const val BYTES_PER_SAMPLE = 2
        const val FRAMES_PER_CHUNK = 1024
        const val CARRIER_HZ = 220.0
        const val TWO_PI = 2.0 * PI
        const val DEFAULT_BEAT_HZ = 6.0f
        const val MIN_BEAT_HZ = 1.0f
        const val MAX_BEAT_HZ = 12.0f
        const val DEFAULT_LEVEL = 0.016f
        const val MAX_LEVEL = 0.04f
        const val FREQUENCY_RAMP_SECONDS = 6.0
        const val GAIN_RAMP_SECONDS = 4.0
    }
}
