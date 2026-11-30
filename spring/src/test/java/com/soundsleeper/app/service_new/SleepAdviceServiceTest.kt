package com.soundsleeper.app.service_new

import com.soundsleeper.app.dto_new.request.SleepAdviceRequest
import com.soundsleeper.app.dto_new.request.SleepFindingDto
import com.soundsleeper.app.service_new.ai.AiAdviceClient
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.anyBoolean
import org.mockito.ArgumentMatchers.anyList
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mock
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.data.redis.core.ValueOperations

class SleepAdviceServiceTest {

    private val aiAdviceClient = mock(AiAdviceClient::class.java)
    private val redisTemplate = mock(StringRedisTemplate::class.java)
    private val valueOperations = mock(ValueOperations::class.java) as ValueOperations<String, String>

    private lateinit var sleepAdviceService: SleepAdviceService

    @BeforeEach
    fun setUp() {
        `when`(redisTemplate.opsForValue()).thenReturn(valueOperations)
        sleepAdviceService = SleepAdviceService(aiAdviceClient, redisTemplate)
    }

    @Test
    fun testGenerateCacheHit() {
        val request = SleepAdviceRequest(
            sessionId = "session-1",
            findings = listOf(SleepFindingDto("LATE_WAKE", "HIGH", 8.0, 7.0, 7.5, 10)),
            dayOfWeek = "MONDAY"
        )
        `when`(valueOperations.get(anyString())).thenReturn("Cached advice content")

        val response = sleepAdviceService.generate(request, isPremium = false)
        assertNotNull(response)
        assertEquals("Cached advice content", response.adviceText)
        assertEquals("CACHE", response.source)
    }

    @Test
    fun testGenerateCacheMissCallsAiClient() {
        val request = SleepAdviceRequest(
            sessionId = "session-2",
            findings = listOf(SleepFindingDto("LATE_WAKE", "HIGH", 8.0, 7.0, 7.5, 10)),
            dayOfWeek = "TUESDAY"
        )
        `when`(valueOperations.get(anyString())).thenReturn(null)
        `when`(aiAdviceClient.generate(anyList(), anyString(), anyBoolean(), org.mockito.Mockito.any())).thenReturn("Newly generated advice")

        val response = sleepAdviceService.generate(request, isPremium = true)
        assertNotNull(response)
        assertEquals("Newly generated advice", response.adviceText)
        assertEquals("LLM", response.source)
    }

    @Test
    fun testGenerateThrowsExceptionOnEmptyFindings() {
        val request = SleepAdviceRequest(
            sessionId = "session-3",
            findings = emptyList(),
            dayOfWeek = "WEDNESDAY"
        )
        assertThrows(IllegalArgumentException::class.java) {
            sleepAdviceService.generate(request)
        }
    }
}
