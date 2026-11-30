package com.soundsleeper.app.domain.insight

import com.russhwolf.settings.ObservableSettings

/**
 * 측정 세션별 "소음 방어 실드" 발동 시각(epoch ms)을 저장한다.
 *
 * 세션 테이블에 컬럼을 늘리면 DB 마이그레이션과 서버 백업 스키마까지 바뀌므로, 리포트 화면에서만
 * 쓰는 이 작은 기록은 설정 저장소에 세션 ID 키로 둔다("데이터 초기화" 때 함께 지운다).
 */
class NoiseShieldStore(private val settings: ObservableSettings) {

    fun record(sessionId: String, epochMillis: Long) {
        val key = key(sessionId)
        val existing = settings.getStringOrNull(key)
        settings.putString(key, if (existing.isNullOrBlank()) "$epochMillis" else "$existing,$epochMillis")
    }

    fun events(sessionId: String): List<Long> =
        settings.getStringOrNull(key(sessionId))
            ?.split(",")
            ?.mapNotNull { it.trim().toLongOrNull() }
            .orEmpty()

    fun clearAll() {
        settings.keys.filter { it.startsWith(PREFIX) }.forEach(settings::remove)
    }

    var isEnabled: Boolean
        get() = settings.getBoolean(ENABLED_KEY, true)
        set(value) = settings.putBoolean(ENABLED_KEY, value)

    private fun key(sessionId: String) = "$PREFIX$sessionId"

    companion object {
        const val PREFIX = "noise_shield_events_"
        const val ENABLED_KEY = "noise_shield_enabled"
    }
}
