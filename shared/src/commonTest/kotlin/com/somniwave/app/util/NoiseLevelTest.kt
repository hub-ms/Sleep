package com.somniwave.app.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NoiseLevelTest {
    @Test
    fun `Leq 는 에너지 평균이다`() {
        // 30dB 와 40dB 의 산술평균은 35 지만 에너지 평균은 약 37.4dB 다(소음계 LAeq 정의).
        assertEquals(37.4f, NoiseLevel.leq(listOf(30f, 40f))!!, 0.05f)
        assertEquals(30f, NoiseLevel.leq(listOf(30f, 30f, 30f))!!, 1e-4f)
        assertNull(NoiseLevel.leq(emptyList()))
    }

    @Test
    fun `자기잡음 차감은 연속이고 하한은 자기잡음`() {
        val self = NoiseLevel.dbToEnergy(30.0)
        // 자기잡음 근처(+3dB 이하)는 자기잡음 값 그대로.
        assertEquals(30.0, NoiseLevel.energyToDb(NoiseLevel.subtractSelfNoise(NoiseLevel.dbToEnergy(32.0), self)), 1e-6)
        // 충분히 큰 소리는 거의 그대로(50dB - 30dB 자기잡음 → 49.96dB).
        assertEquals(49.96, NoiseLevel.energyToDb(NoiseLevel.subtractSelfNoise(NoiseLevel.dbToEnergy(50.0), self)), 0.01)
        // 자기잡음 모름 → 그대로.
        assertEquals(40.0, NoiseLevel.energyToDb(NoiseLevel.subtractSelfNoise(NoiseLevel.dbToEnergy(40.0), null)), 1e-9)
    }

    @Test
    fun `바닥 추정은 10분 미만이면 null 이고 하위 2퍼센트를 고른다`() {
        val tracker = NoiseFloorTracker()
        repeat(599) { tracker.add(-90.0) }
        assertNull(tracker.floorDb())
        tracker.clear()
        repeat(980) { tracker.add(-60.0) }
        repeat(20) { tracker.add(-95.0) }
        assertEquals(-95.0, tracker.floorDb()!!, 0.5)
        assertEquals(-95.0, NoiseFloorTracker.merge(-90.0, -95.0))
        assertEquals(-90.0, NoiseFloorTracker.merge(-90.0, null))
    }
}
