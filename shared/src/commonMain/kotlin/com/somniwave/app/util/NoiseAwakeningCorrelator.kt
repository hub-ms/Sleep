package com.somniwave.app.util

import kotlinx.datetime.LocalDateTime
import com.somniwave.app.enum_.SleepStageType
import com.somniwave.app.ui.report.ReportContract
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.time.Duration.Companion.minutes

/**
 * 같은 밤 안에서 "소음이 각성을 일으켰는가"를 근사적으로 짚어낸다.
 *
 * [ReportContract.ReportData.environmentHistory]는 녹음 당시의 타임스탬프를 들고 있지 않다
 * (세션 저장 시 [com.somniwave.app.domain.model.EnvironmentFeature]를 스냅샷(소음값만)으로
 * 줄여서 넣기 때문— [com.somniwave.app.data.sleep.SleepSessionFactory] 참고). 대신 이 기록은
 * 측정 내내 일정 주기(약 1분)로 쌓이므로, 취침~기상 구간에 균등하게 펼쳐 넣으면 각 소음값이
 * "대략 몇 시쯘" 찍혔는지 재구성할 수 있다. 분 단위 정밀도까지는 보장하지 못하므로, 호출부는
 * 정확한 시각이 아니라 "그 각성 직전"이라는 근사적 사실만 사용자에게 전달해야 한다.
 */
object NoiseAwakeningCorrelator {
    /** 스파이크 기준의 하한(dB). 조용한 방에서도 이보다 작은 소리는 각성 원인으로 보지 않는다. */
    const val SPIKE_FLOOR_DB = 42f

    /**
     * 그 밤의 배경 소음(중앙값)보다 이만큼 커야 스파이크로 본다.
     * 고정 45dB 기준은 선풍기·공기청정기처럼 밤새 일정하게 큰 방에서 모든 각성을 "소음"으로 잡았다 —
     * 사람을 깨우는 건 절대 크기보다 배경 대비 튀는 소리다.
     */
    const val SPIKE_ABOVE_BASELINE_DB = 10f

    /** 각성 시작 시각으로부터 이만큼 전까지의 소음 스파이크를 "원인일 수 있다"고 본다. */
    private val LOOKBACK_WINDOW = 10.minutes

    /**
     * 각성 시작 **뒤로도** 이만큼은 같은 각성의 원인으로 본다. 단계는 30초 단위로 끊기고 소음 시각은 균등 분배로
     * 재구성한 근사라, 실제로는 직전이었던 스파이크가 각성 시작보다 살짝 뒤로 찍힐 수 있다.
     */
    private val LOOKAHEAD_WINDOW = 1.minutes

    /** 이 밤의 스파이크 기준(dB) = max([SPIKE_FLOOR_DB], 배경 중앙값 + [SPIKE_ABOVE_BASELINE_DB]). 기록이 없으면 하한. */
    fun spikeThresholdDb(data: ReportContract.ReportData): Float {
        val values = data.environmentHistory.map { it.noise }.filter { it > 0f }.sorted()
        if (values.isEmpty()) return SPIKE_FLOOR_DB
        val median = if (values.size % 2 == 1) values[values.size / 2]
            else (values[values.size / 2 - 1] + values[values.size / 2]) / 2f
        return maxOf(SPIKE_FLOOR_DB, median + SPIKE_ABOVE_BASELINE_DB)
    }

    /** 소음 스파이크와 짝지어진 각성 구간 하나와 그 직전 가장 큰 소음(dB). */
    data class Match(
        val awakeStage: com.somniwave.app.domain.model.SleepStage,
        val noiseDb: Float,
        /** 깨기 전 창(10분 전~1분 뒤) 안에서 기준을 넘은 소음 표본 수. 근거 문장에 쓴다. */
        val spikeCount: Int = 1,
    )

    /**
     * [time] 이 측정 구간(첫 단계 시작 ~ 마지막 단계 끝)의 어디쯤인지 0~1 로. [findMatches] 와 같은
     * 모델(소음 기록을 구간에 균등하게 펼친다)이라, 소음 그래프에서 그 시각의 x 위치를 찾는 데 쓴다.
     * 단계 기록이 없거나 구간 밖이면 null.
     */
    fun sessionFraction(data: ReportContract.ReportData, time: LocalDateTime): Float? {
        val first = data.stageTimeline.firstOrNull() ?: return null
        val last = data.stageTimeline.last()
        val tz = TimeZone.currentSystemDefault()
        val start = first.startTime.toInstant(tz)
        val end = last.startTime.toInstant(tz) + last.duration
        val span = end - start
        if (span <= kotlin.time.Duration.ZERO) return null
        val fraction = ((time.toInstant(tz) - start) / span).toFloat()
        return fraction.takeIf { it in 0f..1f }
    }

    /**
     * 수면 중(입면 지연 구간 제외) AWAKE 구간 중, 시작 직전에 소음 스파이크가 있었던 것들을 찾는다.
     * 같은 각성 구간은 가장 큰 스파이크 하나만 매칭한다.
     */
    fun findMatches(data: ReportContract.ReportData): List<Match> {
        if (data.environmentHistory.isEmpty() || data.stageTimeline.size < 2) return emptyList()

        val tz = TimeZone.currentSystemDefault()
        val sessionStart = data.stageTimeline.first().startTime.toInstant(tz)

        val lastStage = data.stageTimeline.last()
        val sessionEndInstant = lastStage.startTime.toInstant(tz) + lastStage.duration
        val totalSpan = sessionEndInstant - sessionStart
        if (totalSpan <= kotlin.time.Duration.ZERO) return emptyList()

        val threshold = spikeThresholdDb(data)

        // 소음 기록 하나당 재구성된 근사 시각 — 측정 구간에 균등하게 펼쳐 넣는다.
        val noiseTimestamps = data.environmentHistory.mapIndexed { index, snapshot ->
            val fraction = if (data.environmentHistory.size == 1) 0.0
                else index.toDouble() / (data.environmentHistory.size - 1)
            // 30초 평균이 짧은 소리(문 닫힘 등)를 묽히지 않게 구간 최댓값으로 스파이크를 본다.
            (sessionStart + totalSpan * fraction) to (snapshot.peak ?: snapshot.noise)
        }

        // 맨 앞 AWAKE는 입면 지연(아직 잠들기 전)이라 "각성"이 아니다 — 두 번째 구간부터만 본다.
        // 30초 조각으로 이어진 AWAKE 는 한 번 깬 것이다 — 연속 구간의 첫 조각만 본다(깬 횟수가 부풀지 않게).
        var sleepStarted = false
        var previousWasAwake = false
        val matches = mutableListOf<Match>()
        for (stage in data.stageTimeline) {
            if (stage.type != SleepStageType.AWAKE) {
                sleepStarted = true
                previousWasAwake = false
                continue
            }
            val continuesAwake = previousWasAwake
            previousWasAwake = true
            if (!sleepStarted) continue // 아직 입면 전
            if (continuesAwake) continue

            val stageStart = stage.startTime.toInstant(tz)
            val windowStart = stageStart - LOOKBACK_WINDOW
            val windowEnd = stageStart + LOOKAHEAD_WINDOW
            val spikesBefore = noiseTimestamps.filter { (t, noise) ->
                t in windowStart..windowEnd && noise >= threshold
            }
            val loudest = spikesBefore.maxByOrNull { it.second }
            if (loudest != null) {
                matches += Match(awakeStage = stage, noiseDb = loudest.second, spikeCount = spikesBefore.size)
            }
        }
        return matches
    }
}
