package com.soundsleeper.app.ui.setting

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SleepGuideStepTest {

    @Test
    fun `휴대폰 위치와 배터리 제한 없음이 끝나면 버튼이 켜진다`() {
        assertTrue(guideStepsDone(phoneChecked = true, batteryIgnored = true))
        assertFalse(guideStepsDone(phoneChecked = true, batteryIgnored = false))
        assertFalse(guideStepsDone(phoneChecked = false, batteryIgnored = true))
    }

    @Test
    fun `앞 단계가 끝나야 다음 카드가 보인다`() {
        fun visible(phone: Boolean, battery: Boolean) =
            GuideStep.entries.filter { isGuideStepVisible(it, phone, battery) }

        assertEquals(listOf(GuideStep.PHONE), visible(phone = false, battery = false))
        assertEquals(GuideStep.entries, visible(phone = true, battery = false))
    }

    @Test
    fun `배터리 30퍼센트 미만이면 부족으로 본다`() {
        assertFalse(isBatteryLow(30))
        assertTrue(isBatteryLow(29))
        assertFalse(isBatteryLow(null))
    }
}
