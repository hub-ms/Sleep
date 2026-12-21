package com.somniwave.app.ui.setting

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SleepGuideStepTest {

    @Test
    fun `준비 카드 체크 여부와 관계없이 측정 시작 버튼은 활성 상태다`() {
        assertTrue(guideStepsDone(phoneChecked = false))
        assertTrue(guideStepsDone(phoneChecked = true))
    }

    @Test
    fun `준비 카드는 체크 여부와 관계없이 모두 세로로 표시된다`() {
        fun visible(phone: Boolean) = GuideStep.entries.filter { isGuideStepVisible(it, phone) }
        assertEquals(GuideStep.entries, visible(phone = false))
        assertEquals(GuideStep.entries, visible(phone = true))
    }

    @Test
    fun `배터리 20퍼센트 미만이면 부족으로 본다`() {
        assertFalse(isBatteryLow(20))
        assertTrue(isBatteryLow(19))
        assertFalse(isBatteryLow(null))
    }
}
