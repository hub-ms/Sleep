package com.somniwave.app.util

import com.somniwave.app.util.SleepSessionUtil.sleepScore
import com.somniwave.app.util.SleepSessionUtil.longestPerDay
import com.somniwave.app.domain.model.SleepSession
import kotlin.math.roundToInt

/**
 * 오늘 밤을 최근 며칠(최소 [MIN_NIGHTS]박) 평균과 비교한 점수·깬 횟수 차이. 조언 카드 맨 앞 한 문장에 쓴다.
 * 점수는 리포트와 같은 기준([SleepSessionUtil.sleepScore])이다.
 */
data class RecentNightsSummary(val nights: Int, val scoreDelta: Int, val wakeDelta: Int) {
    companion object {
        const val MIN_NIGHTS = 3

        /** 비교할 밤이 [MIN_NIGHTS] 보다 적거나 오늘 점수가 없으면 null. */
        fun from(todayScore: Int, todayWakeCount: Int, recent: List<SleepSession>): RecentNightsSummary? {
            val valid = recent.longestPerDay().filter { it.sleepScore > 0 }
            if (valid.size < MIN_NIGHTS || todayScore <= 0) return null
            val avgScore = valid.map { it.sleepScore }.average()
            val avgWake = valid.map { it.wakeCount }.average()
            return RecentNightsSummary(
                nights = valid.size,
                scoreDelta = (todayScore - avgScore).roundToInt(),
                wakeDelta = (todayWakeCount - avgWake).roundToInt(),
            )
        }
    }
}
