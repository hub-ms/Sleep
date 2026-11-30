package com.soundsleeper.app.data.local.repository
import com.russhwolf.settings.Settings
import com.soundsleeper.app.domain.model.LegalDocument
import com.soundsleeper.app.enum_.LegalType
import kotlinx.serialization.json.Json

/** 서버에서 받은 약관 문서를 설정 저장소에 JSON으로 캐시한다. */
class LegalCache(
    private val settings: Settings,
    private val json: Json,
) {
    /** 문서를 캐시한다. */
    fun save(type: LegalType, document: LegalDocument) {
        settings.putString("legal_cache_${type.path}", json.encodeToString(LegalDocument.serializer(), document))
    }

    /** 캐시된 문서. 없거나 깨졌으면(깨진 캐시는 지운다) null. */
    fun load(type: LegalType): LegalDocument? {
        val raw = settings.getStringOrNull("legal_cache_${type.path}") ?: return null
        return try {
            json.decodeFromString(LegalDocument.serializer(), raw)
        } catch (_: Exception) {
            // 스키마가 바뀌었거나 저장이 깨진 경우. 계속 실패하지 않게 지우고 폴백으로 넘긴다.
            settings.remove("legal_cache_${type.path}")
            null
        }
    }
}