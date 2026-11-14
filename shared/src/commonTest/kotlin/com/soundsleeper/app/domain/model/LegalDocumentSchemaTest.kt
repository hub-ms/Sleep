package com.soundsleeper.app.domain.model

import com.soundsleeper.app.resources.Res
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * terms.json / privacy.json이 BundledLegalSource가 기대하는 스키마를 따르는지 검증한다.
 *
 * 필수 필드 누락, 타입 불일치, 빈 섹션 목록 등은 앱 실행 시 크래시로 이어지므로
 * 빌드 단계에서 사전 차단한다.
 */
class LegalDocumentSchemaTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun termsJson_schemaValid() = runBlocking {
        val bytes = Res.readBytes("files/terms.json")
        val doc = json.decodeFromString(LegalDocument.serializer(), bytes.decodeToString())

        assertEquals("terms", doc.type)
        assertTrue(doc.version.isNotBlank())
        assertTrue(doc.effectiveDate.isNotBlank())
        assertTrue(doc.updatedDate.isNotBlank())
        assertTrue(doc.sections.isNotEmpty())
        doc.sections.forEachIndexed { index, section ->
            assertEquals(index + 1, section.number)
            assertTrue(section.heading.isNotBlank())
        }
    }

    @Test
    fun privacyJson_schemaValid() = runBlocking {
        val bytes = Res.readBytes("files/privacy.json")
        val doc = json.decodeFromString(LegalDocument.serializer(), bytes.decodeToString())

        assertEquals("privacy", doc.type)
        assertTrue(doc.version.isNotBlank())
        assertTrue(doc.effectiveDate.isNotBlank())
        assertTrue(doc.updatedDate.isNotBlank())
        assertTrue(doc.sections.isNotEmpty())
        doc.sections.forEachIndexed { index, section ->
            assertEquals(index + 1, section.number)
            assertTrue(section.heading.isNotBlank())
        }
    }
}
