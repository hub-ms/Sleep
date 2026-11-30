package com.soundsleeper.app.ui.paywall

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SubscriptionScheduleTest {
    private val today = LocalDate(2026, 11, 29)

    @Test
    fun `7일 체험이면 5일 뒤 알림, 7일 뒤 종료`() {
        val s = SubscriptionSchedule.compute(today, freeTrialIso = "P7D", billingPeriodIso = "P1Y")
        assertEquals(7, s.trialDays)
        assertEquals(LocalDate(2026, 12, 4), s.reminder)
        assertEquals(LocalDate(2026, 12, 6), s.trialEnd)
        assertNull(s.nextRenewal)
    }

    @Test
    fun `체험이 없으면 오늘 결제하고 한 주기 뒤 갱신`() {
        val s = SubscriptionSchedule.compute(today, freeTrialIso = null, billingPeriodIso = "P1M")
        assertNull(s.trialEnd)
        assertNull(s.reminder)
        assertEquals(LocalDate(2026, 12, 29), s.nextRenewal)
    }

    @Test
    fun `체험이 알림 리드타임보다 짧으면 알림 날짜가 없다`() {
        val s = SubscriptionSchedule.compute(today, freeTrialIso = "P2D", billingPeriodIso = "P1Y")
        assertEquals(LocalDate(2026, 12, 1), s.trialEnd)
        assertNull(s.reminder)
    }
}
