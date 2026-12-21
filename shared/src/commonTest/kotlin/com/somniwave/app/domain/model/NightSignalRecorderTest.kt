package com.somniwave.app.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals

class NightSignalRecorderTest {

    @Test
    fun `30초 에포크 두 개를 1분 평균 하나로 묶는다`() {
        val recorder = NightSignalRecorder()
        recorder.add(0L, activity = 0.01f, lux = 2f)
        recorder.add(30_000L, activity = 0.03f, lux = 4f)
        recorder.add(60_000L, activity = 0.05f, lux = null)

        val samples = recorder.snapshot()
        assertEquals(2, samples.size)
        assertEquals(60_000L, samples[0].t)
        assertEquals(0.02f, samples[0].activity!!, 1e-6f)
        assertEquals(3f, samples[0].lux!!, 1e-6f)
        assertEquals(0.05f, samples[1].activity!!, 1e-6f)
        assertEquals(null, samples[1].lux)
    }

    @Test
    fun `신호가 끊긴 구간은 비워 둔다`() {
        val recorder = NightSignalRecorder()
        recorder.add(0L, activity = 0.01f, lux = null)
        recorder.add(5 * 60_000L, activity = 0.02f, lux = null)
        assertEquals(listOf(60_000L, 360_000L), recorder.snapshot().map { it.t })
    }

    @Test
    fun `몇 분 일찍 깨웠는지는 반올림하고 음수가 되지 않는다`() {
        assertEquals(12, SmartWakeResult(firedAtMillis = 0L, targetMillis = 12 * 60_000L + 20_000L).minutesEarly)
        assertEquals(0, SmartWakeResult(firedAtMillis = 60_000L, targetMillis = 0L, fallback = true).minutesEarly)
    }
}
