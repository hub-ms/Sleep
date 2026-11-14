package com.soundsleeper.app.repository_new

import com.soundsleeper.app.entity_new.SleepSessionSyncEntity
import org.springframework.data.jpa.repository.JpaRepository

interface SleepSessionSyncJpaRepository : JpaRepository<SleepSessionSyncEntity, Long> {
    fun findByUserIdAndSessionId(userId: Long, sessionId: String): SleepSessionSyncEntity?
}
