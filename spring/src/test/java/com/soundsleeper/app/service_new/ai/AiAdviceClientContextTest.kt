package com.soundsleeper.app.service_new.ai

import com.soundsleeper.app.dto_new.request.SleepAdviceContextDto
import com.soundsleeper.app.dto_new.request.WakeEventDto
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AiAdviceClientContextTest {

    private val client = AiAdviceClient("", "m", "u", "", "pm", "pu")

    @Test
    fun `맥락을 사용자가 고른 문장의 뜻으로 옮기고 모르는 key 는 버린다`() {
        val lines = client.describeContext(
            SleepAdviceContextDto(
                sleepScore = 72,
                totalSleepMinutes = 395,
                sleepGoalKey = "7_8h",
                concerns = listOf("noise_sensitive", "unknown_key"),
                desiredChange = "faster_sleep_onset",
                wakeEvents = listOf(WakeEventDto("03:10", 5, noiseCaused = true, noiseDb = 52)),
            )
        )
        assertEquals("- 이번 밤 수면 점수 72점, 실제로 잔 시간 6시간 35분.", lines[0])
        assertTrue(lines.any { it == "- 사용자가 말한 목표 수면 시간: 7~8시간." })
        assertTrue(lines.any { it == "- 사용자가 직접 말한 고민: 작은 소리에도 쉽게 깸." })
        assertTrue(lines.any { it == "- 사용자가 가장 바라는 변화: 눕자마자 빨리 잠들기." })
        assertTrue(lines.any { it == "- 잠든 뒤 깬 순간: 03:10(5분, 깨기 직전 52dB 소음)." })
    }

    @Test
    fun `빈 맥락이면 문장이 없다`() {
        assertTrue(client.describeContext(SleepAdviceContextDto()).isEmpty())
    }
}
