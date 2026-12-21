package com.somniwave.app.domain.alarm

import com.somniwave.app.enum_.PredictionStageType

/**
 * 한 에포크(30초)의 생체·환경 신호. 측정할 수 없었던 값은 null 이다(그 신호는 판정에서 빠진다).
 *
 * - [activity]: 가속도 활동량(에포크 평균, g). 뒤척이면 커진다.
 * - [heartRate]/[heartQuality]: 폰 가속도 심탄도(BCG)로 잰 심박(bpm)과 신호 품질(0~1).
 * - [breathRegularity]/[breathQuality]: 호흡 규칙성(0~1, 클수록 고름)과 품질 게이트(0~1).
 * - [lux]: 주변 밝기. 폰을 엎어 두면 0 근처라 판정에 거의 영향이 없다 — 불을 켜거나 해가 들 때만 의미가 있다.
 * - [noiseDb]: A-가중치 소음 레벨. 원음은 보관하지 않고 주변 소리 변화의 보조 단서로만 사용한다.
 */
data class EpochVitals(
    val activity: Float? = null,
    val heartRate: Float? = null,
    val heartQuality: Float? = null,
    val breathRegularity: Float? = null,
    val breathQuality: Float? = null,
    val lux: Float? = null,
    val noiseDb: Float? = null,
)

/** 지금 에포크가 "얕은 잠/깨어나는 중"이라는 보조 근거들. */
data class WakeEvidence(
    val movementUp: Boolean = false,
    val heartUp: Boolean = false,
    val breathUnsettled: Boolean = false,
    val lightUp: Boolean = false,
    val noiseUp: Boolean = false,
    /** 갑자기 밝아짐(불을 켬) — 이미 깨어 있을 가능성이 크다. */
    val lightsOn: Boolean = false,
    /** 이번 에포크에서 비교할 수 있었던 신호 수(측정 불가·기준선 부족은 빠진다). */
    val available: Int = 0,
) {
    val positive: Int get() = listOf(movementUp, heartUp, breathUnsettled, lightUp, noiseUp).count { it } + if (lightsOn) 2 else 0
}

/**
 * 밤사이 신호를 쌓아 두고, 지금 에포크를 그 사람의 그 밤 기준선(중앙값)과 비교해 [WakeEvidence] 를 낸다.
 * 남과 비교하지 않는다 — 심박·활동량은 사람마다, 폰 위치마다 크게 다르기 때문이다.
 * 측정 초반 [MIN_BASELINE_EPOCHS] 에포크(15분)는 기준선이 불안정해 비교하지 않는다.
 */
class SmartWakeSignalTracker {
    private val activities = ArrayList<Float>()
    private val heartRates = ArrayList<Float>()
    private val heartQualities = ArrayList<Float>()
    private val breathRegs = ArrayList<Float>()
    private val luxes = ArrayList<Float>()
    private val noiseLevels = ArrayList<Float>()

    /** 에포크 하나를 기준선에 더한다. 비교([evidence])는 더하기 **전에** 해야 자기 자신과 비교하지 않는다. */
    fun add(v: EpochVitals) {
        v.activity?.let { activities += it }
        if (v.heartRate != null && v.heartRate > 0f && (v.heartQuality ?: 0f) > 0f) {
            heartRates += v.heartRate
            heartQualities += v.heartQuality ?: 0f
        }
        if (v.breathRegularity != null && (v.breathQuality ?: 0f) >= MIN_BREATH_QUALITY) breathRegs += v.breathRegularity
        v.lux?.let { luxes += it }
        v.noiseDb?.takeIf { it > 0f }?.let { noiseLevels += it }
    }

    fun evidence(v: EpochVitals): WakeEvidence {
        var available = 0
        var movementUp = false
        var heartUp = false
        var breathUnsettled = false
        var lightUp = false
        var noiseUp = false
        var lightsOn = false

        if (v.activity != null && activities.size >= MIN_BASELINE_EPOCHS) {
            available++
            val base = median(activities)
            movementUp = v.activity > base * MOVEMENT_RATIO && v.activity - base > MOVEMENT_MIN_DELTA_G
        }
        // 품질이 그 밤 중앙값 이상인 에포크만 믿는다(폰이 몸에서 멀어지면 심박이 엉뚱하게 잡힌다).
        if (v.heartRate != null && v.heartRate > 0f && heartRates.size >= MIN_BASELINE_EPOCHS &&
            (v.heartQuality ?: 0f) >= median(heartQualities)
        ) {
            available++
            heartUp = v.heartRate >= median(heartRates) * HEART_RATIO
        }
        if (v.breathRegularity != null && (v.breathQuality ?: 0f) >= MIN_BREATH_QUALITY &&
            breathRegs.size >= MIN_BASELINE_EPOCHS
        ) {
            available++
            breathUnsettled = v.breathRegularity < median(breathRegs) - BREATH_DROP
        }
        if (v.noiseDb != null && v.noiseDb > 0f && noiseLevels.size >= MIN_BASELINE_EPOCHS) {
            available++
            // 소음의 절대값이 아니라 이 사용자의 밤 기준선보다 6dB 이상 커진 경우만 보조 단서로 인정.
            noiseUp = v.noiseDb >= median(noiseLevels) + NOISE_UP_DELTA_DB
        }
        if (v.lux != null && luxes.size >= MIN_BASELINE_EPOCHS) {
            val base = median(luxes)
            // 엎어 둔 폰(계속 0 근처)은 신호가 없는 것으로 본다.
            if (v.lux >= LIGHT_MIN_LUX || base >= LIGHT_MIN_LUX) {
                available++
                lightsOn = v.lux >= LIGHTS_ON_LUX && v.lux >= base * LIGHTS_ON_RATIO
                lightUp = !lightsOn && v.lux >= LIGHT_MIN_LUX && v.lux >= base * LIGHT_UP_RATIO
            }
        }
        return WakeEvidence(
            movementUp = movementUp,
            heartUp = heartUp,
            breathUnsettled = breathUnsettled,
            lightUp = lightUp,
            noiseUp = noiseUp,
            lightsOn = lightsOn,
            available = available,
        )
    }

