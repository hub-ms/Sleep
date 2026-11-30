package com.soundsleeper.app.data.local

import com.russhwolf.settings.Settings

/**
 * 서버 백업에 실패한 수면 세션 ID 목록.
 *
 * 예전에는 측정 직후 한 번만 업로드를 시도하고, 실패하면(비행기 모드, 서버 일시 장애) 그 세션은
 * 다시 올라가지 않았다. DB 스키마를 바꾸지 않으려고 ID 목록만 설정 저장소에 따로 둔다.
 * 실제 데이터는 로컬 DB 에 그대로 있으므로 ID 만 있으면 다시 올릴 수 있다.
 */
class PendingSessionSyncStore(private val settings: Settings) {

    fun pendingIds(): Set<String> =
        settings.getStringOrNull(KEY)
            ?.split(SEPARATOR)
            ?.filter { it.isNotBlank() }
            ?.toSet()
            .orEmpty()

    fun add(sessionId: String) = write(pendingIds() + sessionId)

    fun remove(sessionId: String) = write(pendingIds() - sessionId)

    fun clear() = settings.remove(KEY)

    private fun write(ids: Set<String>) {
        if (ids.isEmpty()) settings.remove(KEY) else settings.putString(KEY, ids.joinToString(SEPARATOR))
    }

    private companion object {
        const val KEY = "pending_session_sync_ids"
        const val SEPARATOR = ","
    }
}
