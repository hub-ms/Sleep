package com.soundsleeper.app.domain.streak

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/**
 * 연속 수면 측정 일수(스트릭).
 *
 * 오늘 기록이 있으면 오늘부터, 아직 오늘 밤 측정 전이라 없으면 어제부터 거슬러 올라가며
 * 하루도 빠짐없이 기록이 있는 날수를 센다. (삭제된 Progress 기능의 ProgressService.calculateStreak 와
 * 같은 알고리즘 — 아침에 리포트를 보기 전까지 스트릭이 0으로 떨어지지 않게 한다.)
 */
object SleepStreakCalculator {
    fun calculate(trackedDates: Collection<LocalDate>, today: LocalDate): Int {
        val dates = trackedDates.toHashSet()
        var cursor = today
        if (cursor !in dates) cursor = cursor.minus(DatePeriod(days = 1))
        var streak = 0
        while (cursor in dates) {
            streak++
            cursor = cursor.minus(DatePeriod(days = 1))
        }
        return streak
    }
}
