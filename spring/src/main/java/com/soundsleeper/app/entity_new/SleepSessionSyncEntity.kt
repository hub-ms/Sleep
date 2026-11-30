package com.soundsleeper.app.entity_new

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.Instant

@Entity
@Table(
    name = "sleep_session_syncs",
    uniqueConstraints = [
        UniqueConstraint(
            name = "uk_sleep_session_sync_user_session",
            columnNames = ["user_id", "session_id"]
        )
    ]
)
/** 앱이 백업한 수면 리포트 한 건(`sleep_session_syncs`). 본문은 앱이 보낸 JSON을 그대로 저장한다. */
class SleepSessionSyncEntity(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0L,

    @Column(name = "user_id", nullable = false)
    val userId: Long,

    @Column(name = "session_id", nullable = false, length = 100)
    val sessionId: String,

    /** 클라이언트의 kotlinx.datetime.LocalDate를 그대로 둔 문자열("YYYY-MM-DD"). 조회용 보조 컬럼. */
    @Column(name = "date_text", length = 20)
    var dateText: String?,

    /**
     * 클라이언트가 보낸 세션의 updatedAt(epoch millis). 같은 (userId, sessionId)로 다시
     * 들어왔을 때 이 값이 더 최신일 때만 덮어쓴다 — 여러 기기에서 동기화해도 오래된 기기가
     * 나중에 보낸 데이터가 최신 데이터를 덮어쓰지 않는다(멀티 디바이스 동기화 멱등성).
     */
    @Column(name = "updated_at", nullable = false)
    var updatedAt: Long,

    @Column(name = "payload_json", nullable = false, columnDefinition = "TEXT")
    var payloadJson: String,

    @Column(name = "synced_at", nullable = false)
    var syncedAt: Instant = Instant.now(),
)
