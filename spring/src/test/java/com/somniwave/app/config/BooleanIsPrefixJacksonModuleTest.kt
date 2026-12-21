package com.somniwave.app.config

import com.somniwave.app.dto_new.response.WithdrawnAccountResponse
import com.somniwave.app.exception.WithdrawnStatus
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tools.jackson.databind.json.JsonMapper


class BooleanIsPrefixJacksonModuleTest {

    private val mapper = JsonMapper.builder().addModule(BooleanIsPrefixJacksonModule()).build()

    data class Sample(val isPremium: Boolean, val isTrial: Boolean? = null, val name: String = "a")

    @Test
    fun `boolean isXxx 프로퍼티는 isXxx 키로 나간다`() {
        val json = mapper.writeValueAsString(WithdrawnAccountResponse("m", true, null, WithdrawnStatus.RESTORABLE))
        assertTrue(json.contains("\"isRestorable\":true"), json)
        assertFalse(json.contains("\"restorable\""), json)

        val sample = mapper.writeValueAsString(Sample(isPremium = true, isTrial = false))
        assertTrue(sample.contains("\"isPremium\":true"), sample)
        assertTrue(sample.contains("\"isTrial\":false"), sample)
        assertTrue(sample.contains("\"name\":\"a\""), sample)
    }

    @Test
    fun `isXxx 키로 다시 읽을 수 있다`() {
        val back = mapper.readValue("""{"isPremium":true,"isTrial":true,"name":"b"}""", Sample::class.java)
        assertEquals(Sample(isPremium = true, isTrial = true, name = "b"), back)
    }
}
