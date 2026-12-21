package com.somniwave.app.util

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MemberNumberGeneratorTest {

    @Test
    fun `회원번호는 32자 문자셋의 8자리다`() {
        val random = Random(1)
        repeat(1_000) {
            val number = MemberNumberGenerator.generate(random)
            assertEquals(8, number.length)
            assertTrue(MemberNumberGenerator.isValid(number), number)
            assertTrue("ILOU".none { it in number }, number)
        }
    }

    @Test
    fun `형식이 다르면 유효하지 않다`() {
        assertTrue(MemberNumberGenerator.isValid("7K2AMQ9X"))
        assertTrue(MemberNumberGenerator.isValid("12345678"))
        assertFalse(MemberNumberGenerator.isValid("7K2AMQ9"))
        assertFalse(MemberNumberGenerator.isValid("7K2AMQ9L"))
        assertFalse(MemberNumberGenerator.isValid("7k2amq9x"))
    }
}
