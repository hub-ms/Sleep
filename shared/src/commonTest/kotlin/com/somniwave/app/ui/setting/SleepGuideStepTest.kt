package com.somniwave.app.ui.setting

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SleepGuideStepTest {

    @Test
    fun `휴대폰 위치를 확인하면 버튼이 켜진다`() {
        assertTrue(guideStepsDone(phoneChecked = true))
        assertFalse(guideStepsDone(phoneChecked = false))
    }

    @Test
    fun `휴대폰 위치 안내는 항상 보인다`() {
        fun visible(phone: Boolean) =
            GuideStep.entries.filter { isGuideStepVisible(it, phone) }

        assertEquals(GuideStep.entries, visible(phone = false))
        assertEquals(GuideStep.entries, visible(phone = true))
    }

    @Test
    fun `배터리 30퍼센트 미만이면 부족으로 본다`() {
        assertFalse(isBatteryLow(30))
        assertTrue(isBatteryLow(29))
        assertFalse(isBatteryLow(null))
    }
}
