package com.somniwave.app.domain.resettle

import com.russhwolf.settings.Settings
import com.somniwave.app.domain.model.SleepStage
import com.somniwave.app.enum_.SleepStageType
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * 새벽 재입면 도우미(프리미엄). 측정 중 밤에 앱을 열면 어두운 호흡 가이드를 띄우고 수면음을 호흡에 맞춰 천천히 키운다.
 *
 * 진입 조건([isEligible])
 * - 측정 중(알람 대기·저배터리 모드 아님)이고 측정 시작 후 [MIN_ELAPSED_MILLIS](30분)가 지났다
 * - 기상 알람이 켜져 있으면 알람까지 [MIN_MILLIS_BEFORE_ALARM](60분)보다 많이 남았다
 */
object Resettle {
    const val MIN_ELAPSED_MILLIS = 30 * 60_000L
    const val MIN_MILLIS_BEFORE_ALARM = 60 * 60_000L

    /** 호흡 가이드 박자: 들숨 4초 / 날숨 6초(분당 6회). */
    const val INHALE_MILLIS = 4_000L
    const val EXHALE_MILLIS = 6_000L
    const val CYCLE_MILLIS = INHALE_MILLIS + EXHALE_MILLIS

    /** 수면음을 0에서 목표 음량까지 키우는 시간. */
    const val FADE_IN_MILLIS = 4 * 60_000L
    /** 날숨 동안 음량을 이만큼(비율) 살짝 낮춘다. */
    const val EXHALE_DIP = 0.15f
    /** 터치 없이 이 시간이 지나면 도우미를 닫는다(화면은 시스템 시간 초과로 꺼진다). */
    const val IDLE_CLOSE_MILLIS = 5 * 60_000L

    fun isEligible(
        isTracking: Boolean,
        isAlarmStandby: Boolean,
        isLowBatteryMode: Boolean,
        elapsedMillis: Long,
        isWakeAlarmEnabled: Boolean,
        millisUntilAlarm: Long,
    ): Boolean {
        if (!isTracking || isAlarmStandby || isLowBatteryMode) return false
        if (elapsedMillis < MIN_ELAPSED_MILLIS) return false
        if (isWakeAlarmEnabled && millisUntilAlarm <= MIN_MILLIS_BEFORE_ALARM) return false
        return true
    }

    /** 호흡 주기 안의 위치([cycleMillis])에서 날숨 음량 배율(1 → 1-[EXHALE_DIP] → 1, 부드럽게). */
    fun breathVolumeFactor(cycleMillis: Long): Float {
        val t = cycleMillis % CYCLE_MILLIS
        if (t < INHALE_MILLIS) return 1f
        val x = (t - INHALE_MILLIS).toDouble() / EXHALE_MILLIS // 0..1
        val dip = kotlin.math.sin(kotlin.math.PI * x).toFloat() // 0 → 1 → 0
        return 1f - EXHALE_DIP * dip
    }

    /** 페이드인 진행(0~1). */
    fun fadeInFactor(elapsedMillis: Long): Float =
        (elapsedMillis.toFloat() / FADE_IN_MILLIS).coerceIn(0f, 1f)

    /**
     * 도우미를 연 시각([openedAt]) 뒤 처음 잠든(비-AWAKE) 구간까지 걸린 분. 이미 자는 구간 중에 열었거나
     * 끝까지 다시 잠들지 않았으면 null.
     */
    fun minutesToFallAsleep(openedAt: LocalDateTime, stages: List<SleepStage>): Int? {
        val tz = TimeZone.currentSystemDefault()
        val opened = openedAt.toInstant(tz)
        val current = stages.lastOrNull { it.startTime.toInstant(tz) <= opened } ?: return null
        if (current.type != SleepStageType.AWAKE) return null
        val next = stages.firstOrNull { it.startTime.toInstant(tz) > opened && it.type != SleepStageType.AWAKE }
            ?: return null
        return ((next.startTime.toInstant(tz) - opened).inWholeMinutes).toInt().coerceAtLeast(0)
    }
}

/** 세션별로 재입면 도우미를 연 시각을 기기에 남긴다(로컬 전용, 리포트의 "다시 잠들기까지" 문구용). */
class ResettleStore(private val settings: Settings) {
    fun record(sessionId: String, atMillis: Long) {
        val key = key(sessionId)
        val existing = settings.getStringOrNull(key)
        // 같은 밤에 여러 번 열 수 있다. 마지막 기록과 1분 안이면(화면 재구성 등) 다시 남기지 않는다.
        val last = existing?.substringAfterLast(',')?.toLongOrNull()
        if (last != null && atMillis - last < 60_000L) return
        settings.putString(key, if (existing.isNullOrEmpty()) "$atMillis" else "$existing,$atMillis")
    }

    fun openedTimes(sessionId: String): List<LocalDateTime> {
        val tz = TimeZone.currentSystemDefault()
        return settings.getStringOrNull(key(sessionId)).orEmpty()
            .split(',').mapNotNull { it.toLongOrNull() }
            .map { Instant.fromEpochMilliseconds(it).toLocalDateTime(tz) }
    }

    private fun key(sessionId: String) = "resettle_opened_$sessionId"
}
