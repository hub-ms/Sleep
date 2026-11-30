package com.soundsleeper.app.domain.insight

import kotlinx.datetime.LocalTime
import kotlin.math.roundToInt

/**
 * "수면 빚 + 취침 코칭".
 *
 * 최근 [WINDOW_DAYS]일 중 측정한 밤마다 목표 수면 시간과의 차이를 더한다. 더 잔 날은 빚을 갚은 것으로
 * 치고, 합이 음수면 빚 0으로 본다. 측정하지 않은 밤은 모르는 값이라 넣지 않는다(빚을 부풀리지 않는다).
 *
 * 취침 권장 시각 = 기상 시각 − (목표 수면 + 평소 잠들기까지 걸린 시간 + 오늘 갚을 빚).
 * 하룻밤에 갚는 빚은 [MAX_PAYBACK_MINUTES]분까지로 제한한다 — 한 번에 몰아 자는 것보다
 * 며칠에 나눠 일찍 자는 편이 생활 리듬을 덜 흔든다.
 */
object SleepDebtCalculator {
    const val WINDOW_DAYS = 7
    const val DEFAULT_TARGET_MINUTES = 450
    const val MAX_PAYBACK_MINUTES = 30
    private const val ROUND_TO_MINUTES = 5

    /** 한 밤의 기록(측정한 밤만). */
    data class Night(val sleepMinutes: Double, val latencyMinutes: Double)

    data class Debt(
        val debtMinutes: Int,
        val trackedNights: Int,
        val targetMinutes: Int,
        val averageSleepMinutes: Int?,
        val averageLatencyMinutes: Int,
    )

    fun calculate(nights: List<Night>, targetMinutes: Int = DEFAULT_TARGET_MINUTES): Debt {
        val valid = nights.filter { it.sleepMinutes > 0 }
        val balance = valid.sumOf { targetMinutes - it.sleepMinutes }
        return Debt(
            debtMinutes = balance.coerceAtLeast(0.0).roundToInt(),
            trackedNights = valid.size,
            targetMinutes = targetMinutes,
            averageSleepMinutes = valid.takeIf { it.isNotEmpty() }?.map { it.sleepMinutes }?.average()?.roundToInt(),
            averageLatencyMinutes = valid.takeIf { it.isNotEmpty() }?.map { it.latencyMinutes }?.average()?.roundToInt() ?: 15,
        )
    }

    /** 오늘 밤 갚을 빚(분). */
    fun tonightPayback(debt: Debt): Int = minOf(debt.debtMinutes, MAX_PAYBACK_MINUTES)

    /** [wake] 시각에 일어나려면 몇 시에 누워야 하는지(5분 단위로 반올림, 자정을 넘어 거꾸로 계산). */
    fun recommendedBedtime(wake: LocalTime, debt: Debt): LocalTime {
        val needed = debt.targetMinutes + debt.averageLatencyMinutes + tonightPayback(debt)
        val wakeMinutes = wake.hour * 60 + wake.minute
        val raw = ((wakeMinutes - needed) % DAY_MINUTES + DAY_MINUTES) % DAY_MINUTES
        val rounded = ((raw + ROUND_TO_MINUTES / 2) / ROUND_TO_MINUTES * ROUND_TO_MINUTES) % DAY_MINUTES
        return LocalTime(rounded / 60, rounded % 60)
    }

    /** 온보딩 설문의 목표 수면 시간 답 → 분. 답이 없으면 기본값(7시간 30분). */
    fun targetMinutesFromSurvey(answer: String?): Int = when (answer) {
        "under_6h" -> 360
        "6_7h" -> 390
        "7_8h" -> 450
        "over_8h" -> 480
        else -> DEFAULT_TARGET_MINUTES
    }

    private const val DAY_MINUTES = 24 * 60
}
