package com.soundsleeper.app.domain.insight

import com.soundsleeper.app.enum_.SleepStageType
import com.soundsleeper.app.ui.report.ReportContract
import com.soundsleeper.app.util.NoiseAwakeningCorrelator
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * "깨운 원인 타임라인": 잠든 뒤 깬 순간마다 그 직전에 무엇이 있었는지 한 줄로 묶는다.
 *
 * - 각성 직전 10분 안에 소음 스파이크가 있었으면 "소음"(가장 큰 dB와 함께). 소음 시각은 측정 구간에
 *   균등하게 펼쳐 재구성한 근사값이라([NoiseAwakeningCorrelator]) 단정하지 않고 "~일 수 있어요"로 보여 준다.
 * - 그 밖의 각성은 "뚜렷한 원인이 잡히지 않음"(뒤척임·생체 리듬 등).
 * - 소음 방어 실드가 발동한 뒤 [SHIELD_SUCCESS_WINDOW] 안에 깨지 않았으면 "막아 낸 소음"으로 센다.
 */
@OptIn(ExperimentalTime::class)
object WakeCauseAnalyzer {
    private val SHIELD_SUCCESS_WINDOW = 10.minutes

    enum class Cause { NOISE, UNKNOWN }

    data class WakeEvent(
        val start: LocalDateTime,
        val durationMinutes: Int,
        val cause: Cause,
        val noiseDb: Int? = null,
    )

    data class Timeline(
        val events: List<WakeEvent>,
        /** 실드가 발동했고 그 뒤로 깨지 않은 횟수. */
        val shieldedCount: Int,
        /** 실드가 발동한 전체 횟수. */
        val shieldTotal: Int,
    )

    fun analyze(data: ReportContract.ReportData, shieldEventsEpochMillis: List<Long> = emptyList()): Timeline {
        val tz = TimeZone.currentSystemDefault()
        val noiseMatches = NoiseAwakeningCorrelator.findMatches(data).associateBy { it.awakeStage.startTime }

        var sleepStarted = false
        val awakenings = data.stageTimeline.filter { stage ->
            if (stage.type != SleepStageType.AWAKE) {
                sleepStarted = true
                false
            } else {
                sleepStarted // 맨 앞의 AWAKE 는 입면 전이라 "깬 것"이 아니다.
            }
        }
        val events = awakenings.map { stage ->
            val match = noiseMatches[stage.startTime]
            WakeEvent(
                start = stage.startTime,
                durationMinutes = stage.duration.inWholeMinutes.toInt().coerceAtLeast(1),
                cause = if (match != null) Cause.NOISE else Cause.UNKNOWN,
                noiseDb = match?.noiseDb?.toInt(),
            )
        }

        val awakeStarts = awakenings.map { it.startTime.toInstant(tz) }
        val shielded = shieldEventsEpochMillis.count { ms ->
            val at = Instant.fromEpochMilliseconds(ms)
            awakeStarts.none { it >= at && it - at <= SHIELD_SUCCESS_WINDOW }
        }
        return Timeline(events, shielded, shieldEventsEpochMillis.size)
    }

    /** 표시용: epoch ms → 현지 시각. */
    fun localTimeOf(epochMillis: Long): LocalDateTime =
        Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(TimeZone.currentSystemDefault())
}
