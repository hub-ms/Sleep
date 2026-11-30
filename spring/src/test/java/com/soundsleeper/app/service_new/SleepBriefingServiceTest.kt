package com.soundsleeper.app.service_new

import com.soundsleeper.app.entity_new.SleepSessionSyncEntity
import com.soundsleeper.app.repository_new.SleepSessionSyncJpaRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

/** 위젯 브리핑 문장 규칙과, 백업 JSON 에서 값을 읽어 오는 경로를 검증한다. */
class SleepBriefingServiceTest {

    private val repository = mock(SleepSessionSyncJpaRepository::class.java)
    private val service = SleepBriefingService(repository)

    private fun input(minutes: Double, efficiency: Int, wakes: Int = 0, noise: Double? = null) =
        SleepBriefingService.BriefingInput("2026-11-21", minutes, efficiency, wakes, noise)

    @Test
    fun `효율 85 이상이면 안정적인 밤으로 요약하고 시간을 시분으로 쓴다`() {
        val result = service.buildBriefing(input(minutes = 432.4, efficiency = 90))

        assertEquals("7시간 12분 잤고 수면 효율은 90%예요. 깊고 안정적인 밤이었어요.", result.briefingText)
        assertEquals("2026-11-21", result.sessionDate)
    }

    @Test
    fun `효율 구간별로 다른 평가를 붙이고 3번 이상 깼으면 횟수를 덧붙인다`() {
        assertTrue(service.buildBriefing(input(400.0, 75)).briefingText.endsWith("무난한 밤이었어요."))
        val restless = service.buildBriefing(input(300.0, 60, wakes = 4)).briefingText
        assertTrue(restless.contains("뒤척임이 많았던 밤이에요"))
        assertTrue(restless.endsWith("밤사이 4번 깼어요."))
    }

    @Test
    fun `평균 소음을 구간별로 요약하고 소음 정보가 없으면 비운다`() {
        assertEquals("평균 소음 30dB로 조용한 환경이었어요.", service.buildBriefing(input(400.0, 90, noise = 30.2)).environmentNoiseSummary)
        assertEquals("평균 소음 42dB로 보통 수준이었어요.", service.buildBriefing(input(400.0, 90, noise = 42.0)).environmentNoiseSummary)
        assertTrue(service.buildBriefing(input(400.0, 90, noise = 55.0)).environmentNoiseSummary.contains("시끄러운 편"))
        assertEquals("", service.buildBriefing(input(400.0, 90, noise = null)).environmentNoiseSummary)
    }

    @Test
    fun `잠든 시간이 0이면 첫 측정 안내를 돌려준다`() {
        assertEquals(SleepBriefingService.NO_SESSION_TEXT, service.buildBriefing(input(0.0, 0)).briefingText)
    }

    @Test
    fun `가장 최근 백업의 JSON 에서 단계별 시간을 합쳐 브리핑을 만든다`() {
        val payload = """
            {"sessionId":"s1","date":"2026-11-21","lightSleepMinutes":200.0,"deepSleepMinutes":60.0,
             "remSleepMinutes":40.0,"sleepEfficiency":88,"wakeCount":1,"avgNoiseDb":31.0}
        """.trimIndent()
        `when`(repository.findFirstByUserIdOrderByUpdatedAtDesc(7L)).thenReturn(
            SleepSessionSyncEntity(userId = 7L, sessionId = "s1", dateText = "2026-11-21", updatedAt = 1L, payloadJson = payload)
        )

        val result = service.latestBriefing(7L)

        assertEquals("5시간 0분 잤고 수면 효율은 88%예요. 깊고 안정적인 밤이었어요.", result.briefingText)
        assertEquals("평균 소음 31dB로 조용한 환경이었어요.", result.environmentNoiseSummary)
    }

    @Test
    fun `백업이 없거나 JSON 이 깨졌으면 첫 측정 안내`() {
        `when`(repository.findFirstByUserIdOrderByUpdatedAtDesc(1L)).thenReturn(null)
        assertEquals(SleepBriefingService.NO_SESSION_TEXT, service.latestBriefing(1L).briefingText)

        `when`(repository.findFirstByUserIdOrderByUpdatedAtDesc(2L)).thenReturn(
            SleepSessionSyncEntity(userId = 2L, sessionId = "x", dateText = null, updatedAt = 1L, payloadJson = "{broken")
        )
        assertEquals(SleepBriefingService.NO_SESSION_TEXT, service.latestBriefing(2L).briefingText)
    }
}
