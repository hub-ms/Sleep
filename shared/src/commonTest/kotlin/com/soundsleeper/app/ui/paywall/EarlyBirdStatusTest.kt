package com.soundsleeper.app.ui.paywall

import com.soundsleeper.app.domain.model.PricingTier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EarlyBirdStatusTest {

    @Test
    fun `요금제를 확인하지 못하면 아무것도 약속하지 않는다`() {
        assertNull(resolveEarlyBirdStatus(isGuest = true, tier = null))
        assertNull(resolveEarlyBirdStatus(isGuest = false, tier = null))
    }

    @Test
    fun `전환 전 게스트에게는 지금 가입하면 얼리버드라고 안내한다`() {
        val tier = PricingTier(legacyEligible = true, earlyBirdOpen = true)
        assertEquals(EarlyBirdStatus.OPEN_FOR_SIGNUP, resolveEarlyBirdStatus(isGuest = true, tier = tier))
    }

    @Test
    fun `전환 뒤 게스트에게는 얼리버드 안내를 띄우지 않는다`() {
        val tier = PricingTier(legacyEligible = false, earlyBirdOpen = false)
        assertNull(resolveEarlyBirdStatus(isGuest = true, tier = tier))
    }

    @Test
    fun `얼리버드 코호트 회원은 전환 뒤에도 확보 상태다`() {
        val tier = PricingTier(legacyEligible = true, earlyBirdOpen = false)
        assertEquals(EarlyBirdStatus.LOCKED, resolveEarlyBirdStatus(isGuest = false, tier = tier))
    }

    @Test
    fun `신가 코호트 회원에게는 얼리버드 안내를 띄우지 않는다`() {
        val tier = PricingTier(legacyEligible = false, earlyBirdOpen = false)
        assertNull(resolveEarlyBirdStatus(isGuest = false, tier = tier))
    }
}
