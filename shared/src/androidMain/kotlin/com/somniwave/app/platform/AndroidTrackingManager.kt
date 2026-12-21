@file:OptIn(InternalVoyagerApi::class)

package com.somniwave.app.platform

import com.somniwave.app.util.NoiseLevel
import com.somniwave.app.util.LiveStageStabilizer
import com.somniwave.app.util.BreathFeatureExtractor
import com.somniwave.app.util.SleepAnalyzer
import android.Manifest
import android.content.Context
import android.media.AudioAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.util.Log
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import cafe.adriel.voyager.core.annotation.InternalVoyagerApi
import com.russhwolf.settings.ExperimentalSettingsApi
import com.somniwave.app.domain.model.EnvironmentFeature
import com.somniwave.app.domain.model.BrainwaveToneProfile
import com.somniwave.app.domain.premium.PremiumGate
import com.somniwave.app.enum_.PredictionStageType
import com.somniwave.app.domain.alarm.EpochVitals
import com.somniwave.app.domain.alarm.SmartWakeSignalTracker
import com.somniwave.app.domain.alarm.WakeEvidence
import com.somniwave.app.domain.alarm.decideCompositeSmartWake
import com.somniwave.app.domain.model.NightSignalRecorder
import com.somniwave.app.domain.model.SleepMinuteAggregate
import com.somniwave.app.domain.model.SmartWakeResult
import com.somniwave.app.domain.model.Stats
import com.somniwave.app.domain.repository.SleepSessionRepository
import com.somniwave.app.domain.repository.SleepSettingRepository
import com.somniwave.app.ui.tracking.TrackingContract
import com.somniwave.app.util.StatsUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import java.util.concurrent.ConcurrentLinkedDeque
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.ExperimentalTime
import com.somniwave.app.util.qa.QaEvent
import com.somniwave.app.util.qa.QaLog


/** 가속도 표본 하나(x, y, z m/s²와 수신 시각). */
data class RawAccel(val values: FloatArray, val timestamp: Long) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as RawAccel

        if (timestamp != other.timestamp) return false
        if (!values.contentEquals(other.values)) return false

        return true
    }

    override fun hashCode(): Int {
        var result = timestamp.hashCode()
        result = 31 * result + values.contentHashCode()
        return result
    }
}

/** 소음 표본 하나(dB와 수신 시각). */
data class RawNoise(val db: Float, val timestamp: Long)
/** 자이로 표본 하나(x, y, z rad/s와 수신 시각). */
data class RawGyro(val values: FloatArray, val timestamp: Long) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as RawGyro

        if (timestamp != other.timestamp) return false
        if (!values.contentEquals(other.values)) return false

        return true
    }

    override fun hashCode(): Int {
        var result = timestamp.hashCode()
        result = 31 * result + values.contentHashCode()
        return result
    }
}

/**
 * 수면 측정의 모든 것 — 포그라운드 서비스 제어, 센서 수집·버킷 집계, 분석 저장, 기상 알람.
 *
 * 예전에는 센서 수집·집계 부분만 SleepMeasureManager 로 떼어 두고 이 클래스가 생성자로 주입받아
 * `onWindowReady` / `onEnvironmentReady` / `onMinuteAggregateReady` 세 개의 var 콜백으로 결과를
 * 돌려받았다. 그런데 그 인터페이스의 사용처가 처음부터 이 클래스 하나뿐이었고, 콜백을 해제하는
 * 코드가 없어서 측정을 멈춘 뒤에도 취소된 scope 를 붙든 람다가 남아 있었다. 한 클래스로 합쳐
 * 콜백 대신 직접 호출로 바꿨다.
 */
