package com.somniwave.app.domain.insight

import com.somniwave.app.domain.alarm.SmartWakeSignalTracker
import com.somniwave.app.domain.model.SignalSample
import com.somniwave.app.domain.model.SleepStage
import com.somniwave.app.enum_.SleepStageType
import com.somniwave.app.ui.report.ReportContract
import com.somniwave.app.util.NoiseAwakeningCorrelator
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.math.roundToInt

/**
 * "깨운 원인 타임라인": 잠든 뒤 깬 순간마다 그 직전에 무엇이 있었는지 한 줄로 묶는다.
 *
 * - 각성 직전 10분 안에 소음 스파이크가 있었으면 "소음"(가장 큰 dB와 함께). 소음 시각은 측정 구간에
 *   균등하게 펼쳐 재구성한 근사값이라([NoiseAwakeningCorrelator]) 단정하지 않고 "~일 수 있어요"로 보여 준다.
 * - 측정 중 남긴 1분 단위 움직임·밝기([ReportContract.ReportData.signalTimeline])가 있으면 더 나눈다(12-08).
 *   - [Cause.LIGHT]: 깨기 직전 5분 안에 밝기가 그 밤 중앙값의 3배 이상이고 10 lux 이상으로 뛰었다.
 *   - [Cause.MOVEMENT]: 깨기 직전 3분 안에 움직임이 그 밤 중앙값의 2배 이상이었다(뒤척임과 함께 깸).
 *   - [Cause.NATURAL]: 바로 앞 단계가 REM 이었다(수면 주기 끝에서 자연스럽게 깸).
 *   원인 판정은 소음 > 빛 > 뒤척임 > 자연 각성 순서로 하되, 화면에는 실제 확보된 보조 신호도 함께 표시한다.
 * - 그 밖의 각성은 "뚜렷한 원인이 잡히지 않음". 신호가 없는 세션(복원 등)은 예전처럼 소음·미상만 판정한다.
 */
object WakeCauseAnalyzer {
    enum class Cause { NOISE, LIGHT, MOVEMENT, NATURAL, UNKNOWN }

    private const val LIGHT_LOOKBACK_MS = 5 * 60_000L
    private const val MOVEMENT_LOOKBACK_MS = 3 * 60_000L
    /** 1분 샘플의 t 는 구간 끝이라, 깬 순간이 들어 있는 샘플까지 보려고 30초 여유를 둔다. */
    private const val LOOKAHEAD_MS = 30_000L
    private const val LIGHT_RATIO = 3f
    private const val LIGHT_MIN_LUX = 10f
    private const val MOVEMENT_RATIO = 2f
    private const val MIN_RATIO_BASE = 0.01f

    data class WakeEvent(
        val start: LocalDateTime,
        val durationMinutes: Int,
        val cause: Cause,
        val noiseDb: Int? = null,
        /** 근거: 깨기 전 기준을 넘은 큰 소리 횟수(NOISE). */
        val noiseSpikeCount: Int? = null,
        /** 기존 판정 원인에 관계없이 각성 직전 구간에서 관찰된 보조 신호를 함께 표시한다. */
        val changeRatio: Int? = null,
        val movementRatio: Int? = null,
        val lightRatio: Int? = null,
        val breathRate: Int? = null,
    )

    data class Timeline(
        val events: List<WakeEvent>,
    ) {
        /** 원인을 찾은(미상이 아닌) 깸 횟수. */
        val explainedCount: Int get() = events.count { it.cause != Cause.UNKNOWN }
    }

