package com.soundsleeper.app.domain.premium

import com.soundsleeper.app.domain.model.SubscriptionStatus
import kotlin.test.Test
import kotlin.test.assertEquals

/** [decideTrialReminder] — 체험 종료 2일 전 알림을 언제 걸고 언제 지우는지. */
class TrialReminderTest {

    private val day = 24L * 60 * 60 * 1000
    private val now = 1_000L * day
    private val trialEnd = now + 7 * day

    private fun status(
        isPremium: Boolean = true,
        willRenew: Boolean = true,
        expiry: Long? = trialEnd,
    ) = SubscriptionStatus(isPremium = isPremium, expiryTimeMillis = expiry, willRenew = willRenew)

    @Test
    fun `체험 중이면 종료 2일 전에 예약한다`() {
        assertEquals(
            TrialReminderDecision.Schedule(trialEnd - 2 * day),
            decideTrialReminder(now, trialEnd, status()),
        )
    }

    @Test
    fun `체험 구매 기록이 없으면 아무것도 하지 않는다`() {
        assertEquals(TrialReminderDecision.Skip, decideTrialReminder(now, null, status()))
    }

    @Test
    fun `해지했거나 구독이 없으면 지운다`() {
        assertEquals(TrialReminderDecision.Clear, decideTrialReminder(now, trialEnd, status(willRenew = false)))
        assertEquals(TrialReminderDecision.Clear, decideTrialReminder(now, trialEnd, status(isPremium = false)))
    }

    @Test
    fun `만료 시각이 체험 종료보다 한참 뒤면 유료 전환으로 보고 지운다`() {
        assertEquals(
            TrialReminderDecision.Clear,
            decideTrialReminder(now, trialEnd, status(expiry = trialEnd + 365 * day)),
        )
    }

    @Test
    fun `서버 만료 시각이 추정과 조금 달라도 서버 값을 쓴다`() {
        val serverEnd = trialEnd + 3 * 60 * 60 * 1000L
        assertEquals(
            TrialReminderDecision.Schedule(serverEnd - 2 * day),
            decideTrialReminder(now, trialEnd, status(expiry = serverEnd)),
        )
    }

    @Test
    fun `알릴 시각이 이미 지났으면 건너뛰고, 체험이 끝났으면 지운다`() {
        assertEquals(TrialReminderDecision.Skip, decideTrialReminder(trialEnd - day, trialEnd, status()))
        assertEquals(TrialReminderDecision.Clear, decideTrialReminder(trialEnd + 1, trialEnd, status()))
    }

    @Test
    fun `서버가 만료 시각을 안 주면 구매 때 기록한 추정값을 쓴다`() {
        assertEquals(
            TrialReminderDecision.Schedule(trialEnd - 2 * day),
            decideTrialReminder(now, trialEnd, status(expiry = null)),
        )
    }
}
