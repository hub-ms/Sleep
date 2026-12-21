package com.somniwave.app.platform

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.MicrophoneInfo
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.annotation.RequiresPermission
import androidx.core.content.ContextCompat
import com.somniwave.app.util.BreathFeatureExtractor
import com.somniwave.app.util.BreathFeatureStream
import com.somniwave.app.util.CircularFloatBuffer
import com.somniwave.app.util.NoiseFloorTracker
import com.somniwave.app.util.NoiseLevel
import com.somniwave.app.util.StatsUtil
import com.somniwave.app.util.UltrasonicDemodulator
import com.somniwave.app.util.qa.QaEvent
import com.somniwave.app.util.qa.QaLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalAtomicApi::class)
actual class SensorBridge(
    private val context: Context,
    bufferSize: Int,
    private val sampleIntervalMs: Long
) {
    actual constructor() : this(
        context = AndroidContextProvider.context,
        bufferSize = 60,
        sampleIntervalMs = 1000L
    )

    private val noiseBuffer = CircularFloatBuffer(bufferSize)
    private val _latestNoiseStats = AtomicReference(StatsUtil.RollingStats())
    actual val latestNoiseStats: StatsUtil.RollingStats get() = _latestNoiseStats.load()

    private var noiseMonitorJob: Job? = null
    private val _latestBreathFeatures = AtomicReference<FloatArray?>(null)

    actual fun consumeLatestBreathFeatures(): FloatArray? {
        val value = _latestBreathFeatures.load()
        if (value != null) _latestBreathFeatures.store(null)
        return value
    }

    private var ultrasonicPlaybackJob: Job? = null
    private var noiseJob: Job? = null

    companion object {
        private const val TAG = "AndroidSensorBridge"
        private const val REFERENCE_SPL_DB = 94.0
        private const val CDD_UNPROCESSED_SENSITIVITY_DBFS = -36.0
        // Android CDD VOICE_RECOGNITION nominal target:
        // 90 dB SPL at 1 kHz -> RMS 2500/32768 = approximately -22.35 dBFS.
        // This is a SHOULD-level target, so it remains an estimated fallback.
        private const val CDD_VOICE_RECOGNITION_REFERENCE_SPL_DB = 90.0
        private const val CDD_VOICE_RECOGNITION_SENSITIVITY_DBFS = -22.35
        private const val SELF_NOISE_MAX_SPL_DB = 33.0
        private const val MIN_REPORT_DB = 10f
        private const val MAX_REPORT_DB = 130f
        private const val CALIBRATION_PREFS = "noise_calibration"
        private const val KEY_SELF_NOISE_DBFS = "self_noise_dbfs"
        private const val KEY_USER_OFFSET_DB = "user_offset_db"
        private const val KEY_CALIBRATION_SIGNATURE = "calibration_signature"

        // Galaxy S24 (SM-S921N) 현장 보정값.
        // VOICE_RECOGNITION / 48 kHz 입력 경로에만 적용한다.
        private const val CALIBRATED_DEVICE_MODEL = "SM-S921N"
        private const val CALIBRATED_AUDIO_SOURCE =
            MediaRecorder.AudioSource.VOICE_RECOGNITION
        private const val CALIBRATED_SAMPLE_RATE = 48000
        private const val CALIBRATED_USER_OFFSET_DB = 0.377f

        private val DEVICE_MODEL_MIC_SENSITIVITY_DBFS: Map<String, Double> = emptyMap()
        private const val READ_CHUNK_SIZE = 512
        private const val DIAGNOSTIC_LOG_INTERVAL_MS = 5_000L

        private const val ULTRASONIC_CARRIER_HZ = 15000.0
        private const val ULTRASONIC_PLAYBACK_SAMPLE_RATE = 48000
        private const val ULTRASONIC_CARRIER_AMPLITUDE = 0.3
        private val EXTERNAL_OUTPUT_TYPES = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
        )
    }

    /**
     * IEC 61672 A-Weighting 주파수 가중치 전달함수 R_A(f)를 쌍선형 변환으로 이산화한
     * 3단 IIR Biquad 캐스케이드 필터.
     */
    private class AWeightingIirFilter(sampleRate: Int) {
        private class Biquad(
            val b0: Double, val b1: Double, val b2: Double,
            val a1: Double, val a2: Double
        ) {
            private var z1 = 0.0
            private var z2 = 0.0

            fun process(x: Double): Double {
                val y = b0 * x + z1
                z1 = b1 * x - a1 * y + z2
                z2 = b2 * x - a2 * y
                return y
            }
        }

        private val stages: List<Biquad>
        private val normGain: Double

        init {
            val fs = sampleRate.toDouble()
            val w1 = 2.0 * PI * 20.598997
            val w2 = 2.0 * PI * 107.65265
            val w3 = 2.0 * PI * 737.86223
            val w4 = 2.0 * PI * 12194.217

            val s1 = designHighPass2nd(fs, w1)
            val s2 = designLowPass2nd(fs, w4)
            val s3 = designRealPoles2nd(fs, w2, w3)

            stages = listOf(s1, s2, s3)

            val w1k = 2.0 * PI * 1000.0 / fs
            val mag1k = stages.fold(1.0) { acc, bq -> acc * bq.magnitudeAt(w1k) }
            normGain = if (mag1k > 0.0) 1.0 / mag1k else 1.0
        }

        fun processSample(x: Double): Double {
            var y = x
            for (stage in stages) {
                y = stage.process(y)
            }
            return y * normGain
        }

        private fun Biquad.magnitudeAt(w: Double): Double {
            val cosW = cos(w)
            val sinW = sin(w)
            val cos2W = cos(2.0 * w)
            val sin2W = sin(2.0 * w)
            val numRe = b0 + b1 * cosW + b2 * cos2W
            val numIm = -(b1 * sinW + b2 * sin2W)
            val denRe = 1.0 + a1 * cosW + a2 * cos2W
            val denIm = -(a1 * sinW + a2 * sin2W)
            val numMag = hypot(numRe, numIm)
            val denMag = hypot(denRe, denIm).coerceAtLeast(1e-12)
            return numMag / denMag
        }

        private fun designHighPass2nd(fs: Double, w0: Double): Biquad {
            val k = w0 / (2.0 * fs)
            val a0 = 1.0 + 2.0 * k + k * k
            return Biquad(
                b0 = 1.0 / a0,
                b1 = -2.0 / a0,
                b2 = 1.0 / a0,
                a1 = (2.0 * (k * k - 1.0)) / a0,
                a2 = (1.0 - 2.0 * k + k * k) / a0,
            )
        }

        private fun designLowPass2nd(fs: Double, w0: Double): Biquad {
            val k = w0 / (2.0 * fs)
            val a0 = 1.0 + 2.0 * k + k * k
            return Biquad(
                b0 = (k * k) / a0,
                b1 = (2.0 * k * k) / a0,
                b2 = (k * k) / a0,
                a1 = (2.0 * (k * k - 1.0)) / a0,
                a2 = (1.0 - 2.0 * k + k * k) / a0,
            )
        }

        private fun designRealPoles2nd(fs: Double, wa: Double, wb: Double): Biquad {
            val ka = wa / (2.0 * fs)
            val kb = wb / (2.0 * fs)
            val a0 = (1.0 + ka) * (1.0 + kb)
            return Biquad(
                b0 = 1.0 / a0,
                b1 = -2.0 / a0,
                b2 = 1.0 / a0,
                a1 = ((ka - 1.0) * (1.0 + kb) +
                        (1.0 + ka) * (kb - 1.0)) / a0,
                a2 = ((ka - 1.0) * (kb - 1.0)) / a0,
            )
        }
    }

    actual fun startUltrasonicCarrier(scope: CoroutineScope) {
        if (ultrasonicPlaybackJob?.isActive == true) return
        if (hasExternalAudioOutput()) {
            Log.i(TAG, "초음파 캐리어: 외부 오디오 출력이 연결돼 있어 시작하지 않습니다")
            return
        }

        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(ULTRASONIC_PLAYBACK_SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(
                    AudioTrack.getMinBufferSize(
                        ULTRASONIC_PLAYBACK_SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO,
                        AudioFormat.ENCODING_PCM_16BIT
                    ).coerceAtLeast(4096)
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (e: Exception) {
            Log.w(TAG, "초음파 캐리어: AudioTrack 생성 실패로 시작하지 않습니다", e)
            return
        }
        if (track.state != AudioTrack.STATE_INITIALIZED) {
            Log.w(TAG, "초음파 캐리어: AudioTrack 초기화 실패(state=${track.state})로 시작하지 않습니다")
            track.release()
            return
        }

        val job = scope.launch(Dispatchers.IO) {
            try {
                track.play()
                val chunk = ShortArray(4096)
                var n = 0L
                while (isActive) {
                    for (i in chunk.indices) {
                        chunk[i] = (ULTRASONIC_CARRIER_AMPLITUDE * Short.MAX_VALUE *
                                sin(2.0 * PI * ULTRASONIC_CARRIER_HZ * n / ULTRASONIC_PLAYBACK_SAMPLE_RATE))
                            .toInt().toShort()
                        n++
                    }
                    val written = track.write(chunk, 0, chunk.size)
                    if (written < 0) {
                        Log.w(TAG, "초음파 캐리어: write 실패($written)로 멈춥니다")
                        break
                    }
                }
            } catch (e: IllegalStateException) {
                Log.w(TAG, "초음파 캐리어: 재생 중 트랙 상태 오류로 멈춥니다", e)
            } finally {
                releaseCarrierTrack(track)
            }
        }
        job.invokeOnCompletion { releaseCarrierTrack(track) }
        ultrasonicPlaybackJob = job
    }

    actual fun stopUltrasonicCarrier() {
        ultrasonicPlaybackJob?.cancel()
        ultrasonicPlaybackJob = null
    }

    private fun releaseCarrierTrack(track: AudioTrack) {
        runCatching { if (track.playState != AudioTrack.PLAYSTATE_STOPPED) track.stop() }
        runCatching { track.release() }
    }

    private fun hasExternalAudioOutput(): Boolean {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in EXTERNAL_OUTPUT_TYPES }
    }

    private fun findBuiltinAudioDevice(flag: Int, type: Int): AudioDeviceInfo? {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return null
        return audioManager.getDevices(flag).firstOrNull { it.type == type }
    }

    @SuppressLint("MissingPermission")
    actual fun startNoiseSensor(scope: CoroutineScope) {
        if (!hasRecordAudioPermission()) {
            Log.e(TAG, "RECORD_AUDIO 권한 없음 — 소음 측정을 시작할 수 없습니다")
            QaLog.log(QaEvent.MIC, "step" to "start_blocked", "reason" to "permission_denied")
            return
        }
        if (noiseJob?.isActive == true) {
            Log.d(TAG, "소음 측정이 이미 진행 중 — 중복 시작 무시")
            return
        }
        Log.d(TAG, "소음 측정 시작")

        startNoiseMonitoring(scope)

        val sampleRate = getBestSampleRate()
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val bufferSize = maxOf(minBuf, READ_CHUNK_SIZE * 8)

        noiseJob = scope.launch(Dispatchers.IO) {
            val recorder = createAudioRecord(sampleRate, bufferSize)
            val epochSampleCapacity = sampleRate * AccelChannels.EPOCH_SEC
            var epochSampleCount = 0

            val demod = UltrasonicDemodulator(
                sampleRateHz = sampleRate,
                carrierHz = ULTRASONIC_CARRIER_HZ,
            )
            val breathBlock = max(1, (sampleRate / BreathFeatureExtractor.FS).roundToInt())
            val breathStream = BreathFeatureStream()
            var breathBlockSum = 0.0
            var breathBlockCount = 0

            var calibration = resolveCalibration(recorder)
            try {
                recorder.startRecording()
                calibration = resolveCalibration(recorder)

                // 진단 전용: 녹음 경로·활성 마이크·실제 라우팅을 기록한다.
                // 측정 입력이나 보정 계산에는 영향을 주지 않는다.
                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                val unprocessedSupported = audioManager
                    ?.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED)
                    ?: "unknown"
                val activeMicrophones = getActiveMicrophonesDiagnostic(recorder)
                val routedInputDevice = getRoutedInputDeviceDiagnostic(recorder)
                val activeRecordingConfig = runCatching {
                    recorder.activeRecordingConfiguration
                }.getOrNull()

                QaLog.log(
                    QaEvent.MIC,
                    "step" to "audio_route_check",
                    "model" to Build.MODEL,
                    "manufacturer" to Build.MANUFACTURER,
                    "device" to Build.DEVICE,
                    "unprocessedSupported" to unprocessedSupported,
                    "actualAudioSource" to recorder.audioSource,
                    "actualAudioSourceName" to audioSourceName(recorder.audioSource),
                    "capturePathAudioSource" to (
                            activeRecordingConfig?.audioSource?.let(::audioSourceName) ?: "unknown"
                            ),
                    "clientAudioSource" to (
                            activeRecordingConfig?.clientAudioSource?.let(::audioSourceName) ?: "unknown"
                            ),
                    "recordingConfigInputDevice" to audioDeviceDiagnostic(
                        activeRecordingConfig?.audioDevice
                    ),
                    "recordingState" to recorder.recordingState,
                    "sampleRate" to recorder.sampleRate,
                    "audioFormat" to recorder.audioFormat,
                    "channelCount" to recorder.channelCount,
                    "bufferSizeInFrames" to runCatching {
                        recorder.bufferSizeInFrames
                    }.getOrDefault(-1),
                    "routedInputDevice" to routedInputDevice,
                    "activeMicrophones" to activeMicrophones,
                    "fileWrite" to false,
                )
                QaLog.log(
                    QaEvent.MIC,
                    "step" to "recording",
                    "sampleRate" to sampleRate,
                    "source" to recorder.audioSource,
                    "state" to recorder.recordingState,
                    "fileWrite" to false,
                )

                var lastDiagnosticLogMs = 0L
                val hopBuffer = ShortArray(READ_CHUNK_SIZE)
                val aWeightFilter = AWeightingIirFilter(sampleRate)
                val fastWindowSamples = max(1, (sampleRate * 0.125).roundToInt())
                val fastWindowsPerSecond = 8
                var windowSumSq = 0.0
                var windowSampleCount = 0
                // Linear energy × duration. This is intentionally not an arithmetic dB average.
                var secondEnergyTimeSum = 0.0
                var secondDurationSeconds = 0.0
                var secondWindows = 0
                var totalEnergyTimeSum = 0.0
                var totalDurationSeconds = 0.0
                var totalSampleCount = 0L
                var totalSecondCount = 0L
                val measurementStartElapsedMs = SystemClock.elapsedRealtime()
                floorTracker.clear()

                fun consumeSecond(meanSquare: Double, durationSeconds: Double) {
                    if (meanSquare <= 0.0 || durationSeconds <= 0.0) return

                    val rawDbfs = NoiseLevel.energyToDb(meanSquare)
                    floorTracker.add(rawDbfs)
                    val selfNoiseDbfs = NoiseFloorTracker.merge(
                        calibration.storedSelfNoiseDbfs,
                        floorTracker.floorDb()
                    )?.takeIf { it + calibration.offsetDb <= SELF_NOISE_MAX_SPL_DB }
                    val estimatedSplBeforeSelfNoise = rawDbfs + calibration.offsetDb
                    val splEnergy = NoiseLevel.dbToEnergy(estimatedSplBeforeSelfNoise)
                    val selfEnergy = selfNoiseDbfs?.let {
                        NoiseLevel.dbToEnergy(it + calibration.offsetDb)
                    }
                    val estimatedSplAfterSelfNoise = NoiseLevel.energyToDb(
                        NoiseLevel.subtractSelfNoise(splEnergy, selfEnergy)
                    )
                    val db = estimatedSplAfterSelfNoise
                        .toFloat().coerceIn(MIN_REPORT_DB, MAX_REPORT_DB)

                    // LAeq(T)는 보정 후 선형 에너지를 실제 유효 샘플 시간으로 가중해 누적한다.
                    totalEnergyTimeSum += NoiseLevel.dbToEnergy(estimatedSplAfterSelfNoise) * durationSeconds
                    totalDurationSeconds += durationSeconds
                    totalSecondCount++

                    QaLog.log(
                        QaEvent.MIC,
                        "step" to "laeq_1s",
                        "laeq1sDb" to estimatedSplAfterSelfNoise,
                        "durationMs" to (durationSeconds * 1000.0).roundToInt(),
                        "rawAWeightedDbfs" to rawDbfs,
                        "offsetDb" to calibration.offsetDb,
                        "selfNoiseApplied" to (selfEnergy != null),
                    )

                    // 기존 진단 레벨 로그는 5초 간격을 유지한다.
                    val nowMs = SystemClock.elapsedRealtime()
                    if (lastDiagnosticLogMs == 0L ||
                        nowMs - lastDiagnosticLogMs >= DIAGNOSTIC_LOG_INTERVAL_MS
                    ) {
                        lastDiagnosticLogMs = nowMs
                        QaLog.log(
                            QaEvent.MIC,
                            "step" to "level_diagnostic",
                            "model" to Build.MODEL,
                            "actualAudioSource" to recorder.audioSource,
                            "rawAWeightedDbfs" to rawDbfs,
                            "offsetDb" to calibration.offsetDb,
                            "estimatedSplBeforeSelfNoise" to estimatedSplBeforeSelfNoise,
                            "selfNoiseDbfs" to selfNoiseDbfs,
                            "selfNoiseApplied" to (selfEnergy != null),
                            "estimatedSplAfterSelfNoise" to estimatedSplAfterSelfNoise,
                            "reportedSplDb" to db,
                            "minClampDb" to MIN_REPORT_DB,
                            "maxClampDb" to MAX_REPORT_DB,
                        )
                    }
                    noiseBuffer.add(db)
                }

                fun finishPendingAudio() {
                    // 측정 종료/취소 시 125ms 미만의 마지막 샘플도 버리지 않는다.
                    if (windowSampleCount > 0) {
                        val rms = sqrt(windowSumSq / windowSampleCount)
                        val normRatio = (rms / 32768.0).coerceAtLeast(1e-10)
                        val windowDbfs = 20.0 * log10(normRatio)
                        val duration = windowSampleCount.toDouble() / sampleRate
                        secondEnergyTimeSum += NoiseLevel.dbToEnergy(windowDbfs) * duration
                        secondDurationSeconds += duration
                        secondWindows++
                        windowSumSq = 0.0
                        windowSampleCount = 0
                    }
                    if (secondDurationSeconds > 0.0) {
                        consumeSecond(
                            meanSquare = secondEnergyTimeSum / secondDurationSeconds,
                            durationSeconds = secondDurationSeconds,
                        )
                        secondEnergyTimeSum = 0.0
                        secondDurationSeconds = 0.0
                        secondWindows = 0
                    }
                }

                try {
                    while (isActive) {
                        val read = try {
                            recorder.read(hopBuffer, 0, READ_CHUNK_SIZE)
                        } catch (e: Exception) {
                            Log.e(TAG, "소음 측정 중 녹음 권한/상태 문제로 중단", e)
                            QaLog.log(QaEvent.MIC, "step" to "read_failed", "error" to e::class.simpleName)
                            break
                        }
                        if (read <= 0) continue
                        totalSampleCount += read.toLong()

                        for (i in 0 until read) {
                            epochSampleCount++
                            val rawSample = hopBuffer[i].toDouble()

                            demod.processSample(rawSample / 32768.0)
                            breathBlockSum += demod.lastUnwrappedPhase
                            breathBlockCount++
                            if (breathBlockCount >= breathBlock) {
                                breathStream.push(breathBlockSum / breathBlockCount)
                                breathBlockSum = 0.0
                                breathBlockCount = 0
                            }

                            val weightedSample = aWeightFilter.processSample(rawSample)
                            windowSumSq += weightedSample * weightedSample
                            windowSampleCount++

                            if (windowSampleCount >= fastWindowSamples) {
                                val rms = sqrt(windowSumSq / windowSampleCount)
                                val normRatio = (rms / 32768.0).coerceAtLeast(1e-10)
                                val windowDbfs = 20.0 * log10(normRatio)
                                val duration = windowSampleCount.toDouble() / sampleRate
                                secondEnergyTimeSum += NoiseLevel.dbToEnergy(windowDbfs) * duration
                                secondDurationSeconds += duration
                                secondWindows++
                                windowSumSq = 0.0
                                windowSampleCount = 0

                                if (secondWindows >= fastWindowsPerSecond) {
                                    consumeSecond(
                                        meanSquare = secondEnergyTimeSum / secondDurationSeconds,
                                        durationSeconds = secondDurationSeconds,
                                    )
                                    secondEnergyTimeSum = 0.0
                                    secondDurationSeconds = 0.0
                                    secondWindows = 0
                                }
                            }
                        }
                        if (epochSampleCount >= epochSampleCapacity) {
                            epochSampleCount = 0
                            _latestBreathFeatures.store(breathStream.currentFeatures())
                        }
                    }
                } finally {
                    // Cancellation에서도 마지막 불완전 구간을 먼저 집계하고 최종 LAeq(T)를 남긴다.
                    finishPendingAudio()
                    val laeqTotal = if (totalDurationSeconds > 0.0 && totalEnergyTimeSum > 0.0) {
                        NoiseLevel.energyToDb(totalEnergyTimeSum / totalDurationSeconds)
                    } else null
                    QaLog.log(
                        QaEvent.MIC,
                        "step" to "laeq_total",
                        "laeqTDb" to laeqTotal,
                        "durationMs" to (totalDurationSeconds * 1000.0).roundToInt(),
                        "wallDurationMs" to (SystemClock.elapsedRealtime() - measurementStartElapsedMs),
                        "sampleCount" to totalSampleCount,
                        "sampleRate" to sampleRate,
                        "secondCount" to totalSecondCount,
                        "offsetDb" to calibration.offsetDb,
                        "audioSource" to audioSourceName(recorder.audioSource),
                        "result" to if (laeqTotal == null) "insufficient_data" else "ok",
                        "fileWrite" to false,
                    )
                }
            } finally {
                recorder.stop()
                recorder.release()
                saveSelfNoise(floorTracker.floorDb(), calibration.offsetDb)
                QaLog.log(QaEvent.MIC, "step" to "released")
            }
        }
    }

    actual fun stopNoiseSensor() {
        noiseJob?.cancel()
        noiseJob = null
        stopNoiseMonitoring()
    }

    private fun startNoiseMonitoring(scope: CoroutineScope) {
        if (noiseMonitorJob?.isActive == true) return
        noiseMonitorJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                val stats = StatsUtil.computeStats(noiseBuffer.toList())
                _latestNoiseStats.store(stats)
                delay(sampleIntervalMs.milliseconds)
            }
        }
    }

    private fun stopNoiseMonitoring() {
        noiseMonitorJob?.cancel()
        noiseMonitorJob = null
        noiseBuffer.clear()
        _latestNoiseStats.store(StatsUtil.RollingStats())
    }

    private fun getBestSampleRate(): Int {
        // 48 kHz를 우선해 VOICE_RECOGNITION의 Android 호환성 기준(44.1/48 kHz)을 만족시킨다.
        // 입력 장치가 보고한 레이트를 뒤에 추가 후보로 두고 AudioRecord 생성 가능 여부를 확인한다.
        val inputRates = findBuiltinAudioDevice(
            AudioManager.GET_DEVICES_INPUTS,
            AudioDeviceInfo.TYPE_BUILTIN_MIC,
        )?.sampleRates?.filter { it in setOf(48000, 44100, 16000) }.orEmpty()

        val candidates = (listOf(48000, 44100, 16000) + inputRates).distinct()
        for (rate in candidates) {
            val minBuf = AudioRecord.getMinBufferSize(
                rate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf > 0) return rate
        }
        return 44100
    }

    @SuppressLint("MissingPermission")
    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    @Throws(SecurityException::class)
    private fun createAudioRecord(sampleRate: Int, bufferSize: Int): AudioRecord {
        if (!hasRecordAudioPermission()) {
            throw SecurityException("RECORD_AUDIO permission is missing.")
        }

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val unprocessedSupportValue = audioManager
            ?.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED)
        val unprocessedSupported = unprocessedSupportValue.equals("true", ignoreCase = true)

        // AudioRecord 초기화 성공만으로 UNPROCESSED 지원이 보장되지는 않는다.
        // Android가 지원한다고 명시한 경우에만 UNPROCESSED 경로를 요청한다.
        val unprocessed = if (unprocessedSupported) {
            runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.UNPROCESSED,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize
                )
            }.getOrNull()
        } else {
            null
        }
        val unprocessedInitialized =
            unprocessed?.state == AudioRecord.STATE_INITIALIZED

        QaLog.log(
            QaEvent.MIC,
            "step" to "audio_source_candidate",
            "model" to Build.MODEL,
            "unprocessedSupported" to (unprocessedSupportValue ?: "unknown"),
            "unprocessedAttempted" to unprocessedSupported,
            "requestedSource" to if (unprocessedSupported) "UNPROCESSED" else "VOICE_RECOGNITION",
            "unprocessedInitialized" to unprocessedInitialized,
            "unprocessedState" to (unprocessed?.state ?: AudioRecord.STATE_UNINITIALIZED),
            "sampleRateRequested" to sampleRate,
            "bufferSizeBytesRequested" to bufferSize,
        )

        val record = if (unprocessedInitialized && unprocessed != null) {
            unprocessed
        } else {
            unprocessed?.release()
            val fallback = runCatching {
                AudioRecord(
                    // UNPROCESSED 미지원 기기는 VOICE_RECOGNITION 경로를 사용한다.
                    // Android CDD상 이 소스는 기본적으로 AGC/노이즈 억제가 비활성화된다.
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize
                )
            }.getOrElse { throwable ->
                QaLog.log(
                    QaEvent.MIC,
                    "step" to "audio_source_fallback_failed",
                    "fallbackSource" to "VOICE_RECOGNITION",
                    "error" to (throwable::class.simpleName ?: "Unknown"),
                    "message" to (throwable.message ?: ""),
                )
                throw SecurityException(
                    "Failed to initialize VOICE_RECOGNITION AudioRecord: ${throwable.message}",
                    throwable
                )
            }

            if (fallback.state != AudioRecord.STATE_INITIALIZED) {
                val state = fallback.state
                fallback.release()
                QaLog.log(
                    QaEvent.MIC,
                    "step" to "audio_source_fallback_failed",
                    "fallbackSource" to "VOICE_RECOGNITION",
                    "state" to state,
                )
                throw IllegalStateException(
                    "VOICE_RECOGNITION AudioRecord is not initialized (state=$state)"
                )
            }

            QaLog.log(
                QaEvent.MIC,
                "step" to "audio_source_fallback",
                "fallbackSource" to "VOICE_RECOGNITION",
                "reason" to if (unprocessedSupported) {
                    "unprocessed_initialization_failed"
                } else {
                    "unprocessed_not_supported"
                },
            )
            fallback
        }

        val preferredInputDevice = findBuiltinAudioDevice(
            AudioManager.GET_DEVICES_INPUTS,
            AudioDeviceInfo.TYPE_BUILTIN_MIC
        )
        runCatching {
            preferredInputDevice?.let { record.preferredDevice = it }
        }.onFailure { error ->
            Log.w(TAG, "내장 마이크 preferredDevice 설정 실패", error)
        }

        // 입력 소스/샘플레이트/입력 장치가 바뀌면 이전 경로의 자체 잡음 및
        // 사용자 보정 오프셋은 유효하지 않으므로 초기화한다.
        val calibrationSignature = listOf(
            Build.MANUFACTURER,
            Build.MODEL,
            record.audioSource.toString(),
            record.sampleRate.toString(),
            preferredInputDevice?.type?.toString() ?: "no-device-type",
            preferredInputDevice?.address ?: "no-address",
        ).joinToString("|")
        val previousCalibrationSignature =
            calibrationPrefs.getString(KEY_CALIBRATION_SIGNATURE, null)
        if (previousCalibrationSignature != calibrationSignature) {
            val hadPreviousCalibration =
                calibrationPrefs.contains(KEY_SELF_NOISE_DBFS) ||
                        calibrationPrefs.contains(KEY_USER_OFFSET_DB)
            calibrationPrefs.edit()
                .remove(KEY_SELF_NOISE_DBFS)
                .remove(KEY_USER_OFFSET_DB)
                .putString(KEY_CALIBRATION_SIGNATURE, calibrationSignature)
                .apply()
            QaLog.log(
                QaEvent.MIC,
                "step" to "calibration_state_reset",
                "reason" to "input_path_changed",
                "previousSignature" to (previousCalibrationSignature ?: "none"),
                "newSignature" to calibrationSignature,
                "hadPreviousCalibration" to hadPreviousCalibration,
            )
        }

        // Galaxy S24 + VOICE_RECOGNITION + 48 kHz 전용 현장 보정.
        // 고정값을 저장하므로 측정 재시작 시 보정값이 중복 누적되지 않는다.
        if (
            Build.MODEL == CALIBRATED_DEVICE_MODEL &&
            record.audioSource == CALIBRATED_AUDIO_SOURCE &&
            record.sampleRate == CALIBRATED_SAMPLE_RATE
        ) {
            calibrationPrefs.edit()
                .putFloat(KEY_USER_OFFSET_DB, CALIBRATED_USER_OFFSET_DB)
                .apply()

            QaLog.log(
                QaEvent.MIC,
                "step" to "device_calibration_applied",
                "model" to Build.MODEL,
                "audioSource" to audioSourceName(record.audioSource),
                "sampleRate" to record.sampleRate,
                "userOffsetDb" to CALIBRATED_USER_OFFSET_DB,
                "expectedOffsetDb" to 112.727,
            )
        }

        QaLog.log(
            QaEvent.MIC,
            "step" to "audio_source_selected",
            "selectedAudioSource" to record.audioSource,
            "selectedAudioSourceName" to audioSourceName(record.audioSource),
            "recordState" to record.state,
            "preferredInputDevice" to audioDeviceDiagnostic(preferredInputDevice),
        )

        return record
    }

    private fun getActiveMicrophonesDiagnostic(recorder: AudioRecord): String {
        return runCatching {
            val microphones = recorder.activeMicrophones
            if (microphones.isEmpty()) {
                "none"
            } else {
                microphones.joinToString(separator = ";") { mic ->
                    "type=${mic.type}," +
                            "sensitivityDbfs=${mic.sensitivity}," +
                            "location=${mic.location}," +
                            "address=${mic.address}," +
                            "group=${mic.group}"
                }
            }
        }.getOrElse { error ->
            "error:${error::class.simpleName}:${error.message.orEmpty()}"
        }
    }

    private fun getRoutedInputDeviceDiagnostic(recorder: AudioRecord): String {
        return runCatching {
            audioDeviceDiagnostic(recorder.routedDevice)
        }.getOrElse { error ->
            "error:${error::class.simpleName}:${error.message.orEmpty()}"
        }
    }

    private fun audioDeviceDiagnostic(device: AudioDeviceInfo?): String {
        if (device == null) return "null"
        return "id=${device.id}," +
                "type=${device.type}," +
                "productName=${device.productName}," +
                "address=${device.address}," +
                "sampleRates=${device.sampleRates.joinToString(",")}"
    }

    private fun audioSourceName(source: Int): String = when (source) {
        MediaRecorder.AudioSource.UNPROCESSED -> "UNPROCESSED"
        MediaRecorder.AudioSource.VOICE_RECOGNITION -> "VOICE_RECOGNITION"
        MediaRecorder.AudioSource.MIC -> "MIC"
        MediaRecorder.AudioSource.CAMCORDER -> "CAMCORDER"
        MediaRecorder.AudioSource.VOICE_COMMUNICATION -> "VOICE_COMMUNICATION"
        MediaRecorder.AudioSource.DEFAULT -> "DEFAULT"
        else -> "UNKNOWN($source)"
    }

    private val floorTracker = NoiseFloorTracker()

    private val calibrationPrefs by lazy {
        context.getSharedPreferences(CALIBRATION_PREFS, Context.MODE_PRIVATE)
    }

    private class Calibration(val offsetDb: Double, val storedSelfNoiseDbfs: Double?)

    private fun resolveCalibration(recorder: AudioRecord): Calibration {
        val osSensitivity = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                recorder.activeMicrophones
                    .sortedByDescending { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }
                    .map { it.sensitivity.toDouble() }
                    .firstOrNull {
                        it != MicrophoneInfo.SENSITIVITY_UNKNOWN.toDouble() && it in -80.0..0.0
                    }
            }.getOrNull()
        } else null

        val activeMicrophonesDiagnostic = getActiveMicrophonesDiagnostic(recorder)
        QaLog.log(
            QaEvent.MIC,
            "step" to "microphone_sensitivity_candidates",
            "model" to Build.MODEL,
            "osSensitivityDbfs" to (osSensitivity?.toString() ?: "unknown"),
            "activeMicrophones" to activeMicrophonesDiagnostic,
        )

        val modelSensitivity = DEVICE_MODEL_MIC_SENSITIVITY_DBFS[Build.MODEL]

        // MicrophoneInfo.getSensitivity()와 모델별 테이블은 94 dB SPL 기준이다.
        // VOICE_RECOGNITION의 CDD 권장 기준은 90 dB SPL에서 -22.35 dBFS이므로
        // OS/기기별 감도값이 없을 때에는 기준 SPL도 90 dB로 함께 적용한다.
        val sensitivity: Double
        val referenceSplDb: Double
        val source: String
        when {
            osSensitivity != null -> {
                sensitivity = osSensitivity
                referenceSplDb = REFERENCE_SPL_DB
                source = "os"
            }
            modelSensitivity != null -> {
                sensitivity = modelSensitivity
                referenceSplDb = REFERENCE_SPL_DB
                source = "model_table"
            }
            recorder.audioSource == MediaRecorder.AudioSource.VOICE_RECOGNITION -> {
                sensitivity = CDD_VOICE_RECOGNITION_SENSITIVITY_DBFS
                referenceSplDb = CDD_VOICE_RECOGNITION_REFERENCE_SPL_DB
                source = "cdd_voice_recognition_nominal"
            }
            else -> {
                sensitivity = CDD_UNPROCESSED_SENSITIVITY_DBFS
                referenceSplDb = REFERENCE_SPL_DB
                source = "cdd_unprocessed_nominal"
            }
        }

        val userOffset = calibrationPrefs.getFloat(KEY_USER_OFFSET_DB, 0f).toDouble()
        val stored = calibrationPrefs.takeIf { it.contains(KEY_SELF_NOISE_DBFS) }
            ?.getFloat(KEY_SELF_NOISE_DBFS, 0f)?.toDouble()
        val offset = referenceSplDb - sensitivity + userOffset
        val isNominalEstimate = source.startsWith("cdd_")

        QaLog.log(
            QaEvent.MIC,
            "step" to "calibration",
            "sensitivityDbfs" to sensitivity,
            "referenceSplDb" to referenceSplDb,
            "source" to source,
            "estimated" to isNominalEstimate,
            "userOffsetDb" to userOffset,
            "offsetDb" to offset,
            "selfNoiseDbfs" to stored,
            "model" to Build.MODEL,
            "audioSource" to audioSourceName(recorder.audioSource),
        )
        return Calibration(offset, stored)
    }

    private fun saveSelfNoise(tonightDbfs: Double?, offsetDb: Double) {
        if (tonightDbfs == null || tonightDbfs + offsetDb > SELF_NOISE_MAX_SPL_DB) return
        val stored = calibrationPrefs.takeIf { it.contains(KEY_SELF_NOISE_DBFS) }
            ?.getFloat(KEY_SELF_NOISE_DBFS, 0f)?.toDouble()
        val merged = NoiseFloorTracker.merge(stored, tonightDbfs) ?: return
        calibrationPrefs.edit().putFloat(KEY_SELF_NOISE_DBFS, merged.toFloat()).apply()
    }

    fun applyUserCalibration(referenceDb: Float, measuredDb: Float) {
        val current = calibrationPrefs.getFloat(KEY_USER_OFFSET_DB, 0f)
        calibrationPrefs.edit().putFloat(KEY_USER_OFFSET_DB, current + (referenceDb - measuredDb)).apply()
    }

    private fun hasRecordAudioPermission(): Boolean = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED
}
