package com.soundsleeper.app.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CircularFloatBufferTest {

    @Test
    fun `용량 전까지는 넣은 순서대로 모두 보관한다`() {
        val buffer = CircularFloatBuffer(3)
        buffer.add(1f); buffer.add(2f)

        assertEquals(listOf(1f, 2f), buffer.toList())
    }

    @Test
    fun `가득 차면 가장 오래된 값부터 밀어낸다`() {
        val buffer = CircularFloatBuffer(3)
        listOf(1f, 2f, 3f, 4f, 5f).forEach(buffer::add)

        assertEquals(listOf(3f, 4f, 5f), buffer.toList())
    }

    @Test
    fun `clear 하면 비고 다시 처음부터 채운다`() {
        val buffer = CircularFloatBuffer(2)
        listOf(1f, 2f, 3f).forEach(buffer::add)

        buffer.clear()
        assertTrue(buffer.toList().isEmpty())

        buffer.add(9f)
        assertEquals(listOf(9f), buffer.toList())
    }
}
