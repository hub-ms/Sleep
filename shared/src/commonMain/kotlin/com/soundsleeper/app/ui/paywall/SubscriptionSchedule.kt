package com.soundsleeper.app.ui.paywall

import com.soundsleeper.app.util.BillingPeriod
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/**
 * 페이월 "구독은 이렇게 진행돼요" 타임라인에 찍을 실제 날짜.
 *
 * @property trialEnd 무료체험이 끝나고 첫 결제가 되는 날. 체험이 없으면 null.
 * @property reminder 체험 종료 알림을 보내는 날(종료 [TRIAL_REMINDER_LEAD_DAYS]일 전). 체험이 그보다 짧으면 null.
 * @property nextRenewal 체험 없이 오늘 결제한 뒤 다음 자동갱신 날. 체험이 있으면 null.
 */
data class SubscriptionSchedule(
    val today: LocalDate,
    val trialDays: Int?,
    val trialEnd: LocalDate?,
    val reminder: LocalDate?,
    val nextRenewal: LocalDate?,
) {
    companion object {
        /** 체험 종료 며칠 전에 알림을 보내는지(서버 체험 종료 알림과 같은 값). */
        const val TRIAL_REMINDER_LEAD_DAYS = 2

        /**
         * [today] 기준으로 날짜를 계산한다. 체험 기간·결제 주기는 Play 오퍼의 ISO-8601 값을
         * 그대로 쓰고(달력 기준 덧셈), 해석할 수 없으면 그 날짜는 비운다.
         */
        fun compute(today: LocalDate, freeTrialIso: String?, billingPeriodIso: String): SubscriptionSchedule {
            val trial = BillingPeriod.parse(freeTrialIso)?.toDatePeriod()
            val trialEnd = trial?.let { today.plus(it) }?.takeIf { it > today }
            val trialDays = trialEnd?.let { (it.toEpochDays() - today.toEpochDays()).toInt() }
            val reminder = if (trialEnd != null && trialDays != null && trialDays > TRIAL_REMINDER_LEAD_DAYS) {
                today.plus(DatePeriod(days = trialDays - TRIAL_REMINDER_LEAD_DAYS))
            } else {
                null
            }
            val nextRenewal = if (trialEnd == null) {
                BillingPeriod.parse(billingPeriodIso)?.toDatePeriod()?.let { today.plus(it) }
            } else {
                null
            }
            return SubscriptionSchedule(today, trialDays, trialEnd, reminder, nextRenewal)
        }

        private fun BillingPeriod.Parsed.toDatePeriod() =
            DatePeriod(years = years, months = months, days = weeks * 7 + days)
    }
}
