package com.somniwave.app.util

import kotlin.math.roundToInt

/**
 * "나에게 효과가 있었던 음원" — 최근 기록에서 음원별로 그날 밤 점수를 묶어, 내 평균보다 잘 잔 음원을 고른다.
 *
 * 홈 "오늘의 추천"(프리미엄)에서 판정 기반 추천보다 앞에 둔다. 남의 평점이 아니라 내 기록이므로
 * 추천이 쓸수록 나에게 맞춰진다. 한 밤은 우연일 수 있어 [MIN_NIGHTS]밤 이상 들은 음원만, 그 음원을 듣지 않은 밤도 [MIN_NIGHTS]밤 이상 있을 때,
 * 그리고 평균보다 [MIN_DELTA]점 이상 높았던 음원만 고른다.
 */
object PersonalMusicEffect {
    const val MIN_NIGHTS = 2
    const val MIN_DELTA = 3

    /** 한 밤의 기록. [musicName]이 null 이면 음악 없이 잔 밤(평균 계산에만 들어간다). */
    data class Night(val musicName: String?, val score: Int)

    /** [nights] = 이 음원을 튼 밤 수, [otherNights] = 비교에 쓴 틀지 않은 밤 수(표본 크기를 화면에 보여 준다). */
    data class Effect(
        val musicName: String,
        val nights: Int,
        val averageScore: Int,
        val deltaVsAverage: Int,
        val otherNights: Int = 0,
    ) {
        /** 비교한 밤이 이보다 적으면 "참고로만" 안내를 붙인다. */
        val isSmallSample: Boolean get() = nights + otherNights < SMALL_SAMPLE_NIGHTS
    }

    const val SMALL_SAMPLE_NIGHTS = 7

    /** 평균보다 잘 잔 음원(점수 차이가 큰 순). 점수 0(분석 실패) 밤은 뺀다. */
    fun helpfulTracks(nights: List<Night>): List<Effect> {
        val valid = nights.filter { it.score > 0 }
        if (valid.isEmpty()) return emptyList()
        return valid
            .filter { it.musicName != null }
            .groupBy { it.musicName!! }
            .filterValues { it.size >= MIN_NIGHTS }
            .mapNotNull { (name, list) ->
                // 비교 기준은 "이 음원을 듣지 않은 밤"의 평균이다. 예전에는 이 음원 밤까지 포함한 전체 평균과
                // 비교해, 자주 들은 음원일수록 차이가 작게 나와 효과가 있어도 추천에서 빠졌다.
                val others = valid.filter { it.musicName != name }
                if (others.size < MIN_NIGHTS) return@mapNotNull null
                val avg = list.map { it.score }.average()
                val baseline = others.map { it.score }.average()
                Effect(name, list.size, avg.roundToInt(), (avg - baseline).roundToInt(), otherNights = others.size)
            }
            .filter { it.deltaVsAverage >= MIN_DELTA }
            .sortedWith(compareByDescending<Effect> { it.deltaVsAverage }.thenByDescending { it.nights })
    }
}
