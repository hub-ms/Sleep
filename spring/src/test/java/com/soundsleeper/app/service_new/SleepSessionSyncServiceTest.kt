package com.soundsleeper.app.service_new

import com.fasterxml.jackson.databind.ObjectMapper
import com.soundsleeper.app.entity_new.SleepSessionSyncEntity
import com.soundsleeper.app.repository_new.SleepSessionSyncJpaRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.ArgumentCaptor
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.ArgumentMatchers.any

/** 세션 백업 upsert: 새 세션 저장, 더 최신만 덮어쓰기, 구버전 앱(updatedAt 없음) 호환. */
class SleepSessionSyncServiceTest {

    private val repository = mock(SleepSessionSyncJpaRepository::class.java)
    private val service = SleepSessionSyncService(repository)
    private val mapper = ObjectMapper()

    private fun body(json: String) = mapper.readTree(json)

    private fun captureSaved(): SleepSessionSyncEntity {
        val captor = ArgumentCaptor.forClass(SleepSessionSyncEntity::class.java)
        verify(repository).save(captor.capture())
        return captor.value
    }

    @Test
    fun `처음 보는 세션은 새로 저장한다`() {
        `when`(repository.findByUserIdAndSessionId(1L, "s1")).thenReturn(null)

        service.upsert(1L, body("""{"sessionId":"s1","date":"2026-11-21","updatedAt":100,"createdAt":100}"""))

        val saved = captureSaved()
        assertEquals("s1", saved.sessionId)
        assertEquals("2026-11-21", saved.dateText)
        assertEquals(100L, saved.updatedAt)
    }

    @Test
    fun `updatedAt 이 없는 구버전 앱 요청은 createdAt 을 기준으로 저장한다`() {
        `when`(repository.findByUserIdAndSessionId(1L, "old")).thenReturn(null)

        service.upsert(1L, body("""{"sessionId":"old","createdAt":555}"""))

        assertEquals(555L, captureSaved().updatedAt)
    }

    @Test
    fun `더 최신 업로드만 기존 백업을 덮어쓴다`() {
        val existing = SleepSessionSyncEntity(userId = 1L, sessionId = "s1", dateText = null, updatedAt = 200L, payloadJson = "{}")
        `when`(repository.findByUserIdAndSessionId(1L, "s1")).thenReturn(existing)

        service.upsert(1L, body("""{"sessionId":"s1","updatedAt":150}"""))
        verify(repository, never()).save(any())

        service.upsert(1L, body("""{"sessionId":"s1","updatedAt":300,"date":"2026-11-22"}"""))
        assertEquals(300L, captureSaved().updatedAt)
        assertEquals("2026-11-22", existing.dateText)
    }

    @Test
    fun `sessionId 나 시각 정보가 없으면 잘못된 요청이다`() {
        assertThrows(IllegalArgumentException::class.java) { service.upsert(1L, body("""{"updatedAt":1}""")) }
        assertThrows(IllegalArgumentException::class.java) { service.upsert(1L, body("""{"sessionId":"s"}""")) }
    }
}
