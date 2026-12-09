package com.somniwave.app.repository_new

import com.somniwave.app.entity_new.EarlyBirdDeviceEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository
import java.time.LocalDateTime

/** [EarlyBirdDeviceEntity] 저장소. */
@Repository
interface EarlyBirdDeviceJpaRepository : JpaRepository<EarlyBirdDeviceEntity, String> {
    /** 없을 때만 넣는다. 동시에 두 요청이 와도 먼저 들어간 시각이 남는다. */
    @Modifying
    @Query(
        value = "INSERT INTO early_bird_devices (device_hash, first_seen_at) VALUES (:hash, :at) ON CONFLICT (device_hash) DO NOTHING",
        nativeQuery = true,
    )
    fun insertIfAbsent(hash: String, at: LocalDateTime): Int
}
