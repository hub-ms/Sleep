package com.soundsleeper.app.util

import kotlinx.datetime.LocalDateTime
import com.soundsleeper.app.enum_.SleepStageType
import com.soundsleeper.app.ui.report.ReportContract
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.time.Duration.Companion.minutes

/**
 * 같은 밤 안에서 "소음이 각성을 일으켰는가"를 근사적으로 짚어낸다.
 *
 * [ReportContract.ReportData.environmentHistory]는 녹음 당시의 타임스탬프를 들고 있지 않다
 * (세션 저장 시 [com.soundsleeper.app.domain.model.EnvironmentFeature]를 스냅샷(소음값만)으로
 * 줄여서 넣기 때문— [com.soundsleeper.app.data.sleep.SleepSessionFactory] 참고). 대신 이 기록은
 * 측정 내내 일정 주기(약 1분)로 쌓이므로, 취침~기상 구간에 균등하게 펼쳐 넣으면 각 소음값이
 * "대략 몇 시쯘" 찍혔는지 재구성할 수 있다. 분 단위 정밀도까지는 보장하지 못하므로, 호출부는
 * 정확한 시각이 아니라 "그 각성 직전"이라는 근사적 사실만 사용자에게 전달해야 한다.
 */
object NoiseAwakeningCorrelator {
    /** 이 값(dB) 이상이면 "소음 스파이크"로 본다 — [SleepAdviceAnalyzer]의 소음 기준과 동일. */
    const val SPIKE_THRESHOLD_DB = 45f

    /** 각성 시작 시각으로부터 이만큼 전까지의 소음 스파이크를 "원인일 수 있다"고 본다. */
    private val LOOKBACK_WINDOW = 10.minutes

    /** 소음 스파이크와 짝지어진 각성 구간 하나와 그 직전 가장 큰 소음(dB). */
    data class Match(
        val awakeStage: com.soundsleeper.app.domain.model.SleepStage,
        val noiseDb: Float,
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

        // 소음 기록 하나당 재구성된 근사 시각 — 측정 구간에 균등하게 펼쳐 넣는다.
        val noiseTimestamps = data.environmentHistory.mapIndexed { index, snapshot ->
            val fraction = if (data.environmentHistory.size == 1) 0.0
                else index.toDouble() / (data.environmentHistory.size - 1)
            (sessionStart + totalSpan * fraction) to snapshot.noise
        }

        // 맨 앞 AWAKE는 입면 지연(아직 잠들기 전)이라 "각성"이 아니다 — 두 번째 구간부터만 본다.
        var sleepStarted = false
        val matches = mutableListOf<Match>()
        for (stage in data.stageTimeline) {
            if (stage.type != SleepStageType.AWAKE) {
                sleepStarted = true
                continue
            }
            if (!sleepStarted) continue // 아직 입면 전

            val stageStart = stage.startTime.toInstant(tz)
            val windowStart = stageStart - LOOKBACK_WINDOW
            val spikesBefore = noiseTimestamps.filter { (t, noise) ->
                t in windowStart..stageStart && noise >= SPIKE_THRESHOLD_DB
            }
            val loudest = spikesBefore.maxByOrNull { it.second }
            if (loudest != null) {
                matches += Match(awakeStage = stage, noiseDb = loudest.second)
            }
        }
        return matches
    }
}
