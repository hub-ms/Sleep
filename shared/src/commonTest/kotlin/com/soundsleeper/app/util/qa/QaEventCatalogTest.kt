package com.soundsleeper.app.util.qa

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class QaEventCatalogTest {

    private val covered: Set<String> =
        QaEvent.entries.flatMap { it.scenarioIds.toList() }.toSet() + QaEvent.EXTERNAL_ONLY.keys

    @Test
    fun scenarioIdListHas328UniqueIds() {
        assertEquals(328, QA_SCENARIO_IDS.size)
        assertEquals(328, QA_SCENARIO_IDS.toSet().size)
    }

    @Test
    fun everyScenarioIsCoveredByAnEventOrMarkedExternal() {
        val missing = QA_SCENARIO_IDS.filterNot { it in covered }
        assertTrue(missing.isEmpty(), "로그 이벤트가 없는 시나리오: $missing")
    }

    @Test
    fun catalogHasNoUnknownScenarioIds() {
        val unknown = covered - QA_SCENARIO_IDS.toSet()
        assertTrue(unknown.isEmpty(), "엑셀에 없는 시나리오 ID(오타?): $unknown")
    }

    @Test
    fun noEventIsEmptyAndNoIdRepeatsWithinAnEvent() {
        QaEvent.entries.forEach { event ->
            assertTrue(event.scenarioIds.isNotEmpty(), "${event.name} 에 시나리오가 없음")
            assertEquals(event.scenarioIds.size, event.scenarioIds.toSet().size, "${event.name} 에 중복 ID")
        }
    }
}
