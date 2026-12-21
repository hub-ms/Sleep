package com.somniwave.app.service_new

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

class WithdrawalPolicyTest {
    private val withdrawnAt = LocalDateTime.of(2026, 12, 1, 12, 0)
    private val rejoinAt = withdrawnAt.plusDays(30)

    @Test
    fun `new account cannot restore before 30-day retention ends`() {
        assertFalse(
            WithdrawalPolicy.canRestoreSubscriptionToNewAccount(
                withdrawnAt, rejoinAt.plusDays(10), rejoinAt.minusSeconds(1),
            )
        )
    }

    @Test
    fun `subscription must expire strictly later than 30 days after withdrawal`() {
        assertFalse(
            WithdrawalPolicy.canRestoreSubscriptionToNewAccount(
                withdrawnAt, rejoinAt, rejoinAt,
            )
        )
    }

    @Test
    fun `eligible unexpired subscription can be restored after 30 days`() {
        assertTrue(
            WithdrawalPolicy.canRestoreSubscriptionToNewAccount(
                withdrawnAt, rejoinAt.plusDays(1), rejoinAt,
            )
        )
    }
}
