package com.somniwave.app.ui.paywall

import com.somniwave.app.util.BillingPeriod
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/**
 * 페이월 "구독은 이렇게 진행돼요" 타임라인에 찍을 실제 날짜.
 *
 * @property trialEnd 무료체험이 끝나고 첫 결제가 되는 날. 체험이 없으면 null.
 * @property nextRenewal 첫 결제 이후 다음 자동갱신 날. 무료체험이 있으면 체험 종료일에 결제한 뒤의 갱신일.
 */
data class SubscriptionSchedule(
    val today: LocalDate,
    val trialDays: Int?,
    val trialEnd: LocalDate?,
    val nextRenewal: LocalDate?,
) {
    companion object {
        /**
         * [today] 기준으로 날짜를 계산한다. 체험 기간·결제 주기는 Play 오퍼의 ISO-8601 값을
         * 그대로 쓰고(달력 기준 덧셈), 해석할 수 없으면 그 날짜는 비운다.
         */
        fun compute(today: LocalDate, freeTrialIso: String?, billingPeriodIso: String): SubscriptionSchedule {
            val trial = BillingPeriod.parse(freeTrialIso)?.toDatePeriod()
            val trialEnd = trial?.let { today.plus(it) }?.takeIf { it > today }
            val trialDays = trialEnd?.let { (it.toEpochDays() - today.toEpochDays()).toInt() }
            val billingPeriod = BillingPeriod.parse(billingPeriodIso)?.toDatePeriod()
            val firstChargeDate = trialEnd ?: today
            val nextRenewal = billingPeriod?.let { firstChargeDate.plus(it) }
            return SubscriptionSchedule(today, trialDays, trialEnd, nextRenewal)
        }

        private fun BillingPeriod.Parsed.toDatePeriod() =
            DatePeriod(years = years, months = months, days = weeks * 7 + days)
    }
}