@UnstableApi
@ExperimentalMaterial3Api
@ExperimentalTime
@ExperimentalSettingsApi
@ExperimentalCoroutinesApi
class AndroidTrackingManager(
    private val context: Context,
    private val classifier: SleepStageClassifier,
    private val sleepSessionRepository: SleepSessionRepository,
    private val sleepSettingRepository: SleepSettingRepository,
    private val sensorBridge: SensorBridge,
    private val musicPlayer: MusicPlayer,
    private val premiumGate: PremiumGate,
    private val audioSystem: AudioSystem,
    private val activeSessionStore: ActiveSessionStore,
    private val wakeAlarmScheduler: WakeAlarmScheduler,
    /** 이번 에포크의 초음파 호흡 피처를 주입할 분석기(싱글톤). [SleepAnalyzer.pendingEpochBreath] 참고. */
    private val sleepAnalyzer: SleepAnalyzer,
    /**
     * 모델 파일이 없을 때 [SleepStageClassifier]의 mock 수면단계로 넘어가도 되는지.
     * AndroidModule이 `isDebug || allowMockModelInRelease`를 넘긴다 — 디버그 빌드와 내부 테스트용 release
     * 빌드(local.properties `allow.mock.model.release=true`)에서만 true다. false면 모델이 없을 때
     * 측정을 거부한다(프로덕션에서 가짜 리포트가 사용자에게 나가지 않도록).
     */
    private val allowMockModel: Boolean,
    /** [com.somniwave.app.LaunchFeatures.smartAlarm]. false면 저장된 설정과 무관하게 정시 알람만 울린다. */
    private val smartAlarmAvailable: Boolean = true,
) : TrackingManager, SensorEventListener {
    private var scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var premiumBrainwaveJob: Job? = null

    // ── 센서 수집 상태 (구 SleepMeasureManager) ────────────────────────────
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val gyroscope = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    /** 주변 밝기(스마트 알람 근거). 권한이 필요 없고, 값이 바뀔 때만 이벤트가 와서 전력이 거의 들지 않는다. */
    private val lightSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)
    @Volatile private var latestLux: Float? = null

    /** 스마트 알람 근거(심박·호흡·움직임·밝기)의 그 밤 기준선. */
    private val smartWakeSignals = SmartWakeSignalTracker()

    /** 1분 단위 움직임·밝기. 종료 시 세션에 저장해 깬 원인(뒤척임·빛) 분석에 쓴다. */
    private val nightSignals = NightSignalRecorder()

    /** 이번 밤 스마트 알람이 실제로 어떻게 울렸는지. 리포트 "몇 분 일찍 깨웠어요" 카드용. */
    @Volatile private var smartWakeResult: SmartWakeResult? = null

    /** 측정 중 화면 표시 단계(1분 유지 + 입면 직후 REM 억제). 표시 전용. */
    private val liveStageStabilizer = LiveStageStabilizer()

    private val accelQueue = ConcurrentLinkedDeque<RawAccel>()
    private val gyroQueue = ConcurrentLinkedDeque<RawGyro>()
    private val noiseQueue = ConcurrentLinkedDeque<RawNoise>()

    private val minuteAccel = mutableListOf<RawAccel>()
    private val minuteGyro = mutableListOf<RawGyro>()
    private val minuteNoise = mutableListOf<RawNoise>()
    // 모델 입력은 30초 버킷을 유지하되, 리포트 소음 통계는 두 버킷을 모아 1분 단위로 계산한다.
    private val pendingNoiseMinuteSamples = mutableListOf<Float>()
    private var pendingNoiseMinuteMovementCount = 0
    private var pendingNoiseMinuteStart: Long? = null
    private var pendingNoiseMinuteIndex: Long? = null
    private var lastBucketTimestamp: Long = 0

    private val capturedSensorWindows = CopyOnWriteArrayList<List<FloatArray>>()
    private val capturedAggregates = CopyOnWriteArrayList<SleepMinuteAggregate>()
    private val capturedEnvironmentFeatures = CopyOnWriteArrayList<EnvironmentFeature>()

    private val bufferMutex = Mutex()
    /** 정시 폴링과 OS 백업 알람이 동시에 도착해도 기상 처리는 한 번만 수행한다. */
    private val wakeAlarmMutex = Mutex()
    @Volatile private var isMeasuring = false

    // 💡 소음측정 정확도 개선: 세션마다 침실의 배경소음 수준이 다르므로, 고정 임계값 하나로
    // 모든 사용자를 판단하지 않고 세션 초반 몇 분을 "이 밤의 개인 배경소음 기준선"으로 삼아
    // 위험 판정 임계값을 개인화합니다. 기준선이 원래 임계값보다 낮을 때는 절대 임계값보다
    // 민감해지지 않도록 max()로 하한을 둡니다(회귀 방지).
    private var sessionAmbientBaselineDb: Float? = null
    private val calibrationBucketNoiseAvgs = mutableListOf<Float>()

    // 💡 소음측정 정확도 개선: 단발성 스파이크(알림음, 한 번의 기침 등)에 과민 반응하지 않도록
    // 연속된 버킷에서 임계값을 넘을 때만 "소음 위험"으로 판정합니다.
    private var consecutiveDangerBuckets = 0

    private val _trackingState = MutableStateFlow(TrackingContract.State())
    override val trackingState: StateFlow<TrackingContract.State> = _trackingState.asStateFlow()

    private val _wakeAlarmEvent = MutableSharedFlow<String>(
        replay = 0,
        extraBufferCapacity = 1
    )
    override val wakeAlarmEvent: SharedFlow<String> = _wakeAlarmEvent.asSharedFlow()

    // replay=1: 이 매니저가 생성되는 시점(앱/프로세스 시작 직후)과 TrackingViewModel이 구독을
    // 시작하는 시점 사이에 순서가 보장되지 않는다. 늦게 구독해도 마지막 값을 받도록 둔다.
    private val _interruptedSessionEvent = MutableSharedFlow<String>(
        replay = 1,
        extraBufferCapacity = 1
    )
    override val interruptedSessionEvent: SharedFlow<String> = _interruptedSessionEvent.asSharedFlow()


    private var onNotificationUpdate: ((String) -> Unit)? = null
    private var onRequestStopForeground: (() -> Unit)? = null
    /** 저배터리 모드에서 서비스의 WakeLock 을 놓게 한다([attachPowerCallbacks]). */
    private var onReleaseWakeLock: (() -> Unit)? = null

    /** 알람 대기 모드의 기상 시각(epoch ms). 대기 중이 아니면 null. */
    @Volatile private var standbyWakeAtMillis: Long? = null
    /** 이번 밤 저배터리 모드로 들어갔는지(한 번 들어가면 그 밤에는 되돌리지 않는다). */
    @Volatile private var lowBatteryMode = false
   @Volatile private var isCleanedUp = false
   @Volatile private var isFinishing = false

    /** 설정 화면과 측정 서비스가 공유하는 스마트 알람 상태. 측정 중 변경도 즉시 반영한다. */
    @Volatile private var smartAlarmEnabled = false
    @Volatile private var smartAlarmRangeMinutes = 0

    companion object {
        private const val MIN_TRACKING_MINUTES = 30
        private const val WINDOW_DURATION_SECONDS = 30

        private const val MIN_WINDOWS = (MIN_TRACKING_MINUTES * 60) / WINDOW_DURATION_SECONDS

        private const val ENV_SAMPLE_INTERVAL_SECONDS = 60

        private const val MOVEMENT_THRESHOLD_MS2 = 12.0f
        private const val DEFAULT_NOISE_DB = 30f
        private const val NOISE_DANGER_THRESHOLD = 60f
        private const val WINDOW_BUCKET_MS = 30_000L
        private const val CALIBRATION_BUCKET_COUNT = com.somniwave.app.util.NoiseBaseline.CALIBRATION_BUCKETS // 첫 10분(20×30초)의 하위 20% 분위수를 기준선으로 사용
        private const val DANGER_BASELINE_DELTA_DB = 30f // 개인 기준선 대비 이만큼 이상 올라야 위험으로 판단
        private const val MIN_CONSECUTIVE_DANGER_BUCKETS = 2 // 연속 2버킷(60초) 이상 지속되어야 위험으로 판단
        private const val MIN_ENV_WINDOWS = (MIN_TRACKING_MINUTES * 60) / ENV_SAMPLE_INTERVAL_SECONDS

        /** 측정 종료 시 버퍼에서 꺼낸 분석 입력(30초 창들, 환경 표본, 창 시각). */
        private data class CaptureResult(
            val sensorData: List<List<FloatArray>>,
            val environmentFeatures: List<EnvironmentFeature>,
            val timestamps: List<Long>
        ) {
            /**
             * 임계값을 상수에서 직접 읽지 않고 인자로 받는다 — mock 수면단계로 돌릴 때는
             * 테스트마다 5분을 기다리지 않도록 호출부가 낮춘 값을 넘긴다([performFinish] 참고).
             */
            fun isSufficient(minWindows: Int, minEnvWindows: Int) =
                sensorData.size >= minWindows && environmentFeatures.size >= minEnvWindows
        }

        // mock 수면단계로 돌릴 때의 완화된 임계값 — 1분(센서 2윈도우 + 환경 1윈도우)이면
        // "측정 종료 → 리포트 화면 이동"이 되는지 빠르게 확인할 수 있다. 단, 네 수면단계가
        // 모두 나오는 건 실제 5분 이상일 때다(SleepStageClassifier.MOCK_TIME_SCALE 참고).
        private const val MOCK_MIN_WINDOWS = 2
        /** QA 하트비트(TRACK_HEARTBEAT) 간격(분). */
        private const val QA_HEARTBEAT_MINUTES = 10L
        private const val MOCK_MIN_ENV_WINDOWS = 1

        // 수면음악 기본 볼륨(기존 playMusic/알람 하드코딩과 동일한 값).
        private const val SLEEP_MUSIC_BASE_VOLUME = 0.4f

        /**
         * 단계별 볼륨 배율 — 실시간으로 디코딩되는 [PredictionStageType]에 맞춰 재생 중인
         * 수면음악 볼륨을 조절한다(경쟁 앱들이 끝까지 같은 볼륨으로 틀어두는 것과의 차별점).
         * 얕은 잠/REM은 기존 볼륨을 유지해 외부 소음을 계속 덮어 주고, 깊은 잠에서는 더
         * 조용히 해 뇌를 불필요하게 자극하지 않으며, 깬 상태로 돌아오면 다시 살짝 낮춰
         * 과한 자극 없이 부드럽게 이어지는 사운드 환경을 제공한다.
         */
        private val STAGE_VOLUME_MULTIPLIER = mapOf(
            PredictionStageType.AWAKE to 0.7f,
            PredictionStageType.N1 to 1.0f,
            PredictionStageType.N2 to 1.0f,
            PredictionStageType.N3 to 0.6f,
            PredictionStageType.REM to 1.0f,
        )
        // 30초 윈도우마다 갱신되는 단계값이 갑자기 튀면 알아채기 쉽다 — 짧게 여러 단계로
        // 나눠 자연스럽게 흘러가도록 한다(총 약 1.8초).
        private const val STAGE_VOLUME_RAMP_STEPS = 12
        private const val STAGE_VOLUME_RAMP_STEP_MS = 150L
    }
    init {
        Log.d("AndroidTrackingManager", "인스턴스 생성됨, pid=${android.os.Process.myPid()}, hashCode=${this.hashCode()}")
        checkForInterruptedSession()
    }

    /**
     * OOM 등으로 프로세스가 강제 종료된 뒤 다시 켜진 경우를 감지한다.
     *
     * 🐛 버그 수정 (실기기 kill -9 테스트로 발견): `foregroundServiceType`이 설정된 서비스가
     * 죽으면 Android가 WakeAlarmFallbackReceiver보다 먼저, 자기 자신의 크래시 복구 로직으로
     * SleepTrackingService를 즉시 재시작한다(수 초 안에, 기상 시각과 무관하게). 이 함수가
     * "중단됐으니 안내하고 정리"만 하던 기존 로직대로 활성 세션을 지우고 백업 알람까지
     * cancel()해버리면, 정작 기상 시각이 되어 실제로 울려야 할 때 복구할 세션 데이터가
     * 이미 사라진 뒤라 WakeAlarmFallbackReceiver가 "묵은 알람"으로 보고 조용히 무시한다 —
     * 즉 알람이 영원히 안 울리는, 이번에 막으려던 바로 그 상황이 재발한다.
     *
     * 그래서 여기서는 시각을 기준으로 나눈다: 아직 기상 시각 전이면 — 센서/예측 히스토리는
     * 이미 사라져 측정을 이어서 재개할 수는 없지만 — 세션과 백업 알람(OS AlarmManager, 프로세스
     * 생사와 무관하게 유지됨)을 그대로 둔다. 기상 시각이 이미 지났다면 [performFallbackWake]로
     * 바로 들어가 콜드스타트 기상 복구와 동일하게 처리한다.
     */
    private fun checkForInterruptedSession() {
        if (restoreStandbyAfterProcessDeath()) return
        val interrupted = activeSessionStore.getActiveSession() ?: return
        if (FallbackGuard.isFallbackHandling(context, interrupted.sessionId)) {
            // WakeAlarmFallbackReceiver/SleepTrackingService가 지금 이 세션을 백업
            // 경로로 복구하는 중이다 — "유실된 세션" 안내도, activeSessionStore.clear()도
            // 하면 안 된다(복구가 쓰려는 데이터를 먼저 지워버리게 된다).
            Log.d(
                "AndroidTrackingManager",
                "백업 알람 복구 중인 세션 — 유실 안내 건너뜀: sessionId=${interrupted.sessionId}"
            )
            QaLog.log(QaEvent.RECOVER, "sessionId" to interrupted.sessionId, "result" to "skip_fallback_handling")
            return
        }

        val startInstant = Instant.fromEpochMilliseconds(interrupted.startTimeMillis)
        val endInstant = startInstant + (interrupted.duration * 60_000L).milliseconds
        if (Clock.System.now() < endInstant) {
            Log.w(
                "AndroidTrackingManager",
                "측정 중 프로세스 재시작 감지(아직 기상 전) — 세션/백업 알람 보존: sessionId=${interrupted.sessionId}"
            )
            QaLog.log(
                QaEvent.RECOVER, "sessionId" to interrupted.sessionId, "result" to "kept_before_wake",
                "startAt" to interrupted.startTimeMillis, "wakeAt" to endInstant.toEpochMilliseconds(),
                "measuringResumed" to false,
            )
            return
        }
        QaLog.log(
            QaEvent.RECOVER, "sessionId" to interrupted.sessionId, "result" to "fallback_wake_after_due",
            "startAt" to interrupted.startTimeMillis, "wakeAt" to endInstant.toEpochMilliseconds(),
        )

        Log.w(
            "AndroidTrackingManager",
            "기상 시각 경과 후 재시작 감지 — 백업 경로로 기상 처리: sessionId=${interrupted.sessionId}"
        )
        performFallbackWake(
            sessionId = interrupted.sessionId,
            musicName = interrupted.musicName,
            startTimeMillis = interrupted.startTimeMillis,
            durationMinutes = interrupted.duration
        )
    }

    /**
     * 알람 대기 중에 프로세스가 죽었다가(백업 알림이 울려 사용자가 앱을 연 경우 등) 다시 뜬 경우.
     * 측정 세션은 이미 저장돼 없고 대기 기록만 남아 있다. 기상 시각이 지났으면 기상 화면 상태를 세워
     * 알람을 끌 수 있게 하고, 아직이면 백업 알람(체크포인트)에 맡긴다. 처리했으면 true.
     */
    private fun restoreStandbyAfterProcessDeath(): Boolean {
        val wakeAt = FallbackGuard.standbyWakeAt(context) ?: return false
        if (activeSessionStore.getActiveSession() != null) return false
        val ringing = FallbackGuard.isFallbackRinging(context)
        val due = System.currentTimeMillis() >= wakeAt
        QaLog.log(QaEvent.RECOVER, "result" to "standby_restore", "wakeAt" to wakeAt, "due" to due, "ringing" to ringing)
        if (!due && !ringing) return true
        standbyWakeAtMillis = wakeAt
        _trackingState.update { it.copy(isAlarmStandby = true, isAlarmTriggered = true) }
        if (!ringing) {
            // 기상 시각은 지났는데 백업 체크포인트가 아직 안 깨어났다 — 지금 알림으로 울린다.
            FallbackGuard.markFallbackRinging(context)
            WakeAlarmNotifications.postBackupRing(context)
        }
        return true
    }

    /** 서비스(SleepTrackingService.onCreate)가 알림 갱신/포그라운드 종료 요청 콜백을 등록한다. */
    override fun attachCallbacks(
        onNotificationUpdate: (String) -> Unit,
        onRequestStopForeground: () -> Unit
    ) {
        this.onNotificationUpdate = onNotificationUpdate
        this.onRequestStopForeground = onRequestStopForeground
    }

    /** 서비스가 WakeLock 해제 콜백을 등록한다(Android 전용이라 공통 인터페이스에 두지 않는다). */
    fun attachPowerCallbacks(onReleaseWakeLock: () -> Unit) {
        this.onReleaseWakeLock = onReleaseWakeLock
    }

    /**
     * 측정 시작 진입점(TrackingViewModel이 호출). 실제 센서/분석은 여기서 하지 않고,
     * 마이크 권한만 미리 확인한 뒤 [SleepTrackingService]를 ACTION_START로 기동한다
     * (실제 시작 로직은 서비스가 받아 [performStart]를 호출하는 쪽에서 수행된다).
     */
    override fun start(sessionId: String, durationMillis: Long, musicName: String?) {
        Log.d("AndroidTrackingManager","start()")
        _trackingState.update { it.copy(permissionDenied = false) }

        // 서비스가 microphone 타입 포그라운드로 선언되어 있어(AndroidManifest.xml), RECORD_AUDIO 권한 없이는
        // startForeground()를 호출할 수 없다. 권한이 없는 상태에서 startForegroundService()만 호출하고
        // 서비스가 startForeground()를 호출하지 못하면 시스템이 ForegroundServiceDidNotStartInTimeException으로
        // 앱을 강제 종료하므로, 서비스를 아예 시작하지 않고 여기서 미리 걸러낸다.
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Log.e("AndroidTrackingManager", "RECORD_AUDIO 권한이 없어 수면 측정을 시작할 수 없습니다")
            QaLog.log(QaEvent.TRACK_BLOCKED, "sessionId" to sessionId, "reason" to "mic_permission_denied", "where" to "manager")
            _trackingState.update { it.copy(permissionDenied = true) }
            return
        }
        QaLog.log(QaEvent.TRACK_START, "sessionId" to sessionId, "step" to "request_fgs", "durationMin" to durationMillis / 60_000)

        val serviceIntent = Intent(context, SleepTrackingService::class.java).apply {
            action = SleepTrackingService.ACTION_START
            putExtra(SleepTrackingService.EXTRA_SESSION_ID, sessionId)
            putExtra(SleepTrackingService.EXTRA_DURATION_MILLIS, durationMillis)
            putExtra(SleepTrackingService.EXTRA_MUSIC_NAME, musicName)
        }
        ContextCompat.startForegroundService(context, serviceIntent)
    }

    // RECORD_AUDIO 권한이 없어 SleepTrackingService가 포그라운드 서비스를 시작하지 못했을 때 호출된다.
    // startForeground()를 마이크 타입으로 호출하려면 권한이 필수이므로, 권한이 없으면 크래시 대신
    // 이 경로로 안전하게 종료하고 State를 통해 UI에 알린다.
    fun notifyPermissionDenied() {
        Log.e("AndroidTrackingManager", "RECORD_AUDIO 권한이 없어 수면 측정을 시작할 수 없습니다")
        QaLog.log(QaEvent.TRACK_BLOCKED, "reason" to "mic_permission_denied", "where" to "service")
        _trackingState.update { it.copy(permissionDenied = true) }
        onRequestStopForeground?.invoke()
    }

    /** 수면 단계 분류 모델(TFLite)을 초기화한다. 실패하면 측정을 정리하고 서비스 종료를 요청한다. */
    private suspend fun initializeModel(): Boolean {
        val initResult = sleepSessionRepository.initializeModel()
        if (initResult.isFailure) {
            Log.e("TrackingService", "모델 초기화 실패", initResult.exceptionOrNull())
            QaLog.log(
                QaEvent.TRACK_BLOCKED, "reason" to "model_init_failed",
                "error" to initResult.exceptionOrNull()?.let { it::class.simpleName },
            )
            clear()
            // 포그라운드 알림이 "수면 측정 중.."에 영구히 머무르지 않도록 정리 콜백을 호출한다.
            onRequestStopForeground?.invoke()
            return false
        }
        return true
    }
    /** 선택된 수면음악이 있으면 재생한다(이미 재생 중이면 볼륨만 맞추고 재시작하지 않는다). */
    private suspend fun playMusic(musicName: String?) {
        musicName?.let {
            withContext(Dispatchers.Main) {
                if (musicPlayer.isPlaying) {
                    musicPlayer.setVolume(SLEEP_MUSIC_BASE_VOLUME)
                    return@withContext
                }
                musicPlayer.setVolume(SLEEP_MUSIC_BASE_VOLUME)
                musicPlayer.play(musicName = it, type = SoundType.SLEEP, startSeconds = 0)
            }
        }
        currentMusicVolume = SLEEP_MUSIC_BASE_VOLUME
        lastStageAppliedToVolume = null
    }

    /** 직전에 볼륨을 맞춰 넣은 단계 — 매 윈도우(30초)마다 같은 단계면 다시 램프를 걸지 않는다. */
    private var lastStageAppliedToVolume: PredictionStageType? = null

    /**
     * 실시간으로 디코딩된 수면 단계에 맞춰 재생 중인 수면음악 볼륨을 부드럽게 바꾼다.
     * 단계가 바뀌지 않았으면(매 30초 윈도우마다 호출되므로) 아무 것도 하지 않는다.
     */
    private suspend fun applyStageVolume(stage: PredictionStageType) {
        if (stage == lastStageAppliedToVolume) return
        lastStageAppliedToVolume = stage
        val targetVolume = SLEEP_MUSIC_BASE_VOLUME * (STAGE_VOLUME_MULTIPLIER[stage] ?: 1.0f)
        withContext(Dispatchers.Main) {
            if (!musicPlayer.isPlaying) return@withContext
            val startVolume = currentMusicVolume
            val step = (targetVolume - startVolume) / STAGE_VOLUME_RAMP_STEPS
            repeat(STAGE_VOLUME_RAMP_STEPS) { i ->
                currentMusicVolume = startVolume + step * (i + 1)
                musicPlayer.setVolume(currentMusicVolume)
                delay(STAGE_VOLUME_RAMP_STEP_MS.milliseconds)
            }
            // 부동소수 오차로 목표치에 정확히 닿지 못하는 경우를 마지막에 맞춰 둔다.
            currentMusicVolume = targetVolume
            musicPlayer.setVolume(targetVolume)
        }
    }

    /** 프리미엄 수면 음악 위에 수면 단계별 실시간 생성 톤을 레이어링한다. */
    private fun observePremiumBrainwaveLayer() {
        premiumBrainwaveJob?.cancel()
        premiumBrainwaveJob = scope.launch {
            premiumGate.isPremium.collect { isPremium ->
                if (isPremium) {
                    applyBrainwaveLayer(_trackingState.value.currentSleepStageType)
                } else {
                    musicPlayer.clearBrainwaveLayer()
                }
            }
        }
    }

    private fun applyBrainwaveLayer(stage: PredictionStageType) {
        val state = _trackingState.value
        // 별도 수면 음악이 선택되어 재생 중인 경우에만 기존 음악 위에 얹는다.
        // 선택 음악이 없거나 저배터리 상태라면 추가 AudioTrack을 실행하지 않는다.
        if (!premiumGate.isPremium.value || !state.isTracking || state.isLowBatteryMode || state.musicName.isNullOrBlank()) {
            musicPlayer.clearBrainwaveLayer()
            return
        }
        val profile = BrainwaveToneProfile.forStage(stage)
        musicPlayer.setBrainwaveLayer(profile.beatFrequencyHz, profile.outputLevel)
        QaLog.log(
            QaEvent.MUSIC_PLAYER,
            "event" to "brainwave_layer_stage",
            "stage" to stage.name,
            "beatHz" to profile.beatFrequencyHz,
            "level" to profile.outputLevel,
        )
    }

    private var wakeVibrator: Vibrator? = null

    /** 진동 알람: 0.8초 울림 / 0.6초 쉼을 반복한다. 알람 용도(USAGE_ALARM)라 무음 모드에서도 울린다. */
    private fun startWakeVibration() {
        runCatching {
            val vibrator = context.getSystemService(VibratorManager::class.java)?.defaultVibrator ?: return
            if (!vibrator.hasVibrator()) return
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            @Suppress("DEPRECATION")
            vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0L, 800L, 600L), 0), attrs)
            wakeVibrator = vibrator
        }.onFailure { Log.w("AndroidTrackingManager", "진동 알람 실패", it) }
    }

    private fun stopWakeVibration() {
        runCatching { wakeVibrator?.cancel() }
        wakeVibrator = null
    }

    /** [MusicPlayer]가 현재 볼륨을 되돌려주지 않으므로 램프의 시작점을 직접 추적해 둔다. */
    private var currentMusicVolume: Float = SLEEP_MUSIC_BASE_VOLUME
    /** 재생 중인 수면음악을 정지한다(측정 종료/취소 시 호출). */
    private suspend fun stopMusicIfMatches(musicName: String?) {
        withContext(Dispatchers.Main) {
            musicPlayer.stop()
        }
        Log.d("AndroidTrackingManager", "음악 정지: $musicName")
    }

    /** 1분(버킷) 단위로 집계된 평균 소음을 state에 반영해 화면에 노출한다. */
    private fun handleMinuteAggregate(aggregate: SleepMinuteAggregate) {
        scope.launch {
            Log.d("SleepTracker", "1분 압축 데이터 수집됨: ${aggregate.timestampBucket}")
            _trackingState.update { current ->
                current.copy(
                    avgNoise = aggregate.avgNoiseDb
                )
            }
        }
    }


    private fun handleWindow(windowData: List<FloatArray>) {
        scope.launch {
            Log.d("AndroidTrackingManager","handleWindow called, isReady=${sleepSessionRepository.isReady()}")
            if (!sleepSessionRepository.isReady()) return@launch

            // 💡 해결: 히스토리가 비어있을 때를 대비해 SensorBridge에서 직접 최신 수치를 가져옴
            val latestNoise = sensorBridge.latestNoiseStats.last

            val currentEnv = EnvironmentFeature(
                timestamp = System.currentTimeMillis(),
                snapshot = EnvironmentFeature.Snapshot(noise = latestNoise),
                stats = EnvironmentFeature.Statistics(
                    noise = Stats(
                        avg = latestNoise,
                        max = sensorBridge.latestNoiseStats.max
                    )
                ),
                flag = EnvironmentFeature.Flag(
                    isNoiseDanger = false
                )
            )

            // 초음파 호흡 피처 6열을 이번 에포크 입력으로 주입한다(수면 단계 모델의 breath_input).
            // 소음 스트림의 30초 경계와 가속도 창의 경계는 위상이 달라 최대 30초 어긋날 수 있다 —
            // 피처 자체가 60초 추적 창 통계라 그 정도 어긋남은 영향이 작다. 없으면 null → 0 행.
            val breath = sensorBridge.consumeLatestBreathFeatures()
            breath?.let {
                Log.d(
                    "SleepTracker",
                    "초음파 호흡: ${it[0] * 60f}회/분, 규칙성=${it[4]}, 품질=${it[BreathFeatureExtractor.QUALITY_IDX]}",
                )
            }
            sleepAnalyzer.pendingEpochBreath = breath

            sleepSessionRepository.analyzeSleepData(
                sensorData = windowData,
                environmentFeature = currentEnv,
            )
                .onSuccess { analysis ->
                    Log.d("SleepTracker", "analyzeSleepData success, history size 증가")
                    Log.d("SleepTracker", "분석 결과: ${analysis.predictionStageType}")
                    _trackingState.update {
                        it.copy(
                            currentSleepStageType = analysis.predictionStageType,
                            displaySleepStageType = liveStageStabilizer.next(analysis.predictionStageType),
                        )
                    }
                    // 알림에는 수면 단계(N3 등 내부 코드)를 노출하지 않는다 — 측정 중 안내만 보여 준다.
                    applyStageVolume(analysis.predictionStageType)
                    applyBrainwaveLayer(analysis.predictionStageType)
                    // 이번 에포크 근거는 기준선에 더하기 전에 비교한다(자기 자신과 비교하지 않게).
                    val noiseStats = sensorBridge.latestNoiseStats
                    val vitals = (sleepAnalyzer.latestVitals() ?: EpochVitals()).copy(
                        lux = latestLux,
                        noiseDb = noiseStats.avg.takeIf { noiseStats.count > 0 && it > 0f },
                    )
                    val evidence = smartWakeSignals.evidence(vitals)
                    smartWakeSignals.add(vitals)
                    // 호흡수(분당)는 품질 게이트를 넘은 에포크만 남긴다(수면 점수의 호흡 항목).
                    val breathPerMin = breath
                        ?.takeIf { (it.getOrNull(BreathFeatureExtractor.QUALITY_IDX) ?: 0f) >= SmartWakeSignalTracker.MIN_BREATH_QUALITY }
                        ?.getOrNull(0)?.times(60f)
                        ?.takeIf { it in 4f..40f }
                    nightSignals.add(System.currentTimeMillis(), vitals.activity, vitals.lux, breathPerMin)
                    maybeTriggerSmartWake(analysis.predictionStageType, evidence)
                }
                .onFailure { Log.e("SleepTracker", "analyzeSleepData 실패", it) }
        }
    }

    /** 버킷마다 만들어진 환경(소음) 정보를 저장소에 반영하고, 최근 60개까지 history로 유지한다. */
    private fun handleEnvironment(envFeature: EnvironmentFeature) {
        Log.d("AndroidTrackingManager","envFeature 수신 = $envFeature")
        scope.launch {
            sleepSessionRepository.updateEnvironmentContext(envFeature)
            _trackingState.update { current ->
                val newHistory = (current.environmentHistory + envFeature.snapshot).takeLast(60)
                current.copy(
                    environmentHistory = newHistory,
                    isNoiseDanger = envFeature.flag.isNoiseDanger,
                )
            }
        }
    }

    /** 가속도/자이로(startMeasuring) + 소음(sensorBridge) 센서를 모두 시작한다. [performStart]에서 호출. */
    private fun startAllSensors() {
        startMeasuring()
        sensorBridge.startNoiseSensor(scope)
        // 초음파 호흡 감지 — 에포크마다 호흡 피처 6열을 모델 입력으로 넣는다
        // (handleWindow 의 consumeLatestBreathFeatures 참고).
        sensorBridge.startUltrasonicCarrier(scope)
    }

    /**
     * SensorBridge가 들고 있는 최신 소음(dB) 값을 1초마다 읽어와 [submitNoise]로
     * 이 클래스의 accel/gyro 윈도우 집계 파이프라인에 합류시킨다.
     * isTracking이 true로 바뀐 뒤에 시작해야 한다(아래 performStart의 버그 수정 주석 참고).
     */
    private fun startSensorBridgeSync() {
        scope.launch {
            while (isActive && _trackingState.value.isTracking) {
                val noise = sensorBridge.latestNoiseStats.last
                val now = System.currentTimeMillis()
                if (noise > 0f) submitNoise(noise, now)
                delay(1000L.milliseconds)
            }
        }
    }

    /**
     * 스마트 알람: 기상 시각 전 설정 범위 안에서 처음으로 얕은 단계가 나오면 알람을 일찍 울린다.
     * 판정은 [decideCompositeSmartWake](수면 단계 + 심박·호흡·움직임·밝기 근거). 끝내 얕은 잠이 안 나오면 [startElapsedTimeUpdater]가 정시에 울린다.
     */
    private suspend fun maybeTriggerSmartWake(stage: PredictionStageType, evidence: WakeEvidence) {
        val state = _trackingState.value
        if (!state.isTracking || state.isAlarmTriggered || !state.isWakeAlarmEnabled) return
        val tz = TimeZone.currentSystemDefault()
        val nowMillis = System.currentTimeMillis()
        val endMillis = state.trackingEndTime.toInstant(tz).toEpochMilliseconds()
        val decision = decideCompositeSmartWake(
            nowMillis = nowMillis,
            startMillis = state.trackingStartTime.toInstant(tz).toEpochMilliseconds(),
            endMillis = endMillis,
            enabled = smartAlarmEnabled,
            rangeMinutes = smartAlarmRangeMinutes,
            stage = stage,
            isMock = classifier.isMockMode(),
            evidence = evidence,
        )
        if (!decision.fire) return
        Log.d("AndroidTrackingManager", "스마트 알람: 얕은 수면($stage) 감지, ${(endMillis - nowMillis) / 60_000}분 일찍 기상")
        QaLog.log(
            QaEvent.ALARM_FIRE, "path" to "smart", "sessionId" to state.sessionId,
            "scheduledAt" to endMillis, "firedAt" to nowMillis, "deltaSec" to (nowMillis - endMillis) / 1000,
            "stage" to stage.name, "rangeMin" to smartAlarmRangeMinutes,
            "reason" to decision.reason, "signals" to evidence.available,
        )
        smartWakeResult = SmartWakeResult(
            firedAtMillis = nowMillis,
            targetMillis = endMillis,
            stage = stage.name,
            reasons = buildList {
                if (evidence.movementUp) add(SmartWakeResult.REASON_MOVEMENT)
                if (evidence.heartUp) add(SmartWakeResult.REASON_HEART)
                if (evidence.breathUnsettled) add(SmartWakeResult.REASON_BREATH)
                if (evidence.lightUp || evidence.lightsOn) add(SmartWakeResult.REASON_LIGHT)
            },
        )
        triggerWakeAlarm()
        QaLog.log(
            QaEvent.ALARM_FIRE,
            "path" to "smart_decision",
            "enabled" to smartAlarmEnabled,
            "rangeMin" to smartAlarmRangeMinutes,
            "mock" to classifier.isMockMode(),
            "stage" to stage.name,
            "evidenceAvailable" to evidence.available,
            "evidencePositive" to evidence.positive,
            "movementUp" to evidence.movementUp,
            "heartUp" to evidence.heartUp,
            "breathUnsettled" to evidence.breathUnsettled,
            "lightUp" to evidence.lightUp,
            "noiseUp" to evidence.noiseUp,
            "lightsOn" to evidence.lightsOn,
            "fire" to decision.fire,
            "reason" to decision.reason,
        )
    }

    /** 마지막으로 알림에 반영한 경과 분 — 같은 분이면 notify 하지 않는다. */
    private var lastNotifiedElapsedMinutes: Long = -1

    private fun trackingNotificationText(hours: Long, minutes: Long): String =
        if (hours > 0) "수면 측정 중 · ${hours}시간 ${minutes}분" else "수면 측정 중 · ${minutes}분"

    /**
     * 측정 중 [QA_HEARTBEAT_MINUTES]분마다 남기는 생존 신호. 밤샘 측정(NIGHT/STAB/BAT/MEM)에서
     * 하트비트 간격이 벌어지거나 끊기면 그 구간에 측정이 멈췄다는 뜻이다.
     */
    private fun logHeartbeat(elapsedMinutes: Long) {
        if (!QaLog.isEnabled) return
        val rt = Runtime.getRuntime()
        val pm = context.getSystemService(android.os.PowerManager::class.java)
        QaLog.log(
            QaEvent.TRACK_HEARTBEAT,
            "sessionId" to _trackingState.value.sessionId,
            "elapsedMin" to elapsedMinutes,
            "sensorWindows" to capturedSensorWindows.size,
            "envWindows" to capturedEnvironmentFeatures.size,
            "mock" to _trackingState.value.isMockData,
            "heapUsedMb" to (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024),
            "interactive" to pm?.isInteractive,
            "powerSave" to pm?.isPowerSaveMode,
            "thermal" to pm?.currentThermalStatus,
        )
    }

    /** 1초마다 경과 시간을 갱신하고 알림 문구를 바꾸며, 기상 시각에 도달하면 [triggerWakeAlarm]을 호출한다. */
    private fun startElapsedTimeUpdater() {
        scope.launch {
            while (isActive && _trackingState.value.isTracking) {
                val startTime = _trackingState.value.trackingStartTime
                val now = Clock.System.now()
                val nowMillis = now.toEpochMilliseconds()

                val startInstant = startTime.toInstant(TimeZone.currentSystemDefault())
                val elapsedMillis = (now - startInstant).inWholeMilliseconds.coerceAtLeast(0)

                _trackingState.update { it.copy(elapsedMillis = elapsedMillis) }

                val totalSeconds = elapsedMillis / 1000
                val hours = totalSeconds / 3600
                val minutes = (totalSeconds % 3600) / 60
                // 예전엔 1초마다 notify 해서(분 단위 문구인데도) 알림이 계속 갱신됐다. 분이 바뀔 때만 갱신한다.
                val elapsedMinutes = totalSeconds / 60
                if (elapsedMinutes != lastNotifiedElapsedMinutes) {
                    lastNotifiedElapsedMinutes = elapsedMinutes
                    onMinuteTick(nowMillis)
                    if (!lowBatteryMode) onNotificationUpdate?.invoke(trackingNotificationText(hours, minutes))
                    if (elapsedMinutes % QA_HEARTBEAT_MINUTES == 0L) logHeartbeat(elapsedMinutes)
                }

                val endInstant = _trackingState.value.trackingEndTime
                    .toInstant(TimeZone.currentSystemDefault())
                val endMillis = endInstant.toEpochMilliseconds()

                if (_trackingState.value.isWakeAlarmEnabled && !_trackingState.value.isAlarmTriggered && nowMillis >= endMillis) {
                    Log.d("AndroidTrackingManager", "기상 시간 도달! 알람 트리거 시작")
                    QaLog.log(
                        QaEvent.ALARM_FIRE, "path" to "primary", "sessionId" to _trackingState.value.sessionId,
                        "scheduledAt" to endMillis, "firedAt" to nowMillis, "deltaSec" to (nowMillis - endMillis) / 1000,
                    )
                    // 스마트 알람을 켰는데 창 안에서 얕은 잠을 못 찾아 정시에 울렸다.
                    if (smartAlarmEnabled && !classifier.isMockMode()) {
                        smartWakeResult = SmartWakeResult(firedAtMillis = nowMillis, targetMillis = endMillis, fallback = true)
                    }
                    triggerWakeAlarm()
                }

                val delayMillis = 1000L - (elapsedMillis % 1000)
                delay(delayMillis.milliseconds)
            }
        }
    }
    /**
     * 설정된 기상 시각이 되었을 때 호출된다: 알람 사운드를 재생하고(필요 시 진동),
     * state의 isAlarmTriggered를 세우고 [wakeAlarmEvent]를 흘려보내 기상 화면으로 이동시킨다.
     * 측정 자체는 멈추지 않는다 — 사용자가 "알람 끄기"를 눌러야 [performFinish]로 이어진다.
     */
    private suspend fun triggerWakeAlarm() = wakeAlarmMutex.withLock {
        if (_trackingState.value.isAlarmTriggered) {
            QaLog.log(QaEvent.ALARM_SKIP, "path" to "primary_or_backup_race", "reason" to "already_triggered", "sessionId" to _trackingState.value.sessionId)
            return@withLock
        }
        Log.d("AndroidTrackingManager", "triggerWakeAlarm() - 기상 알람 트리거")

        // 알람음 재생보다 먼저 취소/플래그를 남긴다 — 백업 알람이 이 사이에 끼어들어
        // 같이 울리는 걸 막는 게 목적이라 순서가 중요하다.
        wakeAlarmScheduler.cancel()
        FallbackGuard.markPrimaryAlarmFired(context)

        _trackingState.update { it.copy(isAlarmTriggered = true) }

        // 백업 경로가 이미 알림 채널 사운드로 울리고 있으면 같이 울리지 않는다(그 알림을 덮어쓰지도 않는다).
        if (!FallbackGuard.isFallbackRinging(context)) {
            playWakeSound()
            // ExoPlayer 재생이 시작되지 못해 알림 채널 사운드로 대체한 경우 해당 알림을
            // 정상 경로의 무음 헤드업으로 덮어쓰지 않는다.
            if (!FallbackGuard.isFallbackRinging(context)) {
                WakeAlarmNotifications.postPrimaryHeadsUp(context)
            }
        }

        onNotificationUpdate?.invoke("기상 알람 울림")

        val sessionId = _trackingState.value.sessionId ?: ""
        _wakeAlarmEvent.emit(sessionId)
    }

    /** 사용자가 고른 알람음(USAGE_ALARM) 또는 진동으로 깨운다. */
    private suspend fun playWakeSound() {
        val alarmSound = sleepSettingRepository.observeSettings().first().alarm.sound
        val finalVolume = audioSystem.getSystemAlarmVolume() * alarmSound.volume
        val playRequested = withContext(Dispatchers.Main.immediate) {
            musicPlayer.stop()
            if (alarmSound.vibrate) {
                startWakeVibration()
                true
            } else {
                musicPlayer.setVolume(finalVolume)
                runCatching {
                    musicPlayer.play(musicName = alarmSound.id, type = SoundType.ALARM)
                }.onFailure { error ->
                    Log.e("AndroidTrackingManager", "기상 알람 ExoPlayer 재생 요청 실패", error)
                    QaLog.log(QaEvent.MUSIC_PLAYER, "event" to "alarm_play_request_failed", "sound" to alarmSound.id)
                }.isSuccess
            }
        }

        // 포그라운드 서비스는 살아 있지만 오디오 플레이어만 준비/시작에 실패하는 경우를 보완한다.
        // 1.8초 이내에 실제 재생 상태가 되지 않으면 ExoPlayer를 중지하고 USAGE_ALARM 채널음으로 전환한다.
        // DND에서 사용자가 알람 소리를 차단한 경우까지 앱이 우회할 수는 없다(OS 정책을 따른다).
        if (!alarmSound.vibrate) {
            delay(1_800)
            val isPlaying = withContext(Dispatchers.Main.immediate) { musicPlayer.isPlaying }
            if (!playRequested || !isPlaying) {
                withContext(Dispatchers.Main.immediate) { musicPlayer.stop() }
                if (!FallbackGuard.isFallbackRinging(context)) {
                    FallbackGuard.markFallbackRinging(context)
                    WakeAlarmNotifications.postBackupRing(context)
                    QaLog.log(QaEvent.ALARM_FIRE, "path" to "player_to_channel_fallback", "sound" to alarmSound.id)
                }
            }
        }
    }

    /**
     * 백업 체크포인트가 기상 시각에 깨어났는데 이 프로세스의 서비스가 아직 살아 있는 경우
     * ([WakeAlarmFallbackReceiver]). 저배터리 모드로 WakeLock 을 놓아 1초 루프가 멈춰 있던 때다.
     * 이미 울렸으면 아무것도 하지 않는다.
     */
    fun ringFromBackup() {
        if (scope.coroutineContext[Job]?.isActive != true) {
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        }
        scope.launch {
            val state = _trackingState.value
            if (state.isAlarmTriggered) return@launch
            if (!state.isTracking && !state.isAlarmStandby) return@launch
            QaLog.log(QaEvent.ALARM_FIRE, "path" to "backup_in_process", "sessionId" to state.sessionId, "standby" to state.isAlarmStandby)
            triggerWakeAlarm()
        }
    }

    /**
     * 측정·대기 루프가 분마다 부른다: 생존 신호(heartbeat), 백업 경로가 쓸 알람음 갱신, 저배터리 판정.
     */
    private suspend fun onMinuteTick(nowMillis: Long) {
        FallbackGuard.recordHeartbeat(context, nowMillis)
        runCatching {
            val sound = sleepSettingRepository.observeSettings().first().alarm.sound
            FallbackGuard.saveAlarmSound(context, sound.id, sound.vibrate)
        }
        checkLowBattery()
    }

    /**
     * 배터리가 [LOW_BATTERY_THRESHOLD_PERCENT]% 이하이고 충전 중이 아니면, 그 밤에는 수면 분석(마이크·센서)을
     * 멈추고 알람만 지킨다. WakeLock 도 놓는다 — 이후 기상은 루프가 깨어 있으면 정상 경로로, 아니면
     * 백업 체크포인트가 [ringFromBackup]으로 울린다. 그때까지 모은 데이터는 리포트에 그대로 쓴다.
     */
    private fun checkLowBattery() {
        if (lowBatteryMode) return
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return
        val level = battery.batteryLevelPercent()
        val charging = battery.isBatteryPluggedIn()
        if (!shouldEnterLowBattery(level, charging)) return
        lowBatteryMode = true
        val state = _trackingState.value
        QaLog.log(
            QaEvent.TRACK_HEARTBEAT, "event" to "low_battery_mode", "sessionId" to state.sessionId,
            "level" to level, "standby" to state.isAlarmStandby,
        )
        if (state.isTracking) {
            musicPlayer.clearBrainwaveLayer()
            runCatching { stopMeasuring() }
            runCatching { sensorBridge.stopNoiseSensor() }
            runCatching { sensorBridge.stopUltrasonicCarrier() }
        }
        _trackingState.update { it.copy(isLowBatteryMode = true) }
        // 백업 체크포인트가 걸려 있는지 확인한다(측정 시작 때 걸어 두지만, 혹시 비어 있으면 다시 건다).
        val wakeAt = standbyWakeAtMillis
            ?: _trackingState.value.trackingEndTime.toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
        val alarmOn = state.isAlarmStandby || state.isWakeAlarmEnabled
        if (alarmOn && !state.isAlarmTriggered && FallbackGuard.backupWakeAt(context) == null) {
            wakeAlarmScheduler.schedule(state.sessionId ?: "", wakeAt)
        }
        onNotificationUpdate?.invoke(
            if (alarmOn) "배터리가 부족해 수면 분석을 멈췄어요. 알람은 정상적으로 울려요"
            else "배터리가 부족해 수면 분석을 멈췄어요"
        )
        onReleaseWakeLock?.invoke()
    }

    /**
     * [triggerWakeAlarm]의 콜드스타트 쌍둥이. 측정 서비스 프로세스가 죽어 있다가
     * [WakeAlarmFallbackReceiver]가 깨운 경우에만 호출된다 — 그래서 센서/예측 히스토리는
     * 전혀 없고, 복구된 세션 식별 정보(ActiveSessionStore 스냅샷)만 들고 시작한다.
     *
     * state를 가장 먼저, 동기적으로 세운다 — MainActivity가 전체화면 인텐트로 곧바로
     * 열리면서 `trackingState.isTracking`을 보고 시작 화면을 고르기 때문에, 알람음
     * 재생 같은 suspend 작업보다 이 갱신이 먼저 끝나 있어야 한다.
     */
    fun performFallbackWake(
        sessionId: String,
        musicName: String?,
        startTimeMillis: Long,
        durationMinutes: Int
    ) {
        Log.w("AndroidTrackingManager", "performFallbackWake() - 백업 경로로 기상 알람 복구")
        val qaNow = System.currentTimeMillis()
        val qaScheduled = startTimeMillis + durationMinutes * 60_000L
        QaLog.log(
            QaEvent.ALARM_FIRE, "path" to "fallback", "sessionId" to sessionId,
            "scheduledAt" to qaScheduled, "firedAt" to qaNow, "deltaSec" to (qaNow - qaScheduled) / 1000,
        )
        isFinishing = false
        if (scope.coroutineContext[Job]?.isActive != true) {
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        }

        val tz = TimeZone.currentSystemDefault()
        val startInstant = Instant.fromEpochMilliseconds(startTimeMillis)
        val durationMillis = durationMinutes * 60_000L
        val endInstant = startInstant + durationMillis.milliseconds

        _trackingState.update {
            it.copy(
                isTracking = true,
                isFinished = false,
                isAlarmTriggered = true,
                sessionId = sessionId,
                musicName = musicName,
                trackingStartTime = startInstant.toLocalDateTime(tz),
                trackingEndTime = endInstant.toLocalDateTime(tz),
                durationMillis = durationMillis,
            )
        }

        FallbackGuard.markPrimaryAlarmFired(context)
        // 백업 알림이 이미 사용자가 고른 알람음으로 울리고 있으면(앱을 그 알림으로 연 경우) 소리는 그쪽에 맡긴다.
        val ringingByNotification = FallbackGuard.isFallbackRinging(context)

        scope.launch {
            if (!ringingByNotification) {
                playWakeSound()
                if (!FallbackGuard.isFallbackRinging(context)) {
                    WakeAlarmNotifications.postPrimaryHeadsUp(context)
                }
            }
            onNotificationUpdate?.invoke("기상 알람 울림")
            _wakeAlarmEvent.emit(sessionId)
        }
    }

    /** 측정 종료 요청(TrackingViewModel.FinishTracking) — 서비스에 ACTION_FINISH를 보내 [performFinish]를 트리거한다. */
    override fun finish(sessionId: String, musicName: String?) {
        Log.d("AndroidTrackingManager", "finish()")
        val serviceIntent = Intent(context, SleepTrackingService::class.java).apply {
            action = SleepTrackingService.ACTION_FINISH
            putExtra(SleepTrackingService.EXTRA_SESSION_ID, sessionId)
            putExtra(SleepTrackingService.EXTRA_MUSIC_NAME, musicName)
        }
        context.startService(serviceIntent)
    }


    /**
     * 서비스(SleepTrackingService.onStartCommand, ACTION_START) 쪽에서 실제로 측정을 시작시키는 함수.
     * 모델 초기화 → 음악 재생 → 센서 시작 → state 갱신 → 경과시간 타이머 시작까지,
     * 측정 사이클의 "시작" 단계에서 일어나는 모든 일이 여기 모여 있다.
     */
    fun performStart(sessionId: String, durationMillis: Long, musicName: String?) {
        Log.d("AndroidTrackingManager","performStart()")
        isFinishing = false
        // 새 측정이 시작되면 지난 밤의 알람 대기·저배터리·백업 울림 상태는 모두 끝난 것이다.
        standbyWakeAtMillis = null
        lowBatteryMode = false
        FallbackGuard.clearStandby(context)
        FallbackGuard.clearFallbackRinging(context)
        WakeAlarmNotifications.cancelAll(context)
        if (scope.coroutineContext[Job]?.isActive != true) {
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        }
        scope.launch {
            isCleanedUp = false
            _trackingState.update { it.copy(isFinished = false) }

            val tz = TimeZone.currentSystemDefault()
            val startTime = Clock.System.now()
            val endTime = startTime.plus(durationMillis.milliseconds).toLocalDateTime(tz)

            // 🐛 버그 수정 (리포트 화면 값이 모두 0으로 표시되던 문제):
            // 예전에는 여기서 모든 필드가 0인 플레이스홀더 SleepSession을 곧바로 DB(SleepSessionEntity)에
            // 저장했습니다. 정상적으로 측정을 마치면 analyzeAndSave()가 같은 sessionId로 실제 데이터를
            // INSERT OR REPLACE해 덮어쓰지만, 앱 강제종료/크래시/OS의 백그라운드 서비스 종료 등으로
            // finish()나 discard() 없이 측정이 중단되면 이 0값 플레이스홀더가 DB에 영구히 남았습니다.
            // 리포트/홈 화면은 getLatestSession()(createdAt 내림차순 LIMIT 1)으로 최신 세션을 가져오는데,
            // 이 플레이스홀더가 실제 완료된 세션보다 최근이면 그대로 "모든 값이 0인 리포트"로 노출됐습니다.
            // 활성 세션 추적은 이미 아래 activeSessionStore가 전담하므로, 완료된 세션만 저장되는
            // SleepSessionEntity 테이블에는 실제 분석 결과(analyzeAndSave)가 나올 때만 기록합니다.

            classifier.initialize(context, allowMock = allowMockModel)
            if (!initializeModel()) return@launch
            QaLog.log(QaEvent.TRACK_START, "sessionId" to sessionId, "step" to "model_ready", "mock" to classifier.isMockMode())

            val wakeAlarmEnabled = sleepSettingRepository.observeSettings().first().alarm.let {
                smartAlarmEnabled = smartAlarmAvailable && it.isSmartAlarmEnabled
                smartAlarmRangeMinutes = it.smartAlarmRange
                FallbackGuard.saveAlarmSound(context, it.sound.id, it.sound.vibrate)
                it.isEnabled
            }

            nightSignals.clear()
            smartWakeResult = null
            playMusic(musicName)
            startAllSensors()

            _trackingState.update {
                it.copy(
                    isTracking = true,
                    isAlarmTriggered = false,
                    // 직전 세션의 경과 시간이 남아 있으면 첫 프레임에 링이 한 바퀴 꽉 찼다가 1초 뒤 12시로 되돌아갔다.
                    elapsedMillis = 0L,
                    isWakeAlarmEnabled = wakeAlarmEnabled,
                    trackingStartTime = startTime.toLocalDateTime(TimeZone.currentSystemDefault()),
                    trackingEndTime = endTime,
                    durationMillis = durationMillis,
                    sessionId = sessionId,
                    musicName = musicName,
                    isMockData = classifier.isMockMode(),
                    isAlarmStandby = false,
                    isLowBatteryMode = false,
                )
            }
            observePremiumBrainwaveLayer()
            applyBrainwaveLayer(PredictionStageType.AWAKE)

            // 🐛 버그 수정: startSensorBridgeSync()의 루프는 `while (isActive && isTracking)` 인데
            // 예전에는 바로 위 상태 갱신보다 먼저 시작돼서 첫 조건 검사에서 isTracking=false 를 보고
            // 즉시 빠져나갔다. 그 결과 마이크 소음이 측정 버퍼로 한 번도 들어가지 않았다.
            // isTracking 이 true 가 된 뒤에 시작한다.
            startSensorBridgeSync()

            activeSessionStore.save(
                sessionId = sessionId,
                startTimeMillis = startTime.toEpochMilliseconds(),
                duration = (durationMillis / 60000).toInt(), // Keeping Int minutes for store if needed, or update store
                musicName = musicName
            )
            activeSessionStore.setAlarmEnabled(wakeAlarmEnabled)
            // 서비스가 살아있는 한 아래 startElapsedTimeUpdater()가 정각에 알람을 울리고
            // 이 예약을 취소한다. 여기서는 그게 안 됐을 경우를 위한 백업만 건다.
            // 기상 알람을 꺼 둔 채 시작했으면 백업도 걸지 않는다.
            if (wakeAlarmEnabled) {
                wakeAlarmScheduler.schedule(sessionId, endTime.toInstant(tz).toEpochMilliseconds())
            }
            QaLog.log(
                QaEvent.TRACK_START, "sessionId" to sessionId, "step" to "started",
                "startAt" to startTime.toEpochMilliseconds(), "wakeAt" to endTime.toInstant(tz).toEpochMilliseconds(),
                "durationMin" to durationMillis / 60_000, "music" to musicName, "mock" to classifier.isMockMode(),
            )
            lastNotifiedElapsedMinutes = -1
            FallbackGuard.recordHeartbeat(context)
            onNotificationUpdate?.invoke("수면 측정 중")
            startElapsedTimeUpdater()
        }
    }
    /**
     * 서비스(ACTION_FINISH) 쪽에서 실제로 측정을 끝내는 함수 — 센서를 멈추고, 수집된 데이터가
     * 충분한지 확인한 뒤([CaptureResult.isSufficient]) 충분하면 [analyzeAndSave]로 분석·저장까지
     * 진행한다. 데이터가 부족하면 분석 없이 바로 isFinished를 세워 화면이 즉시 넘어가게 한다.
     */
    fun performFinish(musicName: String?) {
        // 🐛 버그 수정: TrackingViewModel.FinishTracking, AlarmViewModel.StopAlarm, 알림의
        // ACTION_FINISH 세 경로 모두 이 함수를 부를 수 있는데 재진입 가드가 없었다. 거의 동시에
        // 두 번 불리면 두 번째 analyzeSleepSession() 이 첫 번째가 이미 비운
        // predictionHistoryManager 를 읽어 "분석 데이터 없음"으로 실패하고, 그 결과 세션이
        // DB에 저장되지 않는데도 리포트 화면은 그 sessionId 로 넘어가 10초를 허비했다.
        if (isFinishing) {
            Log.w("AndroidTrackingManager", "performFinish() 중복 호출 무시")
            QaLog.log(QaEvent.TRACK_STOP, "step" to "duplicate_ignored")
            return
        }
        isFinishing = true
        // 알람을 켠 채 기상 시각 전에 측정을 끝냈으면(실수로 종료를 눌렀거나 일찍 끝낸 경우) 측정만
        // 끝내고 알람은 "알람 대기 모드"로 지킨다 — 서비스는 마이크·센서를 끈 채 그대로 두고, 백업
        // 체크포인트도 유지한다. 그 밖의 경우(알람이 이미 울렸거나 꺼져 있음)는 예약을 모두 지운다.
        val standbyWakeAt = standbyTargetOrNull()
        if (standbyWakeAt == null) {
            wakeAlarmScheduler.cancel()
            FallbackGuard.clearStandby(context)
        } else {
            standbyWakeAtMillis = standbyWakeAt
            FallbackGuard.enterStandby(context, standbyWakeAt)
            QaLog.log(QaEvent.TRACK_STOP, "sessionId" to _trackingState.value.sessionId, "step" to "alarm_standby", "wakeAt" to standbyWakeAt)
        }
        WakeAlarmNotifications.cancelAll(context)
        FallbackGuard.clearFallbackRinging(context)
        FallbackGuard.clearFallbackHandling(context)
        // performStart 와 같은 되살리기. scope 가 취소된 상태(clear() 이후)면 launch 가
        // 아무 일도 하지 않고 끝나서, 저장도 isFinished 설정도 전부 조용히 사라졌다.
        if (scope.coroutineContext[Job]?.isActive != true) {
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        }
        scope.launch {
            _trackingState.update {
                it.copy(
                    isTracking = false,
                    isAlarmTriggered = false,
                    isAlarmStandby = standbyWakeAt != null,
                    trackingEndTime = Clock.System.now()
                        .toLocalDateTime(TimeZone.currentSystemDefault())
                )
            }
            stopMusicIfMatches(musicName)
            stopSensors()
            if (standbyWakeAt != null) startStandbyLoop(standbyWakeAt)

            // 센서 종료 직전 큐에 남아 있는 마지막 표본까지 반영한다. 특히 마지막 1분이
            // 30초 경계에 걸쳐 끝나더라도 요약 통계가 빠지지 않도록 잔여 표본을 확정한다.
            bufferMutex.withLock {
                minuteAccel.addAll(accelQueue.pollAll())
                minuteGyro.addAll(gyroQueue.pollAll())
                minuteNoise.addAll(noiseQueue.pollAll())
                processMinuteAggregate(lastBucketTimestamp)
                flushPendingNoiseMinute()
            }

            val capture = collectCapturedData()
            val qaState = _trackingState.value
            val qaTz = TimeZone.currentSystemDefault()
            val qaStartMs = qaState.trackingStartTime.toInstant(qaTz).toEpochMilliseconds()
            val qaEndMs = System.currentTimeMillis()
            QaLog.log(
                QaEvent.TRACK_STOP, "sessionId" to qaState.sessionId, "step" to "sensors_stopped",
                "startAt" to qaStartMs, "endAt" to qaEndMs, "durMin" to (qaEndMs - qaStartMs) / 60_000,
                "sensorWindows" to capture.sensorData.size, "envWindows" to capture.environmentFeatures.size,
            )
            // mock 여부는 allowMockModel(= isDebug)이 아니라 분류기의 실제 상태로 판단한다 —
            // mock은 "디버그 빌드 **그리고** 모델 없음"일 때만 켜지므로, 디버그 빌드에 실제
            // 모델을 넣어 둔 경우 임계값이 실수로 낮아져선 안 된다.
            val isMock = classifier.isMockMode()
            val minWindows = if (isMock) MOCK_MIN_WINDOWS else MIN_WINDOWS
            val minEnvWindows = if (isMock) MOCK_MIN_ENV_WINDOWS else MIN_ENV_WINDOWS
            if(!capture.isSufficient(minWindows, minEnvWindows)) {
                Log.w(
                    "TrackingService",
                    "데이터 부족: 센서 ${capture.sensorData.size}/$minWindows, " +
                        "환경 ${capture.environmentFeatures.size}/$minEnvWindows (mock=$isMock)"
                )
                QaLog.log(
                    QaEvent.TRACK_STOP, "sessionId" to qaState.sessionId, "step" to "result", "result" to "insufficient_data",
                    "sensorWindows" to capture.sensorData.size, "minWindows" to minWindows,
                    "envWindows" to capture.environmentFeatures.size, "minEnvWindows" to minEnvWindows,
                )
                stopForegroundOrKeepStandby()
                activeSessionStore.clear()
                // isFinished 를 세우지 않으면 TrackingViewModel 이 10초 타임아웃을 전부 기다린
                // 뒤에야 화면을 넘긴다. 저장될 세션이 없다는 건 이미 확정이므로 바로 알린다.
                _trackingState.update { it.copy(isFinished = true, finishedSessionId = null) }
                return@launch
            }

            analyzeAndSave(capture)
        }
    }


    /** 측정 동안 쌓아 둔 30초 윈도우/버킷 집계/환경 데이터를 하나의 스냅샷([CaptureResult])으로 모은다. */
    private fun collectCapturedData() = CaptureResult(
        sensorData = capturedSensorWindows.toList(),
        environmentFeatures = capturedEnvironmentFeatures.toList(),
        timestamps = capturedAggregates.map { it.timestampBucket }
    )

    /** 측정 중 사용자가 알람(기상) 시각을 바꿨을 때 trackingEndTime/durationMillis를 재계산해 반영한다. */
    private fun stopActiveWakeAlarmImmediately() {
        FallbackGuard.clearFallbackRinging(context)
        WakeAlarmNotifications.cancelAll(context)
        scope.launch {
            withContext(Dispatchers.Main.immediate) {
                stopWakeVibration()
                musicPlayer.stop()
            }
        }
    }

    override fun updateEndTime(hour: Int, minute: Int) {
        if (_trackingState.value.isAlarmTriggered) stopActiveWakeAlarmImmediately()
        if (_trackingState.value.isAlarmStandby) {
            rescheduleStandby(hour, minute)
            return
        }
        val tz = TimeZone.currentSystemDefault()
        val nowInstant = Clock.System.now()
        val now = nowInstant.toLocalDateTime(tz)

        var endTime = LocalDateTime(
            year = now.year,
            month = now.month,
            day = now.day,
            hour = hour,
            minute = minute,
            second = 0,
            nanosecond = 0
        )

        // 이미 지난 시간이면 내일로 설정
        if (endTime.toInstant(tz) <= nowInstant) {
            endTime = endTime.toInstant(tz).plus(1L, DateTimeUnit.DAY, tz).toLocalDateTime(tz)
        }

        val durationMillis = (endTime.toInstant(tz) - nowInstant).inWholeMilliseconds

        _trackingState.update {
            it.copy(
                trackingEndTime = endTime,
                isAlarmTriggered = false,
                durationMillis = durationMillis
            )
        }

        // 이 함수는 측정 중(isTracking)일 때만 불린다(AlarmViewModel 쪽 가드) — sessionId는
        // 항상 있다. 기상 시각이 바뀌었으니 백업 알람도 새 시각으로 다시 건다.
        val startMillis = _trackingState.value.trackingStartTime.toInstant(tz).toEpochMilliseconds()
        activeSessionStore.updateDuration(((endTime.toInstant(tz).toEpochMilliseconds() - startMillis) / 60_000).toInt())
        if (!_trackingState.value.isWakeAlarmEnabled) return
        _trackingState.value.sessionId?.let { sessionId ->
            wakeAlarmScheduler.schedule(sessionId, endTime.toInstant(tz).toEpochMilliseconds())
        }
    }

    override fun setSmartAlarm(enabled: Boolean, rangeMinutes: Int) {
        smartAlarmEnabled = smartAlarmAvailable && enabled
        smartAlarmRangeMinutes = rangeMinutes.coerceIn(0, 120)
        QaLog.log(
            QaEvent.ALARM_FIRE,
            "path" to "smart_setting_updated_in_session",
            "enabled" to smartAlarmEnabled,
            "rangeMin" to smartAlarmRangeMinutes,
        )
    }

    override fun setWakeAlarmEnabled(enabled: Boolean, hour: Int, minute: Int) {
        if (!enabled && _trackingState.value.isAlarmStandby) {
            stopStandbyAlarm()
            return
        }
        if (!_trackingState.value.isTracking) return
        if (!enabled && _trackingState.value.isAlarmTriggered) stopActiveWakeAlarmImmediately()
        _trackingState.update { it.copy(isWakeAlarmEnabled = enabled, isAlarmTriggered = false) }
        activeSessionStore.setAlarmEnabled(enabled)
        QaLog.log(QaEvent.ALARM_FIRE, "path" to "toggle_in_session", "enabled" to enabled, "hour" to hour, "minute" to minute)
        if (enabled) {
            updateEndTime(hour, minute)
        } else {
            wakeAlarmScheduler.cancel()
        }
    }
    /** 가속도/자이로/소음 센서와 음악/진동을 모두 멈춘다. 멱등(idempotent) — 두 번 불려도 안전하다. */
    private fun stopSensors() {
        // 진동 알람은 센서 정리 여부와 상관없이 항상 멈춘다(콜드스타트 백업 알람 경로 포함).
        stopWakeVibration()
        if (isCleanedUp) return
        isCleanedUp = true
        premiumBrainwaveJob?.cancel()
        premiumBrainwaveJob = null
        runCatching { stopMeasuring() }
        runCatching { sensorBridge.stopNoiseSensor() }
        runCatching { sensorBridge.stopUltrasonicCarrier() }
        runCatching { musicPlayer.stop() }
    }

    /**
     * 측정이 끝난 뒤 수집된 전체 데이터를 [SleepSessionRepository.analyzeSleepSession]에 넘겨
     * 최종 수면 리포트를 만들고 DB에 저장한다. 이 함수가 성공적으로 끝나야 리포트 화면에 보여줄
     * 세션이 실제로 존재하게 된다 — 측정 사이클에서 "저장"이 일어나는 지점.
     */
    private suspend fun analyzeAndSave(capture: CaptureResult) {
        Log.d("AndroidTrackingManager","analyzeAndSave()")
        val sessionId = _trackingState.value.sessionId ?: run {
            // 여기서 그냥 빠져나가면 isFinished 가 끝내 서지 않아, 화면은 10초 타임아웃을
            // 모두 기다린 뒤 존재하지 않는 세션의 리포트로 넘어간다.
            Log.e("TrackingService", "sessionId 가 없어 분석을 건너뜁니다")
            QaLog.log(QaEvent.ANALYZE, "result" to "fail", "reason" to "no_session_id")
            _trackingState.update { it.copy(isFinished = true, finishedSessionId = null) }
            return
        }

        withContext(Dispatchers.Default) {
            sleepSessionRepository.analyzeSleepSession(
                capture.timestamps,
                capture.environmentFeatures,
                sessionId,
                playedMusicName = _trackingState.value.musicName,
                signalTimeline = nightSignals.snapshot(),
                smartWake = smartWakeResult,
            )
        }.onSuccess { report ->
            // analyzeSleepSession()이 이미 DB 저장 + 서버 동기화(보호됨)까지 끝낸다.
            // 여기서 insertSession()을 또 부르면 같은 세션을 중복 저장하고, 그 함수는
            // runCatching 없이 네트워크 호출을 하므로 실패 시 이 코루틴이 그대로 죽는다.
            activeSessionStore.clear()
            QaLog.log(QaEvent.ANALYZE, "sessionId" to report.sessionId, "result" to "ok", "where" to "tracking_finish")
            QaLog.log(QaEvent.TRACK_STOP, "sessionId" to report.sessionId, "step" to "result", "result" to "saved")
            _trackingState.update {
                it.copy(
                    isFinished = true,
                    finishedSessionId = report.sessionId,
                    sessionId = report.sessionId
                )
            }
            onNotificationUpdate?.invoke("측정 완료!")
            stopForegroundOrKeepStandby()
        }.onFailure { e ->
            Log.e("TrackingService", "분석 실패", e)
            QaLog.log(QaEvent.ANALYZE, "sessionId" to sessionId, "result" to "fail", "error" to e::class.simpleName)
            QaLog.log(QaEvent.TRACK_STOP, "sessionId" to sessionId, "step" to "result", "result" to "analyze_failed")
            // 🐛 버그 수정: 분석이 실패해도 isFinished를 설정하지 않아, TrackingScreen의 타이머는
            // 이미 멈췄는데(isTracking=false는 위에서 이미 설정됨) 리포트 화면으로는 영원히
            // 넘어가지 못하고 멈춰 있는 상태가 됐습니다. 실패해도 isFinished는 true로 설정해
            // TrackingViewModel의 리포트 화면 이동 흐름이 계속 진행되도록 합니다.
            //
            // 🐛 버그 수정: finishedSessionId 에 실패한 sessionId를 그대로 넣어 넘겼더니, DB에는
            // 끝내 저장되지 않은 세션을 리포트 화면이 10초 동안 재시도하다 최신 세션으로
            // 대체하는 낭비가 생겼다. 바로 위 "데이터 부족" 분기와 같이 null로 둬서, 저장된
            // 세션이 없다는 사실을 화면이 곧바로 알 수 있게 한다.
            activeSessionStore.clear()
            _trackingState.update {
                it.copy(isFinished = true, finishedSessionId = null)
            }
            stopForegroundOrKeepStandby()
        }
    }

    /**
     * 측정을 끝낼 때 알람을 대기 모드로 남길지. 알람이 켜져 있고, 아직 울리지 않았고, 기상 시각 전이면
     * 그 기상 시각(epoch ms), 아니면 null.
     */
    private fun standbyTargetOrNull(): Long? {
        val state = _trackingState.value
        if (!state.isTracking || !state.isWakeAlarmEnabled || state.isAlarmTriggered) return null
        val wakeAt = state.trackingEndTime.toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
        return wakeAt.takeIf { System.currentTimeMillis() < it }
    }

    /** 측정을 마친 뒤: 알람 대기 중이면 서비스는 두고 알림만 대기 안내로 바꾸고, 아니면 서비스를 끝낸다. */
    private fun stopForegroundOrKeepStandby() {
        val wakeAt = standbyWakeAtMillis
        if (wakeAt == null || !_trackingState.value.isAlarmStandby) {
            onRequestStopForeground?.invoke()
            return
        }
        onNotificationUpdate?.invoke(standbyNotificationText(wakeAt))
    }

    private fun standbyNotificationText(wakeAt: Long): String =
        "알람 대기 중 · ${WakeAlarmNotifications.formatTime(wakeAt)}\n측정은 종료됐고 알람만 기다리고 있어요"

    /**
     * 알람 대기 중에 설정 화면에서 알람 시각을 바꿨다. 대기 루프가 볼 시각, 저장된 대기 기록,
     * 백업 체크포인트, 대기 알림 문구를 모두 새 시각으로 즉시 바꾼다. 이미 울린 뒤면 바꾸지 않는다
     * (그때는 기상 화면에서 끄는 것이 먼저다).
     */
    private fun rescheduleStandby(hour: Int, minute: Int) {
        val state = _trackingState.value
        if (state.isAlarmTriggered) {
            stopActiveWakeAlarmImmediately()
            _trackingState.update { it.copy(isAlarmTriggered = false) }
        }
        val tz = TimeZone.currentSystemDefault()
        val nowInstant = Clock.System.now()
        val today = nowInstant.toLocalDateTime(tz)
        var wakeAt = LocalDateTime(today.year, today.month, today.day, hour, minute, 0, 0).toInstant(tz)
        if (wakeAt <= nowInstant) wakeAt = wakeAt.plus(1L, DateTimeUnit.DAY, tz)
        val wakeAtMillis = wakeAt.toEpochMilliseconds()

        standbyWakeAtMillis = wakeAtMillis
        FallbackGuard.enterStandby(context, wakeAtMillis)
        wakeAlarmScheduler.schedule(state.sessionId ?: "", wakeAtMillis)
        onNotificationUpdate?.invoke(standbyNotificationText(wakeAtMillis))
        QaLog.log(
            QaEvent.ALARM_SCHEDULE, "kind" to "standby_reschedule", "sessionId" to state.sessionId,
            "hour" to hour, "minute" to minute, "wakeAt" to wakeAtMillis,
            "inMin" to (wakeAtMillis - System.currentTimeMillis()) / 60_000,
        )
    }

    /**
     * 알람 대기 모드의 1초 루프. 측정 루프와 같은 방식으로 기상 시각에 [triggerWakeAlarm]을 부르고,
     * 분마다 heartbeat·저배터리를 확인한다. 마이크·센서는 이미 꺼져 있다.
     */
    private fun startStandbyLoop(initialWakeAt: Long) {
        scope.launch {
            var lastMinute = -1L
            while (isActive) {
                val state = _trackingState.value
                if (!state.isAlarmStandby || state.isAlarmTriggered) break
                // 대기 중 알람 시각을 바꾸면 [rescheduleStandby]가 이 값을 바꾼다 — 매 틱 다시 읽는다.
                val wakeAt = standbyWakeAtMillis ?: initialWakeAt
                val now = System.currentTimeMillis()
                val minute = now / 60_000
                if (minute != lastMinute) {
                    lastMinute = minute
                    onMinuteTick(now)
                }
                if (now >= wakeAt) {
                    QaLog.log(
                        QaEvent.ALARM_FIRE, "path" to "standby", "sessionId" to state.sessionId,
                        "scheduledAt" to wakeAt, "firedAt" to now, "deltaSec" to (now - wakeAt) / 1000,
                    )
                    triggerWakeAlarm()
                    break
                }
                delay((1000L - now % 1000L).milliseconds)
            }
        }
    }

    override fun stopStandbyAlarm() {
        if (standbyWakeAtMillis == null && !_trackingState.value.isAlarmStandby) return
        QaLog.log(QaEvent.ALARM_STOP, "path" to "standby", "sessionId" to _trackingState.value.sessionId)
        standbyWakeAtMillis = null
        wakeAlarmScheduler.cancel()
        FallbackGuard.clearStandby(context)
        FallbackGuard.clearFallbackRinging(context)
        FallbackGuard.markPrimaryAlarmFired(context)
        WakeAlarmNotifications.cancelAll(context)
        _trackingState.update { it.copy(isAlarmStandby = false, isAlarmTriggered = false) }
        if (scope.coroutineContext[Job]?.isActive != true) {
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        }
        scope.launch {
            withContext(Dispatchers.Main) {
                stopWakeVibration()
                musicPlayer.stop()
            }
            onRequestStopForeground?.invoke()
        }
    }
    /** 전체 정리: 센서를 멈추고 이 매니저의 코루틴 스코프를 취소한다(취소/모델초기화실패/정상종료 공통 경로). */
    fun clear() {
        stopSensors()
        sleepSessionRepository.closeModel()
        scope.cancel()
    }

    // ────────────────────────────────────────────────────────────────────────
    // 센서 수집·버킷 집계 (구 AndroidSleepMeasureManager)
    // ────────────────────────────────────────────────────────────────────────

    /** 가속도/자이로 센서 원본 이벤트를 받는 콜백. 측정 중일 때만 각자의 큐에 타임스탬프와 함께 쌓아 둔다. */
    override fun onSensorChanged(event: SensorEvent?) {
        if (!isMeasuring || event == null) return
        val now = System.currentTimeMillis()
        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                accelQueue.addLast(RawAccel(event.values.clone(), now))
            }
            Sensor.TYPE_GYROSCOPE -> {
                gyroQueue.addLast(RawGyro(event.values.clone(), now))
            }
            Sensor.TYPE_LIGHT -> {
                latestLux = event.values.firstOrNull()
            }
        }
    }

    /** 센서 정확도 변화는 이 앱에서 쓰지 않으므로 아무 것도 하지 않는다(SensorEventListener 인터페이스 요구사항). */
    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    /**
     * 이름이 startMeasuring/stopMeasuring 인 이유: TrackingManager 인터페이스의 start(sessionId, …)와
     * 이름이 겹치면 "센서 등록"과 "포그라운드 서비스 시작"이라는 전혀 다른 두 동작이 오버로드로
     * 나란히 서게 된다.
     */
    private fun startMeasuring() {
        if (isMeasuring) return
        isMeasuring = true

        scope.launch {
            clearAllBuffers()
            lastBucketTimestamp = (System.currentTimeMillis() / WINDOW_BUCKET_MS) * WINDOW_BUCKET_MS
            registerSensorListeners()
            scheduleWindowUpdate()
        }
    }

    /** 메인 스레드에서 가속도계/자이로스코프 리스너(this)를 SENSOR_DELAY_GAME 주기로 등록한다. */
    private suspend fun registerSensorListeners() {
        withContext(Dispatchers.Main) {
            accelerometer?.let {
                sensorManager.registerListener(this@AndroidTrackingManager, it, SensorManager.SENSOR_DELAY_GAME)
            }
            gyroscope?.let {
                sensorManager.registerListener(this@AndroidTrackingManager, it, SensorManager.SENSOR_DELAY_GAME)
            }
            lightSensor?.let {
                sensorManager.registerListener(this@AndroidTrackingManager, it, SensorManager.SENSOR_DELAY_NORMAL)
            }
        }
    }

    /**
     * 예전에는 전용 measureScope 를 cancel 해서 집계 루프를 멈췄지만, 이제 측정 코루틴도 이 클래스의
     * scope 위에서 돈다. scope 는 stopSensors() 이후에도 분석·저장에 계속 쓰이므로 여기서 취소하지
     * 않고, 루프의 `while (isMeasuring)` 조건으로 빠져나가게 한다.
     */
    private fun stopMeasuring() {
        isMeasuring = false
        sensorManager.unregisterListener(this)
    }

    /** startSensorBridgeSync가 읽어온 소음 값을 가속도/자이로와 같은 윈도우 집계 큐에 합류시킨다. */
    private fun submitNoise(db: Float, timestamp: Long) {
        if (!isMeasuring) return
        noiseQueue.addLast(RawNoise(db, timestamp))
    }

    /** 새 측정을 시작하기 전, 이전 세션에서 남았을 수 있는 모든 버퍼/캘리브레이션 상태를 초기화한다. */
    private suspend fun clearAllBuffers() {
        bufferMutex.withLock {
            accelQueue.clear()
            gyroQueue.clear()
            noiseQueue.clear()

            minuteAccel.clear()
            minuteGyro.clear()
            minuteNoise.clear()
            pendingNoiseMinuteSamples.clear()
            pendingNoiseMinuteMovementCount = 0
            pendingNoiseMinuteStart = null
            pendingNoiseMinuteIndex = null

            capturedSensorWindows.clear()
            capturedAggregates.clear()
            capturedEnvironmentFeatures.clear()
            smartWakeSignals.clear()
            nightSignals.clear()
            smartWakeResult = null
            liveStageStabilizer.reset()
            latestLux = null

            sessionAmbientBaselineDb = null
            calibrationBucketNoiseAvgs.clear()
            consecutiveDangerBuckets = 0
        }
    }

    /**
     * 500ms마다 큐에 쌓인 원시 센서 샘플을 분(버킷) 단위 버퍼로 옮기고, 30초 버킷이
     * 넘어갈 때마다 [processMinuteAggregate]를 호출해 그 구간을 하나의 분석 단위로 확정한다.
     */
    private fun scheduleWindowUpdate() {
        scope.launch {
            while (isMeasuring) {
                delay(1_000.milliseconds) // 큐 폴링 빈도를 낮춰 장시간 측정 배터리 사용량을 줄인다.

                val now = System.currentTimeMillis()
                val currentBucket = (now / WINDOW_BUCKET_MS) * WINDOW_BUCKET_MS

                // 1. Thread-safe 큐에서 임시로 데이터를 안전하게 먼저 꺼냄 (락 범위 최소화)
                val newAccels = accelQueue.pollAll()
                val newGyros = gyroQueue.pollAll()
                val newNoises = noiseQueue.pollAll()

                bufferMutex.withLock {
                    minuteAccel.addAll(newAccels)
                    minuteGyro.addAll(newGyros)
                    minuteNoise.addAll(newNoises)

                    if (currentBucket > lastBucketTimestamp) {
                        processMinuteAggregate(lastBucketTimestamp)
                        lastBucketTimestamp = currentBucket
                    }
                }
            }
        }
    }

    /**
     * 한 버킷(30초) 분량의 원시 샘플을 모델 입력용 7채널 윈도우로 합치고, 움직임/소음 통계를
     * 계산해 실시간 분석([handleWindow]), 분 집계([handleMinuteAggregate]), 환경 정보
     * ([handleEnvironment])로 각각 전달한다. 이 함수가 끝나면 다음 버킷을 위해 버퍼를 비운다.
     */
    private fun processMinuteAggregate(bucketTimestamp: Long) {
        if (minuteAccel.isEmpty() && minuteNoise.isEmpty()) return

        // 💡 1주차 로드맵: 가속도계 + 자이로스코프 RAW 데이터 로깅 (7채널)
        // 버킷의 마지막 소음값을 일괄 태깅하지 않고, 각 accel 샘플과 시간상 가장 가까운
        // 소음 샘플을 매칭합니다(accel/noise 모두 타임스탬프 오름차순이므로 two-pointer로 O(n+m)).
        var noiseIdx = 0
        val windowData = minuteAccel.mapIndexed { index, accel ->
            val gyro = minuteGyro.getOrNull(index) ?: RawGyro(floatArrayOf(0f, 0f, 0f), accel.timestamp)

            while (noiseIdx < minuteNoise.size - 1 &&
                abs(minuteNoise[noiseIdx + 1].timestamp - accel.timestamp) <=
                abs(minuteNoise[noiseIdx].timestamp - accel.timestamp)
            ) {
                noiseIdx++
            }
            val noise = minuteNoise.getOrNull(noiseIdx)?.db ?: DEFAULT_NOISE_DB

            floatArrayOf(
                accel.values[0], accel.values[1], accel.values[2], // 0, 1, 2: Accel XYZ
                gyro.values[0], gyro.values[1], gyro.values[2],    // 3, 4, 5: Gyro XYZ
                noise                                              // 6: Noise
            )
        }

        if (windowData.isNotEmpty()) {
            capturedSensorWindows.add(windowData)
            handleWindow(windowData)
        }

        val bucketNoiseValues = minuteNoise.map { it.db }
        val bucketNoiseStats = StatsUtil.computeStats(bucketNoiseValues)
        val bucketLeq = NoiseLevel.leq(bucketNoiseValues)
        val movementCount = countMovements(minuteAccel)

        // 30초 버킷을 2개 모아 1분 표본을 만든다. 1분 대표 Leq(그래프)는 에너지 평균,
        // 1분 평균 소음(요약 숫자)은 표본 중앙값으로 분리한다.
        val minuteIndex = bucketTimestamp / 60_000L
        if (pendingNoiseMinuteIndex != null && pendingNoiseMinuteIndex != minuteIndex) {
            flushPendingNoiseMinute()
        }
        if (pendingNoiseMinuteStart == null) pendingNoiseMinuteStart = bucketTimestamp
        pendingNoiseMinuteIndex = minuteIndex
        pendingNoiseMinuteSamples.addAll(bucketNoiseValues)
        pendingNoiseMinuteMovementCount += movementCount

        // 두 번째 30초 구간이 끝나는 시점에 1분 집계를 확정한다.
        if (bucketTimestamp % 60_000L >= 30_000L) {
            flushPendingNoiseMinute()
        }

        // 30초 버킷 데이터는 수면 모델 입력에만 사용한다.

        minuteAccel.clear()
        minuteGyro.clear()
        minuteNoise.clear()
    }

    /** 누적된 두 개의 30초 입력을 1분 리포트 표본으로 확정한다. */
    private fun flushPendingNoiseMinute() {
        val samples = pendingNoiseMinuteSamples.toList()
        if (samples.isEmpty()) {
            pendingNoiseMinuteSamples.clear()
            pendingNoiseMinuteMovementCount = 0
            pendingNoiseMinuteStart = null
            pendingNoiseMinuteIndex = null
            return
        }
        // 평균·그래프·DB 모두 같은 LAeq(에너지 평균)를 사용한다.
        // 이전에는 요약 숫자만 중앙값, 그래프는 Leq라 같은 세션에서 서로 다른 값이 표시됐다.
        val minuteLeq = NoiseLevel.leq(samples) ?: DEFAULT_NOISE_DB
        val rawStats = StatsUtil.computeStats(samples)
        val minuteStats = rawStats.copy(avg = minuteLeq)
        val timestamp = pendingNoiseMinuteStart ?: System.currentTimeMillis()
        val aggregate = SleepMinuteAggregate(
            timestampBucket = timestamp,
            avgNoiseDb = minuteLeq,
            maxNoiseDb = rawStats.max.ifEmpty(rawStats.count, DEFAULT_NOISE_DB),
            minNoiseDb = rawStats.min.ifEmpty(rawStats.count, DEFAULT_NOISE_DB),
            movementCount = pendingNoiseMinuteMovementCount,
        )
        capturedAggregates.add(aggregate)
        handleMinuteAggregate(aggregate)

        // 그래프 표본과 리포트 요약에 동일한 1분 Leq를 보관한다.
        val environment = createEnvironmentFeature(timestamp, minuteStats, minuteLeq)
        capturedEnvironmentFeatures.add(environment)
        handleEnvironment(environment)

        pendingNoiseMinuteSamples.clear()
        pendingNoiseMinuteMovementCount = 0
        pendingNoiseMinuteStart = null
        pendingNoiseMinuteIndex = null
    }

    /** 이 버킷에서 가속도 벡터 크기가 임계값([MOVEMENT_THRESHOLD_MS2])을 넘은 샘플 수를 센다(움직임 횟수). */
    private fun countMovements(accel: List<RawAccel>): Int = accel.count {
        val force = sqrt(it.values[0] * it.values[0] + it.values[1] * it.values[1] + it.values[2] * it.values[2])
        force > MOVEMENT_THRESHOLD_MS2
    }

    /** 이 버킷의 소음 통계로 [EnvironmentFeature]를 만든다(위험 여부는 [resolveNoiseDanger]가 판정). */
    private fun createEnvironmentFeature(
        timestamp: Long,
        noiseStats: StatsUtil.RollingStats,
        bucketLeq: Float?,
    ): EnvironmentFeature {
        return EnvironmentFeature(
            timestamp = timestamp,
            snapshot = EnvironmentFeature.Snapshot(
                // 바로 위 SleepMinuteAggregate 는 ifEmpty 가드를 쓰는데 여기만 빠져 있었다.
                // 마이크가 한 샘플도 못 주면 StatsUtil 이 0f 를 돌려주는데, 리포트 차트는
                // 0 을 "값 없음" 센티넬로 보고 걸러낸다(ChartUtil.chunkedAverageOrNull).
                // 그래서 권한이 막히거나 오디오 포커스를 잃은 세션은 모든 버킷이 0f 가 되어
                // **소음 그래프가 통째로 안 그려졌다.** 실제 dB 는 30~120 으로 클램프되므로
                // 0 은 측정값일 수 없다.
                noise = bucketLeq ?: DEFAULT_NOISE_DB,
                peak = noiseStats.max.takeIf { noiseStats.count > 0 },
            ),
            stats = EnvironmentFeature.Statistics(
                noise = Stats(noiseStats.avg, noiseStats.std, noiseStats.min, noiseStats.max),
            ),
            flag = EnvironmentFeature.Flag(
                isNoiseDanger = resolveNoiseDanger(noiseStats),
            )
        )
    }

    /**
     * 이번 버킷이 "소음 위험"인지 판정합니다.
     * 1) 세션 초반 [CALIBRATION_BUCKET_COUNT]개 버킷의 하위 20% 분위수로 이 밤의 개인 배경소음 기준선을
     *    추정하고, 절대 임계값([NOISE_DANGER_THRESHOLD])보다 낮아지지는 않게 하한을 둔 채
     *    기준선 대비 상대적으로 판단합니다.
     * 2) 연속 [MIN_CONSECUTIVE_DANGER_BUCKETS]개 버킷 이상 임계값을 넘어야 위험으로 확정해
     *    단발성 스파이크에 의한 오탐을 줄입니다.
     */
    private fun resolveNoiseDanger(noiseStats: StatsUtil.RollingStats): Boolean {
        if (noiseStats.count == 0) {
            consecutiveDangerBuckets = 0
            return false
        }

        if (sessionAmbientBaselineDb == null) {
            calibrationBucketNoiseAvgs.add(noiseStats.avg)
            if (calibrationBucketNoiseAvgs.size >= CALIBRATION_BUCKET_COUNT) {
                // 평균 대신 하위 20% 분위수: 초반 뒤척임·폰 조작 소음에 기준선이 끌려 올라가지 않게 한다.
                sessionAmbientBaselineDb = com.somniwave.app.util.NoiseBaseline.estimate(calibrationBucketNoiseAvgs)
            }
        }

        val effectiveThreshold = sessionAmbientBaselineDb?.let { baseline ->
            maxOf(NOISE_DANGER_THRESHOLD, baseline + DANGER_BASELINE_DELTA_DB)
        } ?: NOISE_DANGER_THRESHOLD

        consecutiveDangerBuckets = if (noiseStats.avg > effectiveThreshold) {
            consecutiveDangerBuckets + 1
        } else {
            0
        }
        return consecutiveDangerBuckets >= MIN_CONSECUTIVE_DANGER_BUCKETS
    }

    /** 동시성 큐에 쌓인 모든 항목을 한 번에 꺼내 리스트로 비운다(락 없이 최소한의 시간만 점유). */
    private fun <T> ConcurrentLinkedDeque<T & Any>.pollAll(): List<T> {
        val result = mutableListOf<T>()
        var item = this.poll()
        while (item != null) {
            result.add(item)
            item = this.poll()
        }
        return result
    }

    /** count가 0(샘플이 전혀 없었음)이면 default 값으로, 아니면 원래 값을 그대로 쓴다. */
    private fun Float.ifEmpty(count: Int, default: Float): Float = if (count == 0) default else this
}