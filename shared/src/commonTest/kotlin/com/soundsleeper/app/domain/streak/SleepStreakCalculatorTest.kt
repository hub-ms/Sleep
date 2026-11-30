package com.soundsleeper.app.domain.streak

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class SleepStreakCalculatorTest {
    private val today = LocalDate(2026, 11, 23)

    @Test
    fun `기록이 없으면 0`() {
        assertEquals(0, SleepStreakCalculator.calculate(emptyList(), today))
    }

    @Test
    fun `오늘부터 연속된 날만 센다`() {
        val dates = listOf(LocalDate(2026, 11, 23), LocalDate(2026, 11, 22), LocalDate(2026, 11, 21), LocalDate(2026, 11, 19))
        assertEquals(3, SleepStreakCalculator.calculate(dates, today))
    }

    @Test
    fun `오늘 기록이 아직 없으면 어제부터 센다`() {
        val dates = listOf(LocalDate(2026, 11, 22), LocalDate(2026, 11, 21))
        assertEquals(2, SleepStreakCalculator.calculate(dates, today))
    }

    @Test
    fun `어제와 오늘 모두 없으면 끊긴 것이다`() {
        val dates = listOf(LocalDate(2026, 11, 21), LocalDate(2026, 11, 20))
        assertEquals(0, SleepStreakCalculator.calculate(dates, today))
    }

    @Test
    fun `같은 날 기록이 여러 개여도 하루로 센다`() {
        val dates = listOf(LocalDate(2026, 11, 23), LocalDate(2026, 11, 23), LocalDate(2026, 11, 22))
        assertEquals(2, SleepStreakCalculator.calculate(dates, today))
    }

    @Test
    fun `월 경계를 넘어도 이어진다`() {
        val dates = listOf(LocalDate(2026, 12, 1), LocalDate(2026, 11, 30), LocalDate(2026, 11, 29))
        assertEquals(3, SleepStreakCalculator.calculate(dates, LocalDate(2026, 12, 1)))
    }
}
