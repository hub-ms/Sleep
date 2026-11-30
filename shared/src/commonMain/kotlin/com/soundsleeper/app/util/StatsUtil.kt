package com.soundsleeper.app.util

import kotlin.math.pow
import kotlin.math.sqrt

/** 센서 표본의 요약 통계 계산. */
object StatsUtil {
    /** 평균·표준편차·최대·최소·마지막 값·개수를 계산한다. 비어 있으면 모두 0. */
    fun computeStats(values: List<Float>): RollingStats {
        if (values.isEmpty()) return RollingStats()
        val count= values.size
        val avg = values.average().toFloat()
        val variance = if (count > 1) {
            values.sumOf { ((it - avg).pow(2)).toDouble() }.toFloat() / (count - 1)
        } else 0f
        val std = sqrt(variance)
        return RollingStats(
            avg,
            std,
            values.max(),
            values.min(),
            values.last(),
            count
        )
    }
    /** 최근 표본 창의 요약 통계. */
    data class RollingStats(
        val avg: Float = 0f,
        val std: Float = 0f,
        val max: Float = 0f,
        val min: Float = 0f,
        val last: Float = 0f,
        val count: Int = 0
    )
}