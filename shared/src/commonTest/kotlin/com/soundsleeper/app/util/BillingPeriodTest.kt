package com.soundsleeper.app.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * 구독 주기 파싱. 페이월의 플랜 정렬·할인 뱃지·결제 타임라인이 전부 이 결과 위에 올라간다.
 */
class BillingPeriodTest {

    @Test
    fun `Play 가 실제로 쓰는 형태를 모두 파싱한다`() {
        assertEquals(BillingPeriod.Parsed(0, 0, 0, 7), BillingPeriod.parse("P7D"))
        assertEquals(BillingPeriod.Parsed(0, 1, 0, 0), BillingPeriod.parse("P1M"))
        assertEquals(BillingPeriod.Parsed(1, 0, 0, 0), BillingPeriod.parse("P1Y"))
        assertEquals(BillingPeriod.Parsed(0, 0, 1, 0), BillingPeriod.parse("P1W"))
    }

    @Test
    fun `파싱할 수 없는 입력은 null`() {
        assertNull(BillingPeriod.parse(null))
        assertNull(BillingPeriod.parse(""))
        // P 로 시작하지 않음
        assertNull(BillingPeriod.parse("7D"))
        // 시간 단위는 이 도구가 다룰 범위가 아니다
        assertNull(BillingPeriod.parse("PT1H"))
    }

    @Test
    fun `알 수 없는 기간은 정렬에서 맨 뒤로 가도록 -1`() {
        assertEquals(-1, BillingPeriod.approximateDays(null))
        assertEquals(-1, BillingPeriod.approximateDays("garbage"))
    }

    @Test
    fun `연간이 월간보다 뒤로 정렬되지 않는다`() {
        // 페이월은 approximateDays 내림차순으로 정렬해 연간을 먼저 보여준다.
        val yearly = BillingPeriod.approximateDays("P1Y")
        val monthly = BillingPeriod.approximateDays("P1M")
        assertEquals(true, yearly > monthly)
    }

    @Test
    fun `할인율은 월 환산으로 비교한다`() {
        // 월 5,000 vs 연 48,000(월 4,000) = 20%
        assertEquals(20, BillingPeriod.savingsPercent(5_000_000, 48_000_000))
    }

    @Test
    fun `부동소수 오차로 할인율이 깎이지 않는다`() {
        // toInt() 로 자르던 시절 19.999… 가 19% 로 표시되던 조합.
        assertEquals(20, BillingPeriod.savingsPercent(5_000_000, 48_000_000))
    }

    @Test
    fun `연간이 더 비싸거나 같으면 뱃지를 붙이지 않는다`() {
        assertNull(BillingPeriod.savingsPercent(4_000_000, 48_000_000)) // 정확히 같음
        assertNull(BillingPeriod.savingsPercent(3_000_000, 48_000_000)) // 연간이 더 비쌈
        assertNull(BillingPeriod.savingsPercent(0, 48_000_000))
        assertNull(BillingPeriod.savingsPercent(5_000_000, 0))
    }

    @Test
    fun `주 단위는 일로 환산해 보여준다`() {
        assertEquals("7일", BillingPeriod.toLocalizedLabel("P1W"))
    }

    @Test
    fun `단위를 넘기면 그 언어로 쓴다`() {
        // 기본값이 한국어로 박혀 있어 영어 로케일에서도 "7일" 이 나오던 문제가 있었다.
        assertEquals(
            "7 days",
            BillingPeriod.toLocalizedLabel("P7D", dayUnit = " days")
        )
    }
}
