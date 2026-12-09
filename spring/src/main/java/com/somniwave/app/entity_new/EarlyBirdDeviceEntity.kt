package com.somniwave.app.entity_new

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.LocalDateTime

/**
 * 기기별 얼리버드 창 시작 시각(`early_bird_devices`). 한 번 들어간 행은 바꾸지 않는다 — 재설치·재가입으로
 * 24시간 창이 다시 열리지 않게 하는 기준이다. [deviceHash] 는 앱이 보낸 기기 ID 의 SHA-256 이다.
 */
@Entity
@Table(name = "early_bird_devices")
class EarlyBirdDeviceEntity(
    @Id
    @Column(name = "device_hash", length = 64)
    val deviceHash: String,

    @Column(name = "first_seen_at", nullable = false, updatable = false)
    val firstSeenAt: LocalDateTime,
)
