package com.soundsleeper.app.service_new

import com.soundsleeper.app.entity_new.UserEntity
import com.soundsleeper.app.repository_new.SleepSessionSyncJpaRepository
import com.soundsleeper.app.repository_new.UserJpaRepository
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.ArgumentMatchers.anyLong
import java.time.LocalDateTime

/** 탈퇴 유예가 끝난 사용자의 영구 삭제: 수면 백업을 먼저 지우고 계정을 지운다. */
class UserDeletionSchedulerTest {

    private val userRepository = mock(UserJpaRepository::class.java)
    private val syncRepository = mock(SleepSessionSyncJpaRepository::class.java)
    private val fixedTime = LocalDateTime.of(2026, 1, 1, 0, 0)
    private val scheduler = UserDeletionScheduler(userRepository, syncRepository) { fixedTime }

    @Test
    fun `만료된 사용자마다 서버 수면 백업과 계정을 지운다`() {
        val a = UserEntity(userId = 1L, nickname = "a", isDeleted = true)
        val b = UserEntity(userId = 2L, nickname = "b", isDeleted = true)
        `when`(userRepository.findAllByIsDeletedTrueAndDeletedAtBefore(fixedTime.minusDays(WithdrawalPolicy.RETENTION_DAYS))).thenReturn(listOf(a, b))

        scheduler.deleteExpiredUsers()

        verify(syncRepository).deleteAllByUserId(1L)
        verify(syncRepository).deleteAllByUserId(2L)
        verify(userRepository).delete(a)
        verify(userRepository).delete(b)
    }

    @Test
    fun `대상이 없으면 아무것도 지우지 않는다`() {
        `when`(userRepository.findAllByIsDeletedTrueAndDeletedAtBefore(fixedTime.minusDays(WithdrawalPolicy.RETENTION_DAYS))).thenReturn(emptyList())

        scheduler.deleteExpiredUsers()

        verify(syncRepository, never()).deleteAllByUserId(anyLong())
    }
}
