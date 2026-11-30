package com.soundsleeper.app.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NoisePlotFractionTest {

    @Test
    fun `잘린 앞 묶음이 없으면 구간 위치가 그대로 그래프 위치다`() {
        // 표본 201개(=10묶음+1), 점 11개 → 구간 중간은 그래프 중간.
        val f = ChartUtil.noisePlotFraction(0.5f, rawSampleCount = 201, leadingTrimmedBuckets = 0, plottedPointCount = 11, bucketSize = 20)
        assertEquals(0.5f, f!!, 0.01f)
    }

    @Test
    fun `앞에서 잘린 묶음만큼 왼쪽으로 당긴다`() {
        // 앞 2묶음이 잘려 점은 9개(원래 묶음 2..10). 묶음 6 위치 → 점 4 → 4/8.
        val f = ChartUtil.noisePlotFraction(0.6f, rawSampleCount = 201, leadingTrimmedBuckets = 2, plottedPointCount = 9, bucketSize = 20)
        assertEquals(0.5f, f!!, 0.01f)
    }

    @Test
    fun `잘려 나간 앞 구간이면 null`() {
        assertNull(ChartUtil.noisePlotFraction(0.0f, rawSampleCount = 201, leadingTrimmedBuckets = 3, plottedPointCount = 8, bucketSize = 20))
    }
}
