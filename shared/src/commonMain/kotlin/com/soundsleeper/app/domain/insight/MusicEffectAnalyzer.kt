package com.soundsleeper.app.domain.insight

import kotlin.math.roundToInt

/**
 * "내 음원 효과 카드": 들은 음원별로 그날 밤 기록을 묶어, 어떤 소리와 함께일 때 내가 더 잘 잤는지 보여 준다.
 *
 * 다른 사용자 평점이 아니라 본인 기록이다. 한두 밤으로는 우연일 수 있어 [MIN_NIGHTS]밤 이상 들은
 * 음원만 순위에 올린다. "음악 없이 잔 밤"도 같은 기준으로 묶어 비교 기준선으로 쓴다.
 */
object MusicEffectAnalyzer {
    const val MIN_NIGHTS = 2

    /** 한 밤의 기록. [musicName]이 null 이면 음악 없이 잔 밤. */
    data class Night(
        val musicName: String?,
        val score: Int,
        val latencyMinutes: Double,
        val deepMinutes: Double,
    )

    data class Effect(
        val musicName: String?,
        val nights: Int,
        val averageScore: Int,
        val averageLatencyMinutes: Int,
        val averageDeepMinutes: Int,
    )

    data class Result(
        /** 음원별 효과(점수 높은 순). 음악 없이 잔 밤은 들어가지 않는다. */
        val tracks: List<Effect>,
        /** 음악 없이 잔 밤의 평균(비교 기준). 표본이 부족하면 null. */
        val withoutMusic: Effect?,
    ) {
        /** 기준선(음악 없는 밤, 없으면 전체 평균)보다 점수가 높았던 음원 이름 — 추천에서 앞으로 올린다. */
        fun helpfulTrackNames(): List<String> {
            val base = withoutMusic?.averageScore ?: tracks.map { it.averageScore }.average().takeIf { !it.isNaN() }?.roundToInt()
            return tracks.filter { base == null || it.averageScore > base }.mapNotNull { it.musicName }
        }
    }

    fun analyze(nights: List<Night>): Result {
        val groups = nights.filter { it.score > 0 }.groupBy { it.musicName }
        fun effect(name: String?, list: List<Night>) = Effect(
            musicName = name,
            nights = list.size,
            averageScore = list.map { it.score }.average().roundToInt(),
            averageLatencyMinutes = list.map { it.latencyMinutes }.average().roundToInt(),
            averageDeepMinutes = list.map { it.deepMinutes }.average().roundToInt(),
        )
        val tracks = groups
            .filterKeys { it != null }
            .filterValues { it.size >= MIN_NIGHTS }
            .map { (name, list) -> effect(name, list) }
            .sortedWith(compareByDescending<Effect> { it.averageScore }.thenBy { it.averageLatencyMinutes })
        val without = groups[null]?.takeIf { it.size >= MIN_NIGHTS }?.let { effect(null, it) }
        return Result(tracks, without)
    }
}
