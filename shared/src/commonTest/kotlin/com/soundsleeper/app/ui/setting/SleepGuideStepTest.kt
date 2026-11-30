package com.soundsleeper.app.ui.setting

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SleepGuideStepTest {

    @Test
    fun `휴대폰 위치와 배터리 최적화만 끝나면 버튼이 켜진다 - 충전은 요구하지 않는다`() {
        assertTrue(guideStepsDone(phoneChecked = true, batteryIgnored = true))
        assertFalse(guideStepsDone(phoneChecked = true, batteryIgnored = false))
        assertFalse(guideStepsDone(phoneChecked = false, batteryIgnored = true))
    }

    @Test
    fun `앞 단계가 끝나야 다음 카드가 보인다`() {
        fun visible(phone: Boolean, battery: Boolean, percent: Int?) =
            GuideStep.entries.filter { isGuideStepVisible(it, phone, battery, percent) }

        assertEquals(listOf(GuideStep.PHONE), visible(phone = false, battery = false, percent = 10))
        assertEquals(listOf(GuideStep.PHONE, GuideStep.BATTERY), visible(phone = true, battery = false, percent = 10))
        assertEquals(GuideStep.entries, visible(phone = true, battery = true, percent = 10))
    }

    @Test
    fun `배터리가 30퍼센트 이상이면 충전 카드가 안 보인다`() {
        assertFalse(isGuideStepVisible(GuideStep.CHARGER, phoneChecked = true, batteryIgnored = true, batteryPercent = 30))
        assertTrue(isGuideStepVisible(GuideStep.CHARGER, phoneChecked = true, batteryIgnored = true, batteryPercent = 29))
        assertFalse(isGuideStepVisible(GuideStep.CHARGER, phoneChecked = true, batteryIgnored = true, batteryPercent = null))
    }

    @Test
    fun `배터리가 부족해도 배터리 최적화 전에는 충전 카드가 안 보인다`() {
        assertFalse(isGuideStepVisible(GuideStep.CHARGER, phoneChecked = true, batteryIgnored = false, batteryPercent = 5))
    }
}
