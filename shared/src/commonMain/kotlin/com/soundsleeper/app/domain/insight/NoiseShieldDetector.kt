package com.soundsleeper.app.domain.insight

/**
 * "소음 방어 실드"의 판정부(오디오·센서와 분리한 순수 로직).
 *
 * 1초마다 들어오는 소음(dB)으로 방의 평소 소음(기준선)을 천천히 따라가다가, 기준선보다 확 튀는
 * 소리(문 닫힘, 차 경적, 코골이 폭발 등)가 오면 "지금 가려야 한다"고 알린다.
 *
 * - 기준선은 조용한 표본만 반영하는 지수이동평균이다. 스파이크 자체가 기준선을 끌어올리지 않게 한다.
 * - 한 번 발동하면 [cooldownMillis] 동안은 다시 발동하지 않고 기준선도 갱신하지 않는다 —
 *   우리가 튼 마스킹 소리를 마이크가 다시 들어 스스로를 계속 깨우는 되먹임을 막는다.
 * - 기준선이 잡히기 전(처음 [warmupSamples]개)에는 발동하지 않는다.
 */
class NoiseShieldDetector(
    private val minSpikeDb: Float = MIN_SPIKE_DB,
    private val riseOverBaselineDb: Float = RISE_OVER_BASELINE_DB,
    private val cooldownMillis: Long = COOLDOWN_MILLIS,
    private val warmupSamples: Int = WARMUP_SAMPLES,
) {
    private var baseline: Float? = null
    private var samples = 0
    private var lastTriggerAt: Long? = null

    /** 현재 기준선(dB). 아직 없으면 null. */
    val currentBaseline: Float? get() = baseline

    /**
     * 표본 하나를 넣는다. 지금 마스킹을 시작해야 하면 true.
     * @param isAsleep 깨어 있는 동안(입면 전)에는 가릴 필요가 없으므로 기준선만 갱신한다.
     */
    fun feed(noiseDb: Float, timestampMillis: Long, isAsleep: Boolean): Boolean {
        if (noiseDb <= 0f) return false
        val last = lastTriggerAt
        if (last != null && timestampMillis - last < cooldownMillis) return false

        val base = baseline
        val isSpike = base != null && noiseDb >= minSpikeDb && noiseDb - base >= riseOverBaselineDb
        if (isSpike && isAsleep && samples >= warmupSamples) {
            lastTriggerAt = timestampMillis
            return true
        }
        if (!isSpike) {
            baseline = if (base == null) noiseDb else base + (noiseDb - base) * BASELINE_ALPHA
            samples++
        }
        return false
    }

    fun reset() {
        baseline = null
        samples = 0
        lastTriggerAt = null
    }

    companion object {
        /** 이보다 작은 소리는 기준선보다 튀어도 가리지 않는다(조용한 방의 작은 변화). */
        const val MIN_SPIKE_DB = 45f
        /** 기준선보다 이만큼 이상 커져야 "튀는 소리"로 본다. */
        const val RISE_OVER_BASELINE_DB = 10f
        /** 마스킹 한 번(페이드인~유지~페이드아웃) + 여유. 이 동안 재발동·기준선 갱신을 하지 않는다. */
        const val COOLDOWN_MILLIS = 120_000L
        /** 기준선을 믿기 전에 모을 표본 수(1초 간격 → 1분). */
        const val WARMUP_SAMPLES = 60
        private const val BASELINE_ALPHA = 0.02f
    }
}
