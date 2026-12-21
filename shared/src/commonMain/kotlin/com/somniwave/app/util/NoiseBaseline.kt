package com.somniwave.app.util

/**
 * 한 밤의 배경소음 기준선(dB) 추정.
 *
 * 예전에는 측정 시작 후 2분(30초 버킷 4개)의 **평균**을 썼다. 그 2분은 사용자가 폰을 내려놓고 뒤척이는
 * 시간이라 평균이 실제 배경보다 높게 잡혔고, "기준선 + 10dB" 위험 임계값도 같이 올라가 진짜 소음을 놓쳤다.
 * 이제 처음 10분(버킷 20개)의 **하위 20% 분위수**를 쓴다. 조용한 순간들이 기준이 되어 일시적인 동작 소음에 끌려가지 않는다.
 */
object NoiseBaseline {
    /** 기준선 추정에 쓰는 초반 버킷 수(30초 × 20 = 10분). */
    const val CALIBRATION_BUCKETS = 20

    /** 기준선으로 쓰는 분위수(0~1). */
    const val PERCENTILE = 0.2

    /** 버킷 평균 dB 목록으로 기준선을 낸다. 비어 있으면 null. */
    fun estimate(bucketAvgDb: List<Float>): Float? {
        val values = bucketAvgDb.filter { it.isFinite() && it > 0f }.sorted()
        if (values.isEmpty()) return null
        val pos = PERCENTILE * (values.size - 1)
        val lo = pos.toInt()
        val hi = minOf(lo + 1, values.size - 1)
        val frac = (pos - lo).toFloat()
        return values[lo] + (values[hi] - values[lo]) * frac
    }
}
