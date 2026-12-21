package com.somniwave.app.util

import com.somniwave.app.util.SleepAdviceAnalyzer.FindingCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AdviceVariantsTest {

    @Test
    fun everyFindingHasFourDistinctVariants() {
        // YESTERDAY_COMPARISON 은 지표·방향별 문장(8종)을 localizedComparisonText 가 고르고 수치가 밤마다 달라 변형을 두지 않는다.
        FindingCode.entries.filterNot { it == FindingCode.YESTERDAY_COMPARISON }.forEach { code ->
            val list = SleepAdviceAnalyzer.adviceVariants(code)
            // LATENCY_WORSENING_TREND 은 없는 기능(호흡 가이드)을 안내하던 문구를 빼서 3개다.
            val expected = if (code == FindingCode.LATENCY_WORSENING_TREND) 3 else 4
            assertEquals(expected, list.size, "$code")
            assertEquals(expected, list.toSet().size, "$code 문구가 겹친다")
        }
    }

    @Test
    fun consecutiveNightsCycleThroughAllVariants() {
        FindingCode.entries.forEach { code ->
            val picked = (20_000 until 20_004).map { SleepAdviceAnalyzer.adviceVariantIndex(code, it, 4) }.toSet()
            assertEquals(setOf(0, 1, 2, 3), picked, "$code")
        }
    }

    @Test
    fun sameNightAlwaysPicksSameVariant() {
        val a = SleepAdviceAnalyzer.adviceVariantIndex(FindingCode.LONG_SLEEP_LATENCY, 20_431, 4)
        val b = SleepAdviceAnalyzer.adviceVariantIndex(FindingCode.LONG_SLEEP_LATENCY, 20_431, 4)
        assertEquals(a, b)
    }

    @Test
    fun negativeSeedStaysInRange() {
        FindingCode.entries.forEach { code ->
            val i = SleepAdviceAnalyzer.adviceVariantIndex(code, -7, 4)
            assertTrue(i in 0..3)
        }
    }

    @Test
    fun skippedNightsNeverRepeatPreviousRecordedVariant() {
        // 4일 간격으로 기록하면 날짜만으로는 같은 문구가 나온다. 직전 기록 밤과는 늘 달라야 한다.
        FindingCode.entries.forEach { code ->
            val prev = 20_000
            val prevIndex = SleepAdviceAnalyzer.adviceVariantIndex(code, prev, 4)
            listOf(1, 2, 3, 4, 8).forEach { gap ->
                val i = SleepAdviceAnalyzer.adviceVariantIndex(code, prev + gap, 4, previousSeed = prev)
                assertTrue(i != prevIndex, "$code gap=$gap")
                assertTrue(i in 0..3)
            }
        }
    }

    @Test
    fun noPreviousNightKeepsDateBasedVariant() {
        val code = FindingCode.LONG_SLEEP_LATENCY
        assertEquals(
            SleepAdviceAnalyzer.adviceVariantIndex(code, 20_431, 4),
            SleepAdviceAnalyzer.adviceVariantIndex(code, 20_431, 4, previousSeed = null),
        )
    }
}
