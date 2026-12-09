package com.somniwave.app.ui.paywall

import com.somniwave.app.domain.model.EarlyBirdOffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EarlyBirdCountdownTest {

    @Test
    fun `남은 시간은 HH MM SS 로 올림해 보여주고 음수는 0 이다`() {
        assertEquals("23:59:59", formatCountdown(24 * 3600_000L - 1_000L))
        assertEquals("24:00:00", formatCountdown(24 * 3600_000L))
        assertEquals("00:00:01", formatCountdown(1L))
        assertEquals("00:00:00", formatCountdown(-5_000L))
    }

    @Test
    fun `기기 시계를 뒤로 돌려도 서버 보정값 때문에 남은 시간이 늘지 않는다`() {
        // 응답 순간: 서버 1000s, 기기 1000s → 보정 0. 사용자가 기기 시계를 1시간 뒤로 돌리면
        // 다시 받은 응답에서 보정값이 +1시간이 되어 남은 시간은 그대로다.
        val endsAt = 1_000_000L + 3_600_000L
        val honest = EarlyBirdOffer(endsAtMillis = endsAt, clockOffsetMillis = 0L)
        val rewound = EarlyBirdOffer(endsAtMillis = endsAt, clockOffsetMillis = 3_600_000L)

        assertEquals(honest.remainingMillis(1_000_000L), rewound.remainingMillis(1_000_000L - 3_600_000L))
    }

    @Test
    fun `마감 시각이 지나면 열려 있지 않다`() {
        val offer = EarlyBirdOffer(endsAtMillis = 10_000L)
        assertTrue(offer.isOpen(9_999L))
        assertFalse(offer.isOpen(10_000L))
    }
}
