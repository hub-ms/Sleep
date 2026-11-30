package com.soundsleeper.app.data.sleep

import com.soundsleeper.app.enum_.PredictionStageType
import com.soundsleeper.app.testing.TestModels.analysis
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PredictionHistoryManagerTest {

    @Test
    fun `getAll은 넣은 순서와 상관없이 시각순으로 돌려준다`() = runTest {
        val manager = PredictionHistoryManager()
        manager.add(analysis(3_000L, PredictionStageType.REM))
        manager.add(analysis(1_000L, PredictionStageType.AWAKE))
        manager.add(analysis(2_000L, PredictionStageType.N2))

        assertEquals(listOf(1_000L, 2_000L, 3_000L), manager.getAll().map { it.timestamp })
    }

    @Test
    fun `clear 후에는 이전 세션 예측이 남지 않는다`() = runTest {
        val manager = PredictionHistoryManager()
        manager.add(analysis(1_000L, PredictionStageType.N1))

        manager.clear()

        assertTrue(manager.getAll().isEmpty())
    }
}
