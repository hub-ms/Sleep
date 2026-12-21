package com.somniwave.app.service_new

import com.somniwave.app.config.PricingProperties
import com.somniwave.app.entity_new.UserEntity
import com.somniwave.app.repository_new.EarlyBirdDeviceJpaRepository
import com.somniwave.app.repository_new.SleepSessionSyncJpaRepository
import com.somniwave.app.repository_new.SubscriptionJpaRepository
import com.somniwave.app.repository_new.UserJpaRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.anyLong
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.transaction.support.TransactionOperations
import java.time.LocalDateTime

/** 개인정보 파기: 복구 기간이 지난 계정, 보존 기간이 지난 결제 기록, 종료된 얼리버드의 기기 해시. */
class UserDeletionSchedulerTest {

    private val userRepository = mock(UserJpaRepository::class.java)
    private val syncRepository = mock(SleepSessionSyncJpaRepository::class.java)
    private val subscriptionRepository = mock(SubscriptionJpaRepository::class.java)
    private val deviceRepository = mock(EarlyBirdDeviceJpaRepository::class.java)
    private val fixedTime = LocalDateTime.of(2026, 1, 1, 0, 0)

    private fun scheduler(earlyBirdEnabled: Boolean = true) = UserDeletionScheduler(
        userRepository,
        syncRepository,
        subscriptionRepository,
        deviceRepository,
        PricingProperties(earlyBirdEnabled = earlyBirdEnabled),
        TransactionOperations.withoutTransaction(),
    ) { fixedTime }

    private val expiredBefore = fixedTime.minusDays(WithdrawalPolicy.RETENTION_DAYS)

    @Test
    fun `만료된 사용자마다 서버 수면 백업과 계정을 지운다`() {
        val a = UserEntity(userId = 1L, nickname = "a", isDeleted = true)
        val b = UserEntity(userId = 2L, nickname = "b", isDeleted = true)
        `when`(userRepository.findAllByIsDeletedTrueAndDeletedAtBefore(expiredBefore)).thenReturn(listOf(a, b))

        val deleted = scheduler().deleteExpiredUsers()

        assertEquals(2, deleted)
        verify(syncRepository).deleteAllByUserId(1L)
        verify(syncRepository).deleteAllByUserId(2L)
        verify(userRepository).deleteById(1L)
        verify(userRepository).deleteById(2L)
    }

    @Test
    fun `대상이 없으면 아무것도 지우지 않는다`() {
        `when`(userRepository.findAllByIsDeletedTrueAndDeletedAtBefore(expiredBefore)).thenReturn(emptyList())

        scheduler().deleteExpiredUsers()

        verify(syncRepository, never()).deleteAllByUserId(anyLong())
    }

    @Test
    fun `한 명 삭제가 실패해도 다음 사람은 계속 지운다`() {
        val a = UserEntity(userId = 1L, nickname = "a", isDeleted = true)
        val b = UserEntity(userId = 2L, nickname = "b", isDeleted = true)
        `when`(userRepository.findAllByIsDeletedTrueAndDeletedAtBefore(expiredBefore)).thenReturn(listOf(a, b))
        doThrow(IllegalStateException("fk")).`when`(userRepository).deleteById(1L)

        val deleted = scheduler().deleteExpiredUsers()

        assertEquals(1, deleted)
        verify(userRepository).deleteById(2L)
    }

    @Test
    fun `결제 기록은 계정 삭제 후 5년이 지난 것만 지운다`() {
        val cutoff = fixedTime.minusYears(WithdrawalPolicy.PAYMENT_RECORD_RETENTION_YEARS)
        `when`(subscriptionRepository.deleteRecordsOfDeletedUsersBefore(cutoff)).thenReturn(3)

        assertEquals(3, scheduler().deleteExpiredPaymentRecords())
        verify(subscriptionRepository).deleteRecordsOfDeletedUsersBefore(cutoff)
    }

    @Test
    fun `얼리버드를 끝내면 기기 식별값 해시를 모두 지운다`() {
        `when`(deviceRepository.count()).thenReturn(5L)

        assertEquals(5L, scheduler(earlyBirdEnabled = false).deleteEarlyBirdDevicesIfEnded())
        verify(deviceRepository).deleteAllInBatch()
    }

    @Test
    fun `얼리버드 진행 중에는 기기 식별값 해시를 지우지 않는다`() {
        assertEquals(0L, scheduler(earlyBirdEnabled = true).deleteEarlyBirdDevicesIfEnded())
        verify(deviceRepository, never()).deleteAllInBatch()
    }

    @Test
    fun `한 단계가 실패해도 나머지 단계는 돈다`() {
        `when`(userRepository.findAllByIsDeletedTrueAndDeletedAtBefore(expiredBefore)).thenThrow(IllegalStateException("db"))
        `when`(deviceRepository.count()).thenReturn(1L)

        scheduler(earlyBirdEnabled = false).purgeAll("test")

        verify(subscriptionRepository).deleteRecordsOfDeletedUsersBefore(fixedTime.minusYears(WithdrawalPolicy.PAYMENT_RECORD_RETENTION_YEARS))
        verify(deviceRepository).deleteAllInBatch()
    }
}