    fun analyze(data: ReportContract.ReportData, timeZone: TimeZone = TimeZone.currentSystemDefault()): Timeline {
        val signals = data.signalTimeline.orEmpty()
        val luxMedian = signals.mapNotNull { it.lux }.takeIf { it.isNotEmpty() }?.let(SmartWakeSignalTracker::median)
        val activityMedian = signals.mapNotNull { it.activity }.takeIf { it.isNotEmpty() }?.let(SmartWakeSignalTracker::median)

        val noiseMatches = NoiseAwakeningCorrelator.findMatches(data).associateBy { it.awakeStage.startTime }

        // 잠든 뒤 이어진 AWAKE 조각들을 한 번의 깸으로 합친다. 예전에는 30초 조각마다 줄이 생겨
        // 한 번 깬 것이 "1분 깸" 여러 줄로 보였다. 맨 앞의 AWAKE 는 입면 전이라 "깬 것"이 아니다.
        val runs = mutableListOf<MutableList<SleepStage>>()
        var sleepStarted = false
        var previousWasAwake = false
        // 각 깸 바로 앞의 수면 단계(자연 각성 판정용).
        val stageBefore = mutableMapOf<LocalDateTime, SleepStageType>()
        var lastSleepType: SleepStageType? = null
        for (stage in data.stageTimeline) {
            if (stage.type != SleepStageType.AWAKE) {
                sleepStarted = true
                previousWasAwake = false
                lastSleepType = stage.type
                continue
            }
            if (sleepStarted) {
                if (previousWasAwake && runs.isNotEmpty()) {
                    runs.last() += stage
                } else {
                    runs += mutableListOf(stage)
                    lastSleepType?.let { stageBefore[stage.startTime] = it }
                }
            }
            previousWasAwake = true
        }
        val events = runs.map { run ->
            val first = run.first()
            val match = noiseMatches[first.startTime]
            val totalMinutes = run.fold(kotlin.time.Duration.ZERO) { acc, s -> acc + s.duration }.inWholeMinutes
            val startMs = first.startTime.toInstant(timeZone).toEpochMilliseconds()
            val cause = when {
                match != null -> Cause.NOISE
                lightJumped(signals, startMs, luxMedian) -> Cause.LIGHT
                moved(signals, startMs, activityMedian) -> Cause.MOVEMENT
                stageBefore[first.startTime] == SleepStageType.REM -> Cause.NATURAL
                else -> Cause.UNKNOWN
            }
            WakeEvent(
                start = first.startTime,
                durationMinutes = totalMinutes.toInt().coerceAtLeast(1),
                cause = cause,
                noiseDb = match?.noiseDb?.toInt(),
                noiseSpikeCount = match?.spikeCount,
                changeRatio = when (cause) {
                    Cause.LIGHT -> ratio(window(signals, startMs, LIGHT_LOOKBACK_MS).mapNotNull { it.lux }.maxOrNull(), luxMedian)
                    Cause.MOVEMENT -> ratio(window(signals, startMs, MOVEMENT_LOOKBACK_MS).mapNotNull { it.activity }.maxOrNull(), activityMedian)
                    else -> null
                },
                movementRatio = ratio(
                    window(signals, startMs, MOVEMENT_LOOKBACK_MS).mapNotNull { it.activity }.maxOrNull(),
                    activityMedian,
                ),
                lightRatio = ratio(
                    window(signals, startMs, LIGHT_LOOKBACK_MS).mapNotNull { it.lux }.maxOrNull(),
                    luxMedian,
                ),
                breathRate = window(signals, startMs, 10 * 60_000L)
                    .mapNotNull { it.breathRate }
                    .takeIf { it.isNotEmpty() }
                    ?.average()?.roundToInt(),
            )
        }
        return Timeline(events)
    }

    /** 최고값이 평소의 몇 배인지(반올림). 평소 값이 거의 0이면 배수가 의미 없어 null. */
    private fun ratio(peak: Float?, median: Float?): Int? {
        if (peak == null || median == null || median < MIN_RATIO_BASE) return null
        return kotlin.math.round(peak / median).toInt().takeIf { it >= 2 }
    }

    private fun window(signals: List<SignalSample>, startMs: Long, lookbackMs: Long) =
        signals.filter { it.t > startMs - lookbackMs && it.t <= startMs + LOOKAHEAD_MS }

    private fun lightJumped(signals: List<SignalSample>, startMs: Long, median: Float?): Boolean {
        if (median == null) return false
        val peak = window(signals, startMs, LIGHT_LOOKBACK_MS).mapNotNull { it.lux }.maxOrNull() ?: return false
        return peak >= LIGHT_MIN_LUX && peak >= median * LIGHT_RATIO
    }

    private fun moved(signals: List<SignalSample>, startMs: Long, median: Float?): Boolean {
        if (median == null) return false
        val peak = window(signals, startMs, MOVEMENT_LOOKBACK_MS).mapNotNull { it.activity }.maxOrNull() ?: return false
        return peak >= median * MOVEMENT_RATIO && peak - median > SmartWakeSignalTracker.MOVEMENT_MIN_DELTA_G
    }
}
