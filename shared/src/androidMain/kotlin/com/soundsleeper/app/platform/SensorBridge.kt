package com.soundsleeper.app.platform

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresPermission
import androidx.core.content.ContextCompat
import com.soundsleeper.app.util.CircularFloatBuffer
import com.soundsleeper.app.util.SleepFeatureBuilder
import com.soundsleeper.app.util.StatsUtil
import com.soundsleeper.app.util.UltrasonicDemodulator
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.math.*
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
    private val gyroBuffer = CircularFloatBuffer(bufferSize * 3)

    private val _latestNoiseStats = AtomicReference(StatsUtil.RollingStats())
    private val _latestGyroStats = AtomicReference(StatsUtil.RollingStats())

    actual val latestNoiseStats: StatsUtil.RollingStats get() = _latestNoiseStats.load()
    actual val latestGyroStats: StatsUtil.RollingStats get() = _latestGyroStats.load()

    private var noiseMonitorJob: Job? = null
    private var gyroMonitorJob: Job? = null
    // -------------------------------------------------------------

    // --- 신규(Phase 8): raw 오디오 에포크 보존 ---
    // 기존 dB 소음 계산(noiseBuffer)과 완전히 별개로 동작하는 병렬 경로입니다. 같은 녹음
    // 스트림(AudioRecord)의 hop을 함께 읽기만 하고, dB 계산 로직은 전혀 건드리지 않습니다.
    private val _latestAudioEpoch = AtomicReference<FloatArray?>(null)

    /**
     * 가장 최근에 완성된 30초 오디오 에포크(16kHz로 리샘플링된 raw 샘플, [-1,1] 정규화)를
     * 꺼내고 내부 상태를 비웁니다. 아직 완성된 에포크가 없으면 null을 반환합니다.
     * [SleepAnalyzer]가 한 epoch 분석마다 한 번씩 호출해 멜스펙토그램 계산 입력으로 씁니다.
     */
    fun consumeLatestAudioEpoch(): FloatArray? {
        val value = _latestAudioEpoch.load()
        if (value != null) _latestAudioEpoch.store(null)
        return value
    }

    // --- 실험적(Phase 9): 초음파 도플러 호흡 감지 ---
    // ml/script/ultrasonic_breath_sensing.py 로 검증하고 UltrasonicDemodulator/
    // UltrasonicBreathSensor 로 실기기 교차검증까지 마친 프로토타입을, 소음측정용
    // AudioRecord 스트림(마이크를 두 번 열지 않기 위해)에 "같이 얹어" 돌린다.
    //
    // ⚠️ 아직 수면 단계 판정(모델 입력이나 디코더 규칙)에는 전혀 쓰이지 않는다 —
    // 에포크마다 추정치를 로그로만 남기는 **관찰 단계**다. 실측으로 유용성이 더
    // 쌓이면 SleepHypnogramDecoder 쪽 규칙(apply_mic_rules 같은)으로 연결한다.
    private val _latestBreathRateBpm = AtomicReference<Float?>(null)

    /** 가장 최근에 완성된 30초 구간의 추정 호흡수(회/분)를 꺼내고 비운다. 아직 없으면 null. */
    actual fun consumeLatestBreathRateBpm(): Float? {
        val value = _latestBreathRateBpm.load()
        if (value != null) _latestBreathRateBpm.store(null)
        return value
    }

    private var ultrasonicTrack: AudioTrack? = null
    private var ultrasonicPlaybackJob: Job? = null

    /** 선형보간으로 샘플레이트를 바꿉니다(SleepFeatureBuilder.resampleTo와 같은 방식). */
    private fun resampleAudioLinear(src: FloatArray): FloatArray {
        val targetLength = SleepFeatureBuilder.AUDIO_SAMPLE_RATE * AccelChannels.EPOCH_SEC
        if (src.isEmpty()) return FloatArray(targetLength)
        if (src.size == 1) return FloatArray(targetLength) { src[0] }
        val ratio = (src.size - 1).toFloat() / (targetLength - 1).toFloat()
        return FloatArray(targetLength) { i ->
            val srcIndex = i * ratio
            val lo = srcIndex.toInt().coerceIn(0, src.size - 1)
            val hi = (lo + 1).coerceAtMost(src.size - 1)
            val frac = srcIndex - lo
            src[lo] + (src[hi] - src[lo]) * frac
        }
    }

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private var gyroscopeListener: SensorEventListener? = null
    private var noiseJob: Job? = null

    companion object {
        private const val TAG = "AndroidSensorBridge"
        private const val BASE_SPL_OFFSET_DB = 94.0
        private const val NOISE_FLOOR_DB = 30.0
        private const val FFT_SIZE = 1024
        private const val HOP_SIZE = FFT_SIZE / 2
        private const val F1_SQ = 20.6 * 20.6
        private const val F2_SQ = 107.7 * 107.7
        private const val F3_SQ = 737.9 * 737.9
        private const val F4_SQ = 12200.0 * 12200.0
        private val SPL_LINEAR_SCALE = 10.0.pow(BASE_SPL_OFFSET_DB / 10.0)

        // 실기기 교차검증(오차 1회/분 이내)에 썼던 값 그대로. ml/script/
        // ultrasonic_breath_sensing.py 의 CARRIER_HZ 와 같은 값이어야 서로 비교 가능하다.
        private const val ULTRASONIC_CARRIER_HZ = 15000.0
        private const val ULTRASONIC_PLAYBACK_SAMPLE_RATE = 48000

        // 💡 소음측정 정확도 개선: 이름과 달리 기기별 값이 아니라 전 기기에 동일하게 적용되는
        // 일반적인 마이크 주파수 보정 커브였습니다(DEVICE_FREQ_CORRECTION_DB라는 이름이 오해의
        // 소지가 있어 명확히 함). 특정 기기 모델의 실측 보정값이 확보되면
        // DEVICE_MODEL_FREQ_CORRECTION_DB에 Build.MODEL을 키로 추가하면 해당 기기에서만
        // 다른 커브가 적용되도록 구조를 마련해두었습니다 — 다만 실측 데이터가 없는 지금은
        // 비워두고 모든 기기가 GENERIC 커브를 사용합니다.
        private val GENERIC_MIC_FREQ_CORRECTION_DB = mapOf(
            63 to 2.0, 125 to 1.5, 250 to 1.0, 500 to 0.5,
            1000 to 0.0, 2000 to -0.5, 4000 to -1.0, 8000 to 1.0, 16000 to 3.0
        )
        private val DEVICE_MODEL_FREQ_CORRECTION_DB: Map<String, Map<Int, Double>> = emptyMap()
    }

    private val hannWindow: DoubleArray = DoubleArray(FFT_SIZE) { n ->
        0.5 * (1.0 - cos(2.0 * PI * n / (FFT_SIZE - 1)))
    }
    private val hannPowerCorrection: Double = FFT_SIZE.toDouble() / hannWindow.sumOf { it * it }

    // --- 자이로스코프 센서 제어 ---
    /**
     * 자이로스코프 센서를 등록해 X/Y/Z 회전 속도를 최대 속도(SENSOR_DELAY_FASTEST)로 수집한다.
     * 이 값은 BCG(심박 추출) 등 통계용 롤링 버퍼([gyroBuffer])에 쌓이며, [AndroidTrackingManager]가
     * 직접 쓰는 가속도/자이로 분류 파이프라인과는 별개의 경로다.
     */
    actual fun startGyroscopeSensor(scope: CoroutineScope) {
        startGyroscopeMonitoring(scope)

        val gyroSensor = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        if (gyroSensor == null) {
            Log.w(TAG, "자이로스코프 센서를 지원하지 않는 기기입니다")
            return
        }

        gyroscopeListener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type == Sensor.TYPE_GYROSCOPE) {
                    // ⭕ 해결책: 원시 자료형(Float) 배열을 명시적으로 독립 복제(clone)하여 담거나
                    // 각각의 값을 primitive 형태로 완벽하게 분리하여 동기화 버퍼에 누적합니다.
                    val x = event.values[0]
                    val y = event.values[1]
                    val z = event.values[2]

                    synchronized(gyroBuffer) {
                        gyroBuffer.add(x)
                        gyroBuffer.add(y)
                        gyroBuffer.add(z)
                    }
                }
            }
            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {

            }
        }

        sensorManager.registerListener(
            gyroscopeListener,
            gyroSensor,
            SensorManager.SENSOR_DELAY_FASTEST // 💡 심박 추출(BCG)을 위해 최대한 빠른 속도로 수집
        )
    }

    /** 자이로스코프 리스너를 해제하고 통계 모니터링 루프도 함께 멈춘다. */
    actual fun stopGyroscopeSensor() {
        gyroscopeListener?.let { sensorManager.unregisterListener(it) }
        gyroscopeListener = null
        stopGyroscopeMonitoring()
    }

    // --- 초음파 캐리어 재생(실험적, Phase 9) ---
    /**
     * 호흡 감지용 캐리어 순음을 세션 내내 끊김 없이(위상 누산기 방식, 루프 경계 클릭 없음)
     * 재생한다. 블루투스가 연결돼 있어도 **내장 스피커로 강제**한다 — 이 기법은 "폰
     * 스피커 소리가 몸에 반사돼 폰 마이크로 돌아오는" 것이 전제라, 이어폰으로 나가면
     * 원천적으로 무의미해진다(실기기 실측으로 확인).
     *
     * 수면음악(ExoPlayer, 별도 AudioTrack)과 동시에 재생된다 — 서로 다른 AudioTrack 인스턴스는
     * AudioFlinger가 자동으로 섞어 준다. 노트북/폰 양쪽에서 검증한 수치(오차 1회/분 이내)가
     * 음악 없이 잰 것이라, 음악과 함께일 때도 똑같이 잘 분리되는지는 아직 실측 전이다.
     */
    actual fun startUltrasonicCarrier(scope: CoroutineScope) {
        if (ultrasonicPlaybackJob?.isActive == true) return

        val track = AudioTrack.Builder()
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

        findBuiltinAudioDevice(AudioManager.GET_DEVICES_OUTPUTS, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
            ?.let { track.preferredDevice = it }
            ?: Log.w(TAG, "초음파 캐리어: 내장 스피커를 찾지 못함 — 현재 라우팅을 그대로 씁니다")

        track.play()
        ultrasonicTrack = track

        ultrasonicPlaybackJob = scope.launch(Dispatchers.IO) {
            val chunk = ShortArray(4096)
            var n = 0L
            while (isActive) {
                for (i in chunk.indices) {
                    chunk[i] = (0.9 * Short.MAX_VALUE *
                        sin(2.0 * PI * ULTRASONIC_CARRIER_HZ * n / ULTRASONIC_PLAYBACK_SAMPLE_RATE))
                        .toInt().toShort()
                    n++
                }
                track.write(chunk, 0, chunk.size)
            }
        }
    }

    /** 초음파 캐리어 재생을 멈추고 자원을 해제한다. */
    actual fun stopUltrasonicCarrier() {
        ultrasonicPlaybackJob?.cancel()
        ultrasonicPlaybackJob = null
        ultrasonicTrack?.let { it.stop(); it.release() }
        ultrasonicTrack = null
    }

    /** 내장 스피커/마이크를 [AudioManager.getDevices]에서 직접 찾는다(블루투스 등 외장 장치 배제용). */
    private fun findBuiltinAudioDevice(flag: Int, type: Int): AudioDeviceInfo? {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return null
        return audioManager.getDevices(flag).firstOrNull { it.type == type }
    }

    // --- 소음 센서 제어 ---
    /**
     * 마이크로 주변 소음(dB)을 실시간 측정한다. 이 측정 화면 전체에서 유일하게 raw 오디오를
     * 다루는 경로로, AudioRecord → 1024pt FFT([computeFrameEnergy]) → A-weighting/기기 보정
     * ([buildPerBinGain]) → attack/release 스무딩 → dB SPL 변환까지 거쳐 [noiseBuffer]에 쌓는다.
     * 여기서 만들어진 dB 값은 raw 파형이 아니라 스칼라 하나뿐이며, 측정 화면의 소음 표시와
     * [AndroidTrackingManager]의 환경(EnvironmentFeature) 계산에 쓰인다.
     */
    @SuppressLint("MissingPermission")
    actual fun startNoiseSensor(scope: CoroutineScope) {
        if (!hasRecordAudioPermission()) {
            Log.e(TAG, "RECORD_AUDIO 권한 없음 — 소음 측정을 시작할 수 없습니다")
            return
        }
        // 🐛 버그 수정: 트래킹 시작 경로가 TrackingViewModel.StartTracking(화면 쪽, 빠른
        // 선점용)과 AndroidTrackingManager.performStart(서비스 쪽, 본 파이프라인) 두 곳에서
        // 모두 이 함수를 불렀다. noiseJob이 단일 var라 두 번째 호출이 참조를 덮어쓰면서
        // 첫 번째 AudioRecord가 취소되지 않고 고아로 남아, 측정이 끝난 뒤에도 마이크가
        // 계속 열려 있었다. 이미 돌고 있으면 다시 시작하지 않는다.
        if (noiseJob?.isActive == true) {
            Log.d(TAG, "소음 측정이 이미 진행 중 — 중복 시작 무시")
            return
        }
        Log.d(TAG, "소음 측정 시작")

        // 1. 소음 통계 모니터링 루프 자체 구동
        startNoiseMonitoring(scope)

        val sampleRate = getBestSampleRate()
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val bufferSize = maxOf(minBuf, FFT_SIZE * 4)
        val perBinGain = buildPerBinGain(sampleRate)

        noiseJob = scope.launch(Dispatchers.IO) {
            val recorder = createAudioRecord(sampleRate, bufferSize)
            // 신규(Phase 8): 30초치 raw 오디오를 native 샘플레이트로 모았다가 16kHz로
            // 리샘플링해 한 epoch씩 내보냅니다. dB 계산과 같은 녹음 스트림을 함께 읽기만
            // 하므로, 아래 dB 관련 코드는 전혀 바뀌지 않습니다.
            val audioEpochCapacity = sampleRate * AccelChannels.EPOCH_SEC
            var audioEpochBuf = FloatArray(audioEpochCapacity)
            var audioEpochIdx = 0

            // 실험적(Phase 9): 같은 스트림에 초음파 복조를 "얹는다" — 마이크를 두 번
            // 열지 않는다. 실기기 교차검증에선 10초 창(ULTRASONIC_BREATH_WINDOW_SAMPLES)
            // 이 더 잘 맞았지만, 여기는 기존 파이프라인의 30초 에포크 경계에 맞춰서
            // 한 에포크(audioEpochBuf와 같은 경계)마다 한 번 추정한다 — 창이 길어진 만큼
            // 반응은 느리지만 다른 30초 주기 신호(가속도/소음)와 같은 리듬으로 나온다.
            val breathDecimation = 480
            val demod = UltrasonicDemodulator(
                sampleRateHz = sampleRate,
                carrierHz = ULTRASONIC_CARRIER_HZ,
                breathDecimationFactor = breathDecimation,
            )
            val breathCapacity = audioEpochCapacity / breathDecimation + 1
            var breathBuf = DoubleArray(breathCapacity)
            var breathIdx = 0
            var sampleCounter = 0

            try {
                recorder.startRecording()
                val slidingBuffer = ShortArray(FFT_SIZE)
                val hopBuffer = ShortArray(HOP_SIZE)
                val fftReal = DoubleArray(FFT_SIZE)
                val fftImag = DoubleArray(FFT_SIZE)

                val alphaAttack = 1.0 - exp(-HOP_SIZE.toDouble() / (sampleRate * 0.035))
                val alphaRelease = 1.0 - exp(-HOP_SIZE.toDouble() / (sampleRate * 1.5))
                var smoothedEnergy = 10.0.pow(NOISE_FLOOR_DB / 10.0)
                var isBufferReady = false

                while (isActive) {
                    // 측정 도중 설정에서 RECORD_AUDIO 권한을 꺼버리면 read()가
                    // SecurityException을 던진다. 이 바깥 try가 없으면 그대로 서비스
                    // 코루틴 스코프까지 전파되어 측정 전체가 크래시로 끝난다 — 소음 측정만
                    // 조용히 멈추고 나머지(가속도/자이로/모델)는 계속 돌게 한다.
                    val read = try {
                        recorder.read(hopBuffer, 0, HOP_SIZE)
                    } catch (e: Exception) {
                        Log.e(TAG, "소음 측정 중 녹음 권한/상태 문제로 중단", e)
                        break
                    }
                    if (read < HOP_SIZE) continue

                    // 신규(Phase 8): 이번 hop의 raw 샘플을 현재 오디오 에포크 버퍼에 쌓습니다.
                    // 버퍼가 30초치(native rate 기준)로 가득 차면 16kHz로 리샘플링해 내보내고
                    // 새 에포크를 시작합니다 — dB 계산의 워밍업 여부(isBufferReady)와 무관하게
                    // 항상 쌓습니다(오디오 에포크 경계가 dB 계산 워밍업과 맞을 필요는 없음).
                    for (i in 0 until HOP_SIZE) {
                        if (audioEpochIdx < audioEpochBuf.size) {
                            audioEpochBuf[audioEpochIdx++] = hopBuffer[i] / 32768f
                        }

                        // 실험적(Phase 9): 같은 샘플을 초음파 복조기에도 흘려보낸다.
                        // processSample은 매 샘플 호출해야 내부 위상/필터 상태가 정확하다 —
                        // 다운샘플링은 demod 내부(breathDecimationFactor)에서 처리하므로
                        // 여기서는 그 간격으로만 결과를 받아 적재한다.
                        val breath = demod.processSample(hopBuffer[i] / 32768.0)
                        sampleCounter++
                        if (sampleCounter >= breathDecimation) {
                            sampleCounter = 0
                            if (breathIdx < breathBuf.size) breathBuf[breathIdx++] = breath
                        }
                    }
                    if (audioEpochIdx >= audioEpochBuf.size) {
                        _latestAudioEpoch.store(resampleAudioLinear(audioEpochBuf))
                        audioEpochBuf = FloatArray(audioEpochCapacity)
                        audioEpochIdx = 0

                        _latestBreathRateBpm.store(
                            estimateBreathBpmByZeroCrossing(breathBuf, breathIdx, sampleRate.toDouble() / breathDecimation)
                        )
                        breathBuf = DoubleArray(breathCapacity)
                        breathIdx = 0
                    }

                    System.arraycopy(slidingBuffer, HOP_SIZE, slidingBuffer, 0, HOP_SIZE)
                    System.arraycopy(hopBuffer, 0, slidingBuffer, HOP_SIZE, HOP_SIZE)

                    if (!isBufferReady) {
                        isBufferReady = true
                        continue
                    }

                    val frameEnergy =
                        computeFrameEnergy(slidingBuffer, fftReal, fftImag, perBinGain)
                    val floorEnergy = 10.0.pow(NOISE_FLOOR_DB / 10.0)
                    val gatedEnergy = maxOf(frameEnergy * SPL_LINEAR_SCALE, floorEnergy)

                    val alpha = if (gatedEnergy > smoothedEnergy) alphaAttack else alphaRelease
                    smoothedEnergy = alpha * gatedEnergy + (1.0 - alpha) * smoothedEnergy

                    val dBSpl = 10.0 * log10(smoothedEnergy)
                    val finalDb = dBSpl.toFloat().coerceIn(NOISE_FLOOR_DB.toFloat(), 120f)

                    noiseBuffer.add(finalDb) // 모니터 클래스 대신 내부 버퍼에 직접 추가
                }
            } finally {
                recorder.stop()
                recorder.release()
            }
        }
    }

    /** 녹음 코루틴을 취소하고 소음 통계 모니터링 루프도 멈춘 뒤 버퍼를 비운다. */
    actual fun stopNoiseSensor() {
        noiseJob?.cancel()
        noiseJob = null

        // 소음 통계 모니터링 루프 정지 및 버퍼 비우기
        stopNoiseMonitoring()
    }

    // -------------------------------------------------------------
    // [통합된 내부 연산 메소드] 기존 SensorStatsMonitor의 연산 루프 분할 구현
    // -------------------------------------------------------------
    /** [sampleIntervalMs]마다 소음 버퍼의 평균/최대/최소 등을 계산해 [latestNoiseStats]에 반영한다. */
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

    /** 소음 통계 루프를 멈추고 버퍼/통계를 초기 상태로 되돌린다. */
    private fun stopNoiseMonitoring() {
        noiseMonitorJob?.cancel()
        noiseMonitorJob = null
        noiseBuffer.clear()
        _latestNoiseStats.store(StatsUtil.RollingStats())
    }

    /** [sampleIntervalMs]마다 자이로 버퍼의 통계를 계산해 [latestGyroStats]에 반영한다. */
    private fun startGyroscopeMonitoring(scope: CoroutineScope) {
        if (gyroMonitorJob?.isActive == true) return
        gyroMonitorJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                val stats = StatsUtil.computeStats(gyroBuffer.toList())
                _latestGyroStats.store(stats)
                delay(sampleIntervalMs.milliseconds)
            }
        }
    }

    /** 자이로 통계 루프를 멈추고 버퍼/통계를 초기 상태로 되돌린다. */
    private fun stopGyroscopeMonitoring() {
        gyroMonitorJob?.cancel()
        gyroMonitorJob = null
        gyroBuffer.clear()
        _latestGyroStats.store(StatsUtil.RollingStats())
    }
    // -------------------------------------------------------------

    // 💡 소음측정 정확도 개선: 이전에는 44100Hz로 고정되어 있었습니다. 기기의 실제 오디오
    // 입력 네이티브 샘플레이트를 먼저 시도하고, AudioRecord가 지원하지 않으면 흔히 쓰이는
    // 샘플레이트로 순서대로 폴백합니다.
    /** 기기의 네이티브 샘플레이트를 먼저 시도하고, AudioRecord가 받아주지 않으면 흔한 값들로 폴백한다. */
    private fun getBestSampleRate(): Int {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val nativeRate = audioManager
            ?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)
            ?.toIntOrNull()

        val candidates = listOfNotNull(nativeRate, 44100, 48000, 16000).distinct()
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

    /** 마이크 입력을 여는 AudioRecord를 생성한다. UNPROCESSED 소스를 먼저 시도하고 실패하면 MIC로 폴백한다. */
    @SuppressLint("MissingPermission")
    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    @Throws(SecurityException::class)
    private fun createAudioRecord(sampleRate: Int, bufferSize: Int): AudioRecord {
        if (!hasRecordAudioPermission()) {
            throw SecurityException("RECORD_AUDIO permission is missing.")
        }
        // UNPROCESSED 오디오 소스 시도 후 실패 시 MIC로 폴백하는 기존 구조 유지
        val unprocessed = AudioRecord(
            MediaRecorder.AudioSource.UNPROCESSED,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize
        )
        val record = if (unprocessed.state == AudioRecord.STATE_INITIALIZED) {
            unprocessed
        } else {
            unprocessed.release()
            runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize
                )
            }.getOrElse { throwable ->
                throw SecurityException("Failed to initialize AudioRecord: ${throwable.message}", throwable)
            }
        }
        // 🐛 초음파 프로토타입 디버깅으로 드러난 문제: 블루투스 이어폰이 연결돼 있으면
        // 녹음이(기기에 따라 HFP로) 이어폰 마이크로 갈 수 있다. 소음측정도 "폰이 놓인
        // 자리의 소음"을 재는 게 목적이라 이어폰 마이크로 새면 똑같이 틀린 값이 된다.
        // 내장 마이크로 강제한다(찾지 못하면 기존 라우팅 그대로).
        findBuiltinAudioDevice(AudioManager.GET_DEVICES_INPUTS, AudioDeviceInfo.TYPE_BUILTIN_MIC)
            ?.let { record.preferredDevice = it }
        return record
    }

    /**
     * 한 프레임(FFT_SIZE 샘플)에 Hann 윈도우를 씌워 FFT를 돌리고, 각 주파수 빈에
     * A-weighting/기기 보정 게인([perBinGain])을 곱해 합산한 뒤 평균 에너지로 정규화한다.
     * 이 값이 그대로 dB SPL 계산의 입력이 된다.
     */
    private fun computeFrameEnergy(
        frame: ShortArray,
        fftReal: DoubleArray,
        fftImag: DoubleArray,
        perBinGain: DoubleArray
    ): Double {
        for (i in 0 until FFT_SIZE) {
            fftReal[i] = (frame[i].toDouble() / 32768.0) * hannWindow[i]
            fftImag[i] = 0.0
        }
        fftInPlace(fftReal, fftImag)

        var totalEnergy = 0.0
        for (i in 1 until FFT_SIZE / 2) {
            val magSq = fftReal[i] * fftReal[i] + fftImag[i] * fftImag[i]
            totalEnergy += magSq * perBinGain[i]
        }
        return (totalEnergy / (FFT_SIZE / 2)) * hannPowerCorrection
    }

    /**
     * 0을 가로지르는 간격으로 주파수를 추정해 분당 횟수로 돌려준다(FFT 없이 가볍게) —
     * `UltrasonicBreathSensor`(디버그 프로토타입)의 같은 이름 함수와 동일한 방식이다.
     * 유효 교차가 2개 미만이면(너무 조용하거나 창이 덜 찼으면) null을 돌려준다.
     */
    private fun estimateBreathBpmByZeroCrossing(
        window: DoubleArray, filledCount: Int, effectiveSampleRateHz: Double
    ): Float? {
        if (filledCount < 2) return null
        var prev = window[0]
        var count = 0
        var firstIdx = -1
        var lastIdx = -1
        for (i in 1 until filledCount) {
            val cur = window[i]
            if (prev < 0.0 && cur >= 0.0) {
                if (firstIdx < 0) firstIdx = i
                lastIdx = i
                count++
            }
            prev = cur
        }
        if (count < 2 || lastIdx <= firstIdx) return null
        val seconds = (lastIdx - firstIdx).toDouble() / effectiveSampleRateHz
        val cycles = (count - 1).toDouble()
        return ((cycles / seconds) * 60.0).toFloat()
    }

    /** 각 FFT 주파수 빈에 대해 A-weighting과 기기별 마이크 보정을 합친 선형 게인 테이블을 만든다. */
    private fun buildPerBinGain(sampleRate: Int): DoubleArray {
        val binFreqStep = sampleRate.toDouble() / FFT_SIZE
        return DoubleArray(FFT_SIZE) { i ->
            val freq = i * binFreqStep
            val aWeight = aWeightingDb(freq)
            val correction = interpolateDeviceCorrection(freq)
            10.0.pow((aWeight + correction) / 10.0)
        }
    }

    /** 표준 A-weighting 보정 공식(IEC 61672)으로 주어진 주파수의 가중치를 dB로 계산한다. */
    private fun aWeightingDb(freq: Double): Double {
        val fSq = freq * freq
        val rA = (F4_SQ * fSq * fSq) /
                ((fSq + F1_SQ) * sqrt((fSq + F2_SQ) * (fSq + F3_SQ)) * (fSq + F4_SQ))
        return 20.0 * log10(rA) + 2.0
    }

    /** 제자리(in-place) radix-2 고속 푸리에 변환. 비트 반전으로 재배열한 뒤 버터플라이 연산을 반복한다. */
    private fun fftInPlace(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 0 until n) {
            if (i < j) {
                val tempRe = re[i]; re[i] = re[j]; re[j] = tempRe
                val tempIm = im[i]; im[i] = im[j]; im[j] = tempIm
            }
            var m = n shr 1
            while (m in 1..j) { j -= m; m = m shr 1 }
            j += m
        }
        var len = 2
        while (len <= n) {
            val ang = 2.0 * PI / len
            val wlenRe = cos(ang)
            val wlenIm = -sin(ang)
            for (i in 0 until n step len) {
                var wRe = 1.0
                var wIm = 0.0
                for (k in 0 until len / 2) {
                    val uRe = re[i + k]
                    val uIm = im[i + k]
                    val vRe = re[i + k + len / 2] * wRe - im[i + k + len / 2] * wIm
                    val vIm = re[i + k + len / 2] * wRe + im[i + k + len / 2] * wIm
                    re[i + k] = uRe + vRe
                    im[i + k] = uIm + vIm
                    re[i + k + len / 2] = uRe - vRe
                    im[i + k + len / 2] = uIm - vIm
                    val nextWRe = wRe * wlenRe - wIm * wlenIm
                    wIm = wRe * wlenIm + wIm * wlenRe
                    wRe = nextWRe
                }
            }
            len = len shl 1
        }
    }

    /** 보정 테이블에 없는 주파수는 가장 가까운 두 기준점 사이를 선형보간해 보정값을 구한다. */
    private fun interpolateDeviceCorrection(freq: Double): Double {
        val correctionDb = DEVICE_MODEL_FREQ_CORRECTION_DB[Build.MODEL] ?: GENERIC_MIC_FREQ_CORRECTION_DB
        val keys = correctionDb.keys.sorted()
        if (freq <= keys.first()) return correctionDb[keys.first()]!!
        if (freq >= keys.last()) return correctionDb[keys.last()]!!
        for (i in 0 until keys.size - 1) {
            val f1 = keys[i]
            val f2 = keys[i+1]
            if (freq in f1.toDouble()..f2.toDouble()) {
                val v1 = correctionDb[f1]!!
                val v2 = correctionDb[f2]!!
                return v1 + (v2 - v1) * (freq - f1) / (f2 - f1)
            }
        }
        return 0.0
    }

    /** 마이크(RECORD_AUDIO) 권한이 부여되어 있는지 확인한다. */
    private fun hasRecordAudioPermission(): Boolean = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED

}
