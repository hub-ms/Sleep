package com.soundsleeper.app.platform

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.util.Log
import androidx.annotation.RequiresPermission
import androidx.core.content.ContextCompat
import com.soundsleeper.app.util.UltrasonicDemodulator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/**
 * 초음파(연속파) 도플러 기반 비접촉 호흡 감지 — **실현 가능성 프로토타입**(실험용).
 *
 * `ml/script/ultrasonic_breath_sensing.py`를 노트북에서 돌려봤을 때 Windows 공유 모드
 * 오디오 엔진이 "가만히 있는 순음"을 노이즈로 오인해 지워버리는 문제가 있었다(처프는
 * 멀쩡히 들어옴). 안드로이드는 [AudioRecord]에 [MediaRecorder.AudioSource.UNPROCESSED]를
 * 요청하면 바로 그런 처리(AEC/노이즈 억제)를 기기 차원에서 끌 수 있어 사정이 다를 수
 * 있다 — 그래서 실제 검증은 노트북이 아니라 **폰에서** 해야 한다.
 *
 * 아직 메인 수면측정 파이프라인([AndroidTrackingManager])에는 연결돼 있지 않다.
 * 수동으로 [start]/[stop]을 호출해 기기에서 켜보고 [latestCarrierAmplitude]/
 * [latestBreathRateBpm]를 로그로 관찰하는 **디버그 전용 도구**다. 검증되면
 * [com.soundsleeper.app.util.SleepFeatureBuilder] 쪽 입력으로 정식 연결한다.
 *
 * 사용 예(디버그 빌드에서 아무 Activity/Service의 생명주기 함수에 임시로):
 * ```kotlin
 * val sensor = UltrasonicBreathSensor(context)
 * sensor.start(lifecycleScope)
 * // ... 몇 초 뒤 로그캣에서 "UltrasonicBreathSensor" 태그로 캐리어 진폭/호흡수 확인
 * // sensor.stop()
 * ```
 */