    fun clear() {
        activities.clear(); heartRates.clear(); heartQualities.clear(); breathRegs.clear(); luxes.clear(); noiseLevels.clear()
    }

    companion object {
        const val MIN_BASELINE_EPOCHS = 30
        const val MOVEMENT_RATIO = 2f
        const val MOVEMENT_MIN_DELTA_G = 0.002f
        const val HEART_RATIO = 1.05f
        const val MIN_BREATH_QUALITY = 0.3f
        const val BREATH_DROP = 0.15f
        const val LIGHT_MIN_LUX = 5f
        const val LIGHT_UP_RATIO = 2f
        const val LIGHTS_ON_LUX = 50f
        const val LIGHTS_ON_RATIO = 5f
        const val NOISE_UP_DELTA_DB = 6f

        internal fun median(xs: List<Float>): Float {
            val s = xs.sorted()
            val n = s.size
            return if (n % 2 == 1) s[n / 2] else (s[n / 2 - 1] + s[n / 2]) / 2f
        }
    }
}

/** 판정 결과와 그 이유(QA 로그용). */
data class SmartWakeDecision(val fire: Boolean, val reason: String)

/** 창이 끝나기 이만큼 전부터는 보조 근거 없이 수면 단계만으로 깨운다(정시까지 깊은 잠에 갇히지 않게). */
const val SMART_WAKE_FALLBACK_MINUTES = 5

/**
 * 복합 스마트 알람 판정(순수 함수). 수면 단계에 심박·호흡·움직임·밝기 근거를 더해 "지금이 얕은 잠인가"를 정한다.
 *
 * - 창·mock·기능 꺼짐 조건은 [decideSmartWake] 와 같다. 깊은 잠(N3)·REM 에서는 깨우지 않는다.
 * - 단계 점수: AWAKE = 2, N1·N2 = 1. AWAKE가 아니면 움직임·심박·호흡·밝기·소음 중 보조 근거가 함께 있어야 한다.
 * - 마이크는 원음 분류에 쓰지 않고, 야간 기준선보다 소음이 6dB 이상 상승했는지만 보조 단서로 사용한다.
 * - 비교할 신호가 하나도 없으면(폰이 몸에서 멀거나 측정 초반) 예전처럼 단계만 본다(AWAKE/N1/N2 면 울림).
 * - 신호가 있으면 합이 2 이상일 때 울린다 — N2 만으로는 부족하고, 뒤척임·심박 상승·호흡 흐트러짐·밝아짐 중
 *   하나가 더 있어야 한다. 단계 판정이 한 번 튀어 N2 로 잘못 나와도 바로 깨우지 않는다.
 * - 창 끝 [SMART_WAKE_FALLBACK_MINUTES] 분 안에서는 단계만으로 깨운다.
 */
fun decideCompositeSmartWake(
    nowMillis: Long,
    startMillis: Long,
    endMillis: Long,
    enabled: Boolean,
    rangeMinutes: Int,
    stage: PredictionStageType?,
    isMock: Boolean,
    evidence: WakeEvidence,
): SmartWakeDecision {
    if (!decideSmartWake(nowMillis, startMillis, endMillis, enabled, rangeMinutes, stage, isMock)) {
        return SmartWakeDecision(false, "stage_or_window")
    }
    val remainingMillis = endMillis - nowMillis
    // AWAKE/N1은 그 자체로 얕은 단계다. 센서 보조 신호가 수집되었지만 변화량이 작다는 이유로
    // 계속 정시까지 기다리던 이전 로직을 완화한다. N2는 보조 신호 1개 또는 마지막 5분에서만 허용한다.
    if (stage == PredictionStageType.AWAKE) return SmartWakeDecision(true, "stage_awake")
    if (stage == PredictionStageType.N1) return SmartWakeDecision(true, "stage_n1")
    if (remainingMillis <= SMART_WAKE_FALLBACK_MINUTES * 60_000L) {
        return SmartWakeDecision(true, "window_end_fallback")
    }
    if (stage == PredictionStageType.N2 && (evidence.available == 0 || evidence.positive >= 1)) {
        return SmartWakeDecision(true, if (evidence.available == 0) "stage_n2_no_aux_signal" else "stage_n2_with_aux_signal")
    }
    val reason = buildString {
        append("wait_stage=").append(stage?.name ?: "unknown")
        append(",available=").append(evidence.available)
        append(",positive=").append(evidence.positive)
        if (evidence.movementUp) append(",move")
        if (evidence.heartUp) append(",heart")
        if (evidence.breathUnsettled) append(",breath")
        if (evidence.lightUp) append(",light")
        if (evidence.noiseUp) append(",noise")
        if (evidence.lightsOn) append(",lights_on")
    }
    return SmartWakeDecision(false, reason)
}
