package com.somniwave.app.util

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NicknameGeneratorTest {

    @Test
    fun `단어 목록은 형용사 30개 명사 30개이고 중복 없이 4자 이하다`() {
        assertEquals(30, NicknameGenerator.adjectives.size)
        assertEquals(30, NicknameGenerator.nouns.size)
        assertEquals(30, NicknameGenerator.adjectives.toSet().size)
        assertEquals(30, NicknameGenerator.nouns.toSet().size)
        (NicknameGenerator.adjectives + NicknameGenerator.nouns).forEach {
            assertTrue(it.length in 1..NicknameGenerator.MAX_WORD_LENGTH, it)
        }
    }

    @Test
    fun `문자셋은 숫자 10개와 I L O U 를 뺀 영문 22개다`() {
        val charset = NicknameGenerator.CODE_CHARSET
        assertEquals(32, charset.length)
        assertEquals(32, charset.toSet().size)
        assertEquals(10, charset.count { it.isDigit() })
        assertEquals(22, charset.count { it.isLetter() })
        "ILOU".forEach { assertFalse(it in charset, "$it") }
    }

    @Test
    fun `생성한 닉네임은 형용사 명사 코드 형식이고 12자를 넘지 않는다`() {
        val random = Random(42)
        repeat(2_000) {
            val nickname = NicknameGenerator.generate(random)
            val code = nickname.takeLast(4)
            val words = nickname.dropLast(4)
            assertTrue(nickname.length <= 12, nickname)
            assertTrue(NicknameGenerator.isValidCode(code), nickname)
            assertTrue(
                NicknameGenerator.adjectives.any { adj ->
                    words.startsWith(adj) && words.removePrefix(adj) in NicknameGenerator.nouns
                },
                nickname,
            )
        }
    }

    @Test
    fun `코드는 영문과 숫자가 모두 있어야 한다`() {
        assertTrue(NicknameGenerator.isValidCode("7K2A"))
        assertFalse(NicknameGenerator.isValidCode("1234"))
        assertFalse(NicknameGenerator.isValidCode("KMNP"))
        assertFalse(NicknameGenerator.isValidCode("7I2A"))
        assertFalse(NicknameGenerator.isValidCode("7k2a"))
        assertFalse(NicknameGenerator.isValidCode("7K2"))
    }

    @Test
    fun `코드는 허용된 공간 전체에 고르게 퍼진다`() {
        val random = Random(7)
        val codes = List(20_000) { NicknameGenerator.generateCode(random) }
        assertTrue(codes.all(NicknameGenerator::isValidCode))
        // 각 자리에 32자가 모두 나와야 한다(특정 문자만 쓰는 편향이 없다).
        repeat(4) { position ->
            assertEquals(32, codes.map { it[position] }.toSet().size)
        }
    }
}
