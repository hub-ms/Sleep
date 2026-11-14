package com.soundsleeper.app.util

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

class SignalProcessorTest {

    private fun assertNear(expected: Float, actual: Float, tolerance: Float = 1e-4f) {
        assertTrue(
            abs(expected - actual) <= tolerance,
            "expected=$expected actual=$actual"
        )
    }

    @Test
    fun `가속도가 정확히 중력이고 자이로가 0이면 움직임 에너지는 0`() {
        val energy = SignalProcessor.calculateMovementEnergy(
            accel = floatArrayOf(0f, 0f, 9.81f),
            gyro = floatArrayOf(0f, 0f, 0f),
        )
        assertNear(0f, energy)
    }

    @Test
    fun `가속도가 중력에서 벗어난 만큼만 움직임으로 본다`() {
        // |accel| = 5, 9.81에서 벗어난 만큼 = |5 - 9.81| = 4.81
        val energy = SignalProcessor.calculateMovementEnergy(
            accel = floatArrayOf(3f, 4f, 0f),
            gyro = floatArrayOf(0f, 0f, 0f),
        )
        assertNear(4.81f, energy)
    }

    @Test
    fun `자이로 크기는 2배로 가중된다`() {
        // gyro magnitude = 5, 가속도는 중력과 같아 0 → 전체는 5 * 2
        val energy = SignalProcessor.calculateMovementEnergy(
            accel = floatArrayOf(0f, 0f, 9.81f),
            gyro = floatArrayOf(3f, 4f, 0f),
        )
        assertNear(10f, energy)
    }
}
