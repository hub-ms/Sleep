package com.soundsleeper.app.service_new

import com.soundsleeper.app.repository_new.SleepSessionSyncJpaRepository
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`

/** [SleepService]가 삭제를 동기화 테이블에, 그리고 요청한 사용자 범위로만 위임하는지 검증한다. */
class SleepServiceTest {

    private val syncRepository = mock(SleepSessionSyncJpaRepository::class.java)
    private val sleepService = SleepService(syncRepository)

    @Test
    fun `단건 삭제는 사용자 ID와 세션 ID를 함께 조건으로 건다`() {
        `when`(syncRepository.deleteByUserIdAndSessionId(7L, "s-1")).thenReturn(1)

        assertTrue(sleepService.delete(7L, "s-1"))
        verify(syncRepository).deleteByUserIdAndSessionId(7L, "s-1")
    }

    @Test
    fun `서버에 없는 세션 삭제는 예외 없이 false를 돌려준다`() {
        `when`(syncRepository.deleteByUserIdAndSessionId(7L, "missing")).thenReturn(0)

        assertFalse(sleepService.delete(7L, "missing"))
    }

    @Test
    fun `데이터 초기화는 해당 사용자의 백업 전체를 지운다`() {
        sleepService.deleteAllForUser(7L)

        verify(syncRepository).deleteAllByUserId(7L)
    }
}
