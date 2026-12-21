package com.somniwave.app.service_new

import com.fasterxml.jackson.databind.JsonNode
import com.somniwave.app.entity_new.SleepSessionSyncEntity
import com.somniwave.app.repository_new.SleepSessionSyncJpaRepository
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate

/**
 * 앱이 측정 종료 후 올리는 완성된 수면 리포트를 서버에 백업하는 서비스.
 * 본문 JSON은 해석하지 않고 그대로 저장한다(위젯 브리핑만 일부 필드를 읽는다).
 */
@Service
class SleepSessionSyncService(
    private val repository: SleepSessionSyncJpaRepository,
    @Autowired(required = false) private val jdbcTemplate: JdbcTemplate? = null,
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
        // 앱 1.0.0(versionCode 23 이하)은 updatedAt을 보내지 않았다. 리포트는 만들어진 뒤 바뀌지 않으므로
        // 그때는 createdAt을 최신 판단 기준으로 쓴다. 둘 다 없으면 잘못된 요청이다.
        val updatedAt = (body["updatedAt"] ?: body["createdAt"])?.takeIf { it.canConvertToLong() }?.asLong()
            ?: throw IllegalArgumentException("updatedAt(또는 createdAt)이 없습니다")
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
            jdbcTemplate?.let { jdbc ->
                runCatching {
                    jdbc.update(
                        "INSERT INTO sleep_session (user_id, session_id, date_text, payload_json, updated_at) VALUES (?, ?, ?, ?, ?)",
                        userId, sessionId, dateText, payloadJson, updatedAt
                    )
                }
            }
            return
        }

        if (updatedAt <= existing.updatedAt) return

        existing.dateText = dateText
        existing.updatedAt = updatedAt
        existing.payloadJson = payloadJson
        existing.syncedAt = Instant.now()
        repository.save(existing)
        jdbcTemplate?.let { jdbc ->
            runCatching {
                jdbc.update(
                    "UPDATE sleep_session SET date_text = ?, payload_json = ?, updated_at = ? WHERE user_id = ? AND session_id = ?",
                    dateText, payloadJson, updatedAt, userId, sessionId
                )
            }
        }
    }

    /**
     * 사용자 백업을 한 페이지 읽어 `{"sessions":[...],"hasNext":bool}` JSON 문자열로 돌려준다.
     * 저장된 본문은 앱이 보낸 JSON 그대로이므로 다시 파싱하지 않고 이어 붙인다.
     */
    @Transactional(readOnly = true)
    fun listPage(userId: Long, page: Int, size: Int): String {
        val safeSize = size.coerceIn(1, MAX_PAGE_SIZE)
        val slice = repository.findByUserIdOrderByIdAsc(userId, PageRequest.of(page.coerceAtLeast(0), safeSize))
        val items = slice.content.joinToString(",") { it.payloadJson }
        return """{"sessions":[$items],"hasNext":${slice.hasNext()}}"""
    }

    companion object {
        const val MAX_PAGE_SIZE = 100
    }
}
