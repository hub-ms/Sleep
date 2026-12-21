package com.somniwave.app.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoiseBaselineTest {
    @Test
    fun emptyGivesNull() {
        assertNull(NoiseBaseline.estimate(emptyList()))
    }

    @Test
    fun earlyMovementSpikesDoNotRaiseBaseline() {
        // 조용한 방 32dB 에 초반 뒤척임(55dB) 4버킷이 섞인 10분.
        val buckets = List(4) { 55f } + List(16) { 32f }
        val baseline = NoiseBaseline.estimate(buckets)!!
        assertEquals(32f, baseline, 0.01f)
        // 예전 방식(처음 4버킷 평균)은 55dB 로 잡혔다.
        assertTrue(baseline < buckets.take(4).average())
    }

    @Test
    fun interpolatesBetweenSortedValues() {
        // 정렬 [30, 40, 50, 60, 70], 위치 0.2*4 = 0.8 → 30 + 0.8*10 = 38
        assertEquals(38f, NoiseBaseline.estimate(listOf(70f, 30f, 50f, 40f, 60f))!!, 0.01f)
    }

    @Test
    fun ignoresInvalidSamples() {
        assertEquals(35f, NoiseBaseline.estimate(listOf(0f, Float.NaN, 35f))!!, 0.01f)
    }
}
