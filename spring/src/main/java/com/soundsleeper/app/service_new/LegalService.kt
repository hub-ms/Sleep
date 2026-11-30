package com.soundsleeper.app.service_new   // 현재 사용 중인 패키지 그대로

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.soundsleeper.app.dto_new.response.LegalDocumentResponse
import com.soundsleeper.app.enum_.LegalType
import org.springframework.core.io.ClassPathResource
import org.springframework.stereotype.Service

/** 약관 JSON(classpath `legal` 폴더의 문서별 JSON, 앱 번들본과 같은 원본)을 기동 시 한 번 읽어 메모리에 둔다. */
@Service
class LegalService {
    private val objectMapper = jacksonObjectMapper()

    private val documents: Map<LegalType, LegalDocumentResponse> =
        LegalType.entries.associateWith { load(it) }

    /** 요청한 종류의 약관 문서. */
    fun getDocument(type: LegalType): LegalDocumentResponse = documents.getValue(type)

    /** classpath의 약관 JSON 하나를 읽는다. */
    private fun load(type: LegalType): LegalDocumentResponse =
        ClassPathResource("legal/${type.path}.json").inputStream.use {
            objectMapper.readValue(it, LegalDocumentResponse::class.java)
        }
}