package com.somniwave.app.util

import kotlin.math.log10
import kotlin.math.pow

/**
 * 소음 dB 계산 도우미. 소음계의 LAeq 와 같은 정의(에너지 평균)로 맞춘다.
 *
 * dB 값을 그대로 산술평균하면 조용한 구간과 시끄러운 구간이 섞일 때 소음계와 수 dB 어긋난다.
 * 그래서 평균은 언제나 에너지(10^(dB/10))로 바꿔 평균한 뒤 다시 dB 로 돌린다.
 */
object NoiseLevel {
    fun dbToEnergy(db: Double): Double = 10.0.pow(db / 10.0)
    fun energyToDb(energy: Double): Double = 10.0 * log10(energy)

    /** dB 값들의 에너지 평균(Leq). 비어 있으면 null. */
    fun leq(dbs: Collection<Float>): Float? {
        if (dbs.isEmpty()) return null
        return energyToDb(dbs.sumOf { dbToEnergy(it.toDouble()) } / dbs.size).toFloat()
    }

    /**
     * 마이크 자기잡음([selfNoiseEnergy])을 에너지에서 뺀다. 측정 에너지가 자기잡음의 2배(+3dB) 이하이면
     * 실제 방 소음은 자기잡음 아래라 구분할 수 없으므로 자기잡음 값(측정 하한)을 그대로 돌려준다.
     * 경계(2배)에서 두 식이 같은 값이라 출력은 연속이고 단조 증가한다.
     */
    fun subtractSelfNoise(energy: Double, selfNoiseEnergy: Double?): Double {
        if (selfNoiseEnergy == null || selfNoiseEnergy <= 0.0) return energy
        return if (energy > 2.0 * selfNoiseEnergy) energy - selfNoiseEnergy else selfNoiseEnergy
    }
}

/**
 * 마이크 자기잡음(기기가 잴 수 있는 가장 조용한 수준) 추정기. minimum statistics 방식.
 *
 * 1초 Leq(감도 보정 전 dBFS — 사용자 보정값이 바뀌어도 그대로 쓸 수 있게)를 0.5dB 칸 히스토그램에 쌓고, 하위 [PERCENTILE] 분위값을 이 밤의 바닥으로 본다.
 * 측정값은 자기잡음보다 낮아질 수 없으므로, 여러 밤의 바닥 중 가장 낮은 값이 자기잡음에 수렴한다
 * ([merge]는 저장된 값과 오늘 밤 값 중 낮은 쪽을 고른다). 첫 밤에도 [MIN_SECONDS] 이상 쌓이면 바로 쓴다.
 */
class NoiseFloorTracker {
    private val bins = IntArray(BIN_COUNT)
    private var count = 0

    fun add(db: Double) {
        if (db.isNaN() || db <= MIN_DB) return
        val idx = ((db - MIN_DB) / BIN_WIDTH_DB).toInt().coerceIn(0, BIN_COUNT - 1)
        bins[idx]++
        count++
    }

    /** 이 밤의 바닥(dB). 표본이 [MIN_SECONDS] 보다 적으면 null. */
    fun floorDb(): Double? {
        if (count < MIN_SECONDS) return null
        val target = (count * PERCENTILE).toInt().coerceAtLeast(1)
        var acc = 0
        for (i in bins.indices) {
            acc += bins[i]
            if (acc >= target) return MIN_DB + (i + 0.5) * BIN_WIDTH_DB
        }
        return null
    }

    fun clear() {
        bins.fill(0)
        count = 0
    }

    companion object {
        const val MIN_DB = -140.0
        const val BIN_WIDTH_DB = 0.5
        const val BIN_COUNT = 280 // -140~0 dBFS
        const val PERCENTILE = 0.02
        /** 10분. 그보다 짧으면 방이 우연히 시끄러웠던 구간만 보고 바닥을 높게 잡을 수 있다. */
        const val MIN_SECONDS = 600

        /** 저장된 자기잡음과 오늘 밤 바닥 중 낮은 쪽. 둘 다 없으면 null. */
        fun merge(storedDb: Double?, tonightDb: Double?): Double? = when {
            storedDb == null -> tonightDb
            tonightDb == null -> storedDb
            else -> minOf(storedDb, tonightDb)
        }
    }
}