class UltrasonicBreathSensor(
    private val context: Context,
    /** 캐리어 주파수(Hz). 기기마다 스피커/마이크 반응이 다르므로 디버깅 중엔 바꿔가며 테스트한다. */
    private val carrierHz: Double = CARRIER_HZ,
    /**
     * 녹음 소스. 기본은 UNPROCESSED→MIC 자동 폴백이지만, UNPROCESSED가 `STATE_INITIALIZED`를
     * 돌려줘도 **내부적으로는 AGC가 여전히 걸려 있는 기기**가 있다(안드로이드 문서도 이
     * 소스를 "모든 기기에서 보장되지는 않는다"고 명시한다). 그런 의심이 들면
     * `MediaRecorder.AudioSource.VOICE_RECOGNITION`(더 널리 제대로 구현된 저처리 소스)을
     * 직접 넘겨 비교해 본다.
     */
    private val preferredAudioSource: Int? = null,
) {

    companion object {
        private const val TAG = "UltrasonicBreathSensor"
        const val SAMPLE_RATE_HZ = 48000
        const val CARRIER_HZ = 18000.0
        private const val REPORT_INTERVAL_SAMPLES = SAMPLE_RATE_HZ * 1 // 1초마다 진단 로그(창이 짧아져 더 자주 봐도 됨)
        // 💡 20초 → 10초로 단축(실측 교차검증 요청). 10초 창이면 정상 호흡(12~24회/분,
        // 주기 2.5~5초)은 2~4주기가 들어가 제로크로싱 추정에 충분하다. 너무 느린 호흡
        // (6회/분 미만, 주기 10초 이상)은 이 창 하나로는 주기를 다 못 담아 추정이
        // 불안정할 수 있지만, 수면 중 정상 범위에서는 문제가 없다. 창을 줄인 대가로
        // 반응은 빨라지지만 추정값 자체의 분산(잡음 민감도)은 커진다 — 트레이드오프다.
        private const val BREATH_WINDOW_SAMPLES = SAMPLE_RATE_HZ * 10
    }

    private val _latestCarrierAmplitude = MutableStateFlow(0.0)
    val latestCarrierAmplitude: StateFlow<Double> = _latestCarrierAmplitude.asStateFlow()

    private val _latestBreathRateBpm = MutableStateFlow(0.0)
    val latestBreathRateBpm: StateFlow<Double> = _latestBreathRateBpm.asStateFlow()

    private var job: Job? = null
    private var audioTrack: AudioTrack? = null

    /** 재생+녹음을 시작한다. RECORD_AUDIO 권한이 없으면 아무 일도 하지 않는다. */
    @SuppressLint("MissingPermission")
    fun start(scope: CoroutineScope) {
        if (job?.isActive == true) {
            Log.d(TAG, "이미 실행 중 — 중복 시작 무시")
            return
        }
        if (!hasRecordAudioPermission()) {
            Log.e(TAG, "RECORD_AUDIO 권한 없음 — 시작할 수 없습니다")
            return
        }

        Log.d(TAG, "시작: 캐리어 ${carrierHz}Hz")
        startPlayback(scope)

        val demod = UltrasonicDemodulator(SAMPLE_RATE_HZ, carrierHz)
        val breathWindow = DoubleArray(BREATH_WINDOW_SAMPLES)
        var breathWindowIdx = 0
        var breathWindowFilled = false

        job = scope.launch(Dispatchers.IO) {
            val bufferSize = maxOf(
                AudioRecord.getMinBufferSize(
                    SAMPLE_RATE_HZ, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
                ),
                4096
            )
            val recorder = createAudioRecord(bufferSize)
            val hop = ShortArray(1024)
            var sinceReport = 0

            try {
                recorder.startRecording()
                while (isActive) {
                    val read = try {
                        recorder.read(hop, 0, hop.size)
                    } catch (e: Exception) {
                        Log.e(TAG, "녹음 중 오류로 중단", e)
                        break
                    }
                    if (read <= 0) continue

                    for (i in 0 until read) {
                        val x = hop[i] / 32768.0
                        val breath = demod.processSample(x)

                        breathWindow[breathWindowIdx] = breath
                        breathWindowIdx++
                        if (breathWindowIdx >= breathWindow.size) {
                            breathWindowIdx = 0
                            breathWindowFilled = true
                        }

                        sinceReport++
                        if (sinceReport >= REPORT_INTERVAL_SAMPLES) {
                            sinceReport = 0
                            _latestCarrierAmplitude.value = demod.lastCarrierAmplitude
                            if (breathWindowFilled) {
                                // 🐛 원형 버퍼를 꽉 채운 뒤에는 배열 순서(0..끝)가 더 이상 시간
                                // 순서가 아니다 — 쓰기 포인터(breathWindowIdx) 위치에서 과거/
                                // 최신 데이터가 맞붙어 가짜 불연속이 생긴다. 분석 전에 시간
                                // 순서로 풀어 준다(오래된 것부터: idx..끝, 0..idx-1).
                                val chronological = DoubleArray(breathWindow.size)
                                val tailLen = breathWindow.size - breathWindowIdx
                                breathWindow.copyInto(chronological, 0, breathWindowIdx, breathWindow.size)
                                breathWindow.copyInto(chronological, tailLen, 0, breathWindowIdx)
                                val bpm = estimateBpmByZeroCrossing(chronological, SAMPLE_RATE_HZ)
                                _latestBreathRateBpm.value = bpm
                                Log.d(
                                    TAG,
                                    "캐리어 진폭=${demod.lastCarrierAmplitude} 추정 호흡수=${bpm}회/분"
                                )
                            } else {
                                Log.d(TAG, "캐리어 진폭=${demod.lastCarrierAmplitude} (호흡 추정 창 채우는 중)")
                            }
                        }
                    }
                }
            } finally {
                recorder.stop()
                recorder.release()
            }
        }
    }

    /** 재생+녹음을 멈추고 자원을 해제한다. */
    fun stop() {
        job?.cancel()
        job = null
        playbackJob?.cancel()
        playbackJob = null
        audioTrack?.let {
            it.stop()
            it.release()
        }
        audioTrack = null
        _latestCarrierAmplitude.value = 0.0
        _latestBreathRateBpm.value = 0.0
    }

    private var playbackJob: Job? = null

    /**
     * 캐리어 순음을 MODE_STREAM으로 **위상을 끊지 않고** 계속 생성해 재생한다.
     *
     * 🐛 예전엔 MODE_STATIC + setLoopPoints로 한 버�터를 반복 재생했는데, 버퍼 길이를
     * `(sampleRate/carrierHz).toInt()`로 반올림 없이 **잘라서** 정했다. 48000Hz 는
     * 15000Hz(3.2)·18000Hz(2.67) 의 정수 배가 아니라서 버퍼가 캐리어의 정수 배 주기로
     * 안 맞고, 루프가 돌 때마다(12.5ms마다, 80Hz) 위상이 튀는 클릭이 생겼다 — 이게
     * 넓은 대역 잡음을 주기적으로 뿌려 캐리어 진폭 측정이 2초마다 10~20배씩 들쭉날쭉한
     * 원인으로 보인다. 스트리밍 생성은 전체 신호에 걸쳐 연속된 위상 하나를 그대로
     * 이어가므로 이 문제 자체가 없다 — 버퍼 경계를 신경 쓸 필요가 없다.
     */
    private fun startPlayback(scope: CoroutineScope) {
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(SAMPLE_RATE_HZ)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(
                AudioTrack.getMinBufferSize(
                    SAMPLE_RATE_HZ, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(4096)
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        // 🐛 블루투스 이어폰이 연결돼 있으면 USAGE_MEDIA 트랙이 기본적으로 블루투스로
        // 나간다. 이 기법은 "폰 스피커가 낸 소리가 몸에 반사돼 폰 마이크로 돌아오는"
        // 것을 전제하므로, 소리가 이어폰에서 나가면 폰 마이크와는 음향적으로 거의
        // 무관해진다(실측: 이어폰 연결 상태에서 캐리어 진폭 1e-5~1e-4). 블루투스 연결
        // 여부와 무관하게 **항상 내장 스피커로 강제**한다 — 이게 안 되면 사용자가
        // 이어폰을 끼고 자는 흔한 경우에 이 기능 자체가 조용히 무의미해진다.
        findBuiltinDevice(AudioManager.GET_DEVICES_OUTPUTS, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
            ?.let { track.preferredDevice = it }
            ?: Log.w(TAG, "내장 스피커를 찾지 못함 — 현재 오디오 라우팅(이어폰 등)을 그대로 씁니다")

        track.play()
        audioTrack = track

        playbackJob = scope.launch(Dispatchers.IO) {
            val chunkSamples = 4096
            val chunk = ShortArray(chunkSamples)
            var n = 0L
            while (isActive) {
                for (i in 0 until chunkSamples) {
                    chunk[i] = (0.9 * Short.MAX_VALUE * sin(2.0 * PI * carrierHz * n / SAMPLE_RATE_HZ))
                        .toInt().toShort()
                    n++
                }
                track.write(chunk, 0, chunkSamples)
            }
        }
    }

    /** 내장 스피커/마이크를 [AudioManager.getDevices]에서 직접 찾는다(블루투스 등 외장 장치 배제용). */
    private fun findBuiltinDevice(flag: Int, type: Int): AudioDeviceInfo? {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return null
        return audioManager.getDevices(flag).firstOrNull { it.type == type }
    }

    @SuppressLint("MissingPermission")
    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    private fun createAudioRecord(bufferSize: Int): AudioRecord {
        if (preferredAudioSource != null) {
            val forced = AudioRecord(
                preferredAudioSource, SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufferSize
            )
            if (forced.state == AudioRecord.STATE_INITIALIZED) {
                Log.d(TAG, "지정된 AudioSource($preferredAudioSource) 사용")
                return applyBuiltinMic(forced)
            }
            forced.release()
            Log.w(TAG, "지정된 AudioSource($preferredAudioSource) 초기화 실패 — 기본 폴백 체인으로 진행")
        }
        // SensorBridge와 같은 전략: UNPROCESSED(AEC/노이즈 억제 없는 원시 신호)를 먼저
        // 시도한다 — 노트북 테스트에서 겪은 "순음이 지워지는" 문제를 기기가 지원하는
        // 한 구조적으로 피한다. 지원 안 하는 기기는 MIC로 폴백한다.
        val unprocessed = AudioRecord(
            MediaRecorder.AudioSource.UNPROCESSED,
            SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize
        )
        val record = if (unprocessed.state == AudioRecord.STATE_INITIALIZED) {
            Log.d(TAG, "AudioSource.UNPROCESSED 사용")
            unprocessed
        } else {
            unprocessed.release()
            Log.w(TAG, "UNPROCESSED 미지원 — MIC로 폴백(AEC/노이즈 억제가 섞일 수 있음)")
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )
        }
        return applyBuiltinMic(record)
    }

    private fun applyBuiltinMic(record: AudioRecord): AudioRecord {
        // 재생 쪽과 같은 이유로 녹음도 내장 마이크로 강제한다 — 블루투스 헤드셋이
        // 마이크 입력까지 가로채는 경우(HFP)도 있어 스피커만 고쳐서는 부족하다.
        findBuiltinDevice(AudioManager.GET_DEVICES_INPUTS, AudioDeviceInfo.TYPE_BUILTIN_MIC)
            ?.let { record.preferredDevice = it }
            ?: Log.w(TAG, "내장 마이크를 찾지 못함 — 현재 오디오 라우팅을 그대로 씁니다")
        return record
    }

    /** 0을 가로지르는 간격으로 주파수를 추정해 분당 횟수로 돌려준다(FFT 없이 가볍게). */
    private fun estimateBpmByZeroCrossing(window: DoubleArray, sampleRateHz: Int): Double {
        var prev = window[0]
        var count = 0
        var firstIdx = -1
        var lastIdx = -1
        for (i in 1 until window.size) {
            val cur = window[i]
            if (prev < 0.0 && cur >= 0.0) {
                if (firstIdx < 0) firstIdx = i
                lastIdx = i
                count++
            }
            prev = cur
        }
        if (count < 2 || lastIdx <= firstIdx) return 0.0
        val seconds = (lastIdx - firstIdx).toDouble() / sampleRateHz
        val cycles = (count - 1).toDouble()
        return (cycles / seconds) * 60.0
    }

    private fun hasRecordAudioPermission(): Boolean = ContextCompat.checkSelfPermission(
        context, Manifest.permission.RECORD_AUDIO
    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
}
