package com.soundsleeper.app.data.local.repository

import com.soundsleeper.app.domain.model.LegalDocument
import com.soundsleeper.app.enum_.LegalType
import com.soundsleeper.app.resources.Res
import kotlinx.serialization.json.Json

/** 앱에 들어 있는 약관 JSON(Compose 리소스)을 읽는 마지막 폴백. */
class BundledLegalSource(
    private val json: Json,
) {
    /** 번들 약관 문서를 읽는다. */
    suspend fun load(type: LegalType): LegalDocument {
        val bytes = Res.readBytes("files/${type.path}.json")
        return json.decodeFromString(LegalDocument.serializer(), bytes.decodeToString())
    }
}