package com.soundsleeper.app.service_new

import com.fasterxml.jackson.databind.JsonNode
import com.soundsleeper.app.entity_new.SleepSessionSyncEntity
import com.soundsleeper.app.repository_new.SleepSessionSyncJpaRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

@Service
class SleepSessionSyncService(
    private val repository: SleepSessionSyncJpaRepository,
) {
    /**
     * (userId, sessionId) 기준 upsert. 들어온 updatedAt이 기존 레코드보다 최신일 때만
     * 덮어쓴다. 오래된 기기가 네트워크가 늦게 붙어 뒤늦게 동기화를 보내도, 다른 기기가
     * 이미 보낸 더 최신 데이터를 덮어쓰지 않는다.
     */
    @Transactional
    fun upsert(userId: Long, body: JsonNode) {
        val sessionId = body["sessionId"]?.asText()?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("sessionId가 없습니다")
        val updatedAt = body["updatedAt"]?.asLong()
            ?: throw IllegalArgumentException("updatedAt이 없습니다")
        val dateText = body["date"]?.asText()
        val payloadJson = body.toString()

        val existing = repository.findByUserIdAndSessionId(userId, sessionId)
        if (existing == null) {
            repository.save(
                SleepSessionSyncEntity(
                    userId = userId,
                    sessionId = sessionId,
                    dateText = dateText,
                    updatedAt = updatedAt,
                    payloadJson = payloadJson,
                )
            )
            return
        }

        if (updatedAt <= existing.updatedAt) return

        existing.dateText = dateText
        existing.updatedAt = updatedAt
        existing.payloadJson = payloadJson
        existing.syncedAt = Instant.now()
        repository.save(existing)
    }
}
