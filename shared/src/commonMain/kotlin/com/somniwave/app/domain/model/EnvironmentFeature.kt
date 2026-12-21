package com.somniwave.app.domain.model

import kotlinx.serialization.Serializable

/** 측정 중 30초마다 모으는 환경 정보(소음 스냅샷, 통계, 위험 표시). */
@Serializable
data class EnvironmentFeature(
    val timestamp: Long,
    val snapshot: Snapshot,
    val stats: Statistics,
    val flag: Flag
) {
    /**
     * 그 30초 구간의 소음(dB). 세션에 저장되는 환경 기록의 단위다.
     * - [noise]: 구간 LAeq(에너지 평균). 그래프·평균 소음에 쓴다
     * - [peak]: 구간 안 1초 Leq 최댓값. 깬 원인의 소음 스파이크 판정에 쓴다(예전 기록은 null → [noise])
     */
    @Serializable
    data class Snapshot(
        val noise: Float,
        val peak: Float? = null,
    )

    // 2. 가공된 통계 데이터 (기존 Stats 객체들 모음)
    @Serializable
    data class Statistics(
        val noise: Stats,
    )

    // 3. 임계치 및 이상치 통과 여부 상태 플래그
    @Serializable
    data class Flag(
        val isNoiseDanger: Boolean,
    )
}