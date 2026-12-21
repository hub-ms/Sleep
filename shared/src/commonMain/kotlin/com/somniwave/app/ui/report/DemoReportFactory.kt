package com.somniwave.app.ui.report

import com.somniwave.app.domain.model.SleepSession
import com.somniwave.app.data.sleep.SleepStatisticsCalculator
import kotlin.math.roundToInt
import kotlinx.datetime.minus
import kotlinx.datetime.DateTimeUnit
import com.somniwave.app.domain.model.EnvironmentFeature
import com.somniwave.app.domain.model.SleepStage
import com.somniwave.app.domain.model.User
import com.somniwave.app.enum_.SleepStageType
import com.somniwave.app.util.IdGenerator.generateSessionId
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.random.Random
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * 온보딩 설문 답변을 데모 리포트에 반영하기 위한 가중치.
 *
 * 설문 답은 예전에는 저장만 되고 아무 데도 쓰이지 않았다(`PreferencesKeys.Onboarding`
 * 주석 참고). [severityBias]가 높을수록 [generateRawSleepMetrics]/[generateNoiseMetrics]의
 * good/moderate/poor 가중 분기에서 good 쪽 비중이 줄어든다. force* 플래그는 설문에서 해당
 * 항목을 직접 선택했을 때 그 증상이 데모에도 반드시 드러나도록 강제한다.
 */
data class DemoProfileBias(
    val severityBias: Int = 0,
    val forceLongLatency: Boolean = false,
    val forceFrequentWaking: Boolean = false,
    val forceSnoring: Boolean = false,
    val targetMinutes: Double = 480.0,
)

/** 실제 측정 세션이 없는 사용자/기간에 리포트 화면이 보여줄 그럴듯한 데모 데이터를 만드는 팩토리. */
object DemoReportFactory {
    /**
     * 온보딩 설문 답변(질문 key → 선택한 선택지 key 집합)을 [DemoProfileBias]로 변환한다.
     * `sleep_concern`에 고른 항목이 많을수록(불편함이 많을수록) 데모 리포트가 더 나쁜 쪽으로
     * 기울고, `sleep_goal`은 데모의 목표 수면시간에 직접 반영된다.
     */
    fun resolveProfileBias(answers: Map<String, Set<String>>): DemoProfileBias {
        val concerns = answers["sleep_concern"].orEmpty()
        val severityBias = when (concerns.size) {
            0 -> 0
            1 -> 10
            2 -> 20
            else -> 30
        }
        val targetMinutes = when (answers["sleep_goal"]?.firstOrNull()) {
            "under_6h" -> 360.0
            "6_7h" -> 390.0
            "7_8h" -> 450.0
            "over_8h" -> 510.0
            else -> 480.0
        }
        return DemoProfileBias(
            severityBias = severityBias,
            forceLongLatency = "sleep_latency" in concerns,
            forceFrequentWaking = "frequent_waking" in concerns,
            forceSnoring = "noise_sensitive" in concerns || "snoring" in concerns,
            targetMinutes = targetMinutes,
        )
    }

    /**
     * 하루치 데모 리포트를 만든다. (userId, targetDate)로 시드를 고정해, 같은 날짜를 다시 요청해도
     * 항상 같은 데모 데이터가 나오게 한다(화면을 오갈 때 값이 바뀌어 보이지 않도록).
     */
    fun createPreviewData(
        userId: Long,
        targetDate: LocalDate,
        targetMinutes: Double = 480.0,
        bias: DemoProfileBias = DemoProfileBias(),
    ): ReportContract.ReportData {
        val seed = userId.hashCode() + targetDate.toEpochDays()
        val random = Random(seed)

        val rawMetrics = generateRawSleepMetrics(random, bias)

        val (bedTime, wakeTime, sleepMinutes) = calculateConstrainedSleepTimes(targetDate, rawMetrics.totalInBed, rawMetrics.latency, rawMetrics.awake, random)

        val scaleRatio = if (sleepMinutes < rawMetrics.totalInBed) sleepMinutes / rawMetrics.totalInBed else 1.0
        val awakeMinutes = rawMetrics.awake * scaleRatio
        val lightMinutes = rawMetrics.light * scaleRatio
        val deepMinutes = rawMetrics.deep * scaleRatio
        val remMinutes = rawMetrics.rem * scaleRatio

        val stageTimeline = generateTimelineMatchedWithDurations(
            baseStart = bedTime,
            latencyMinutes = rawMetrics.latency,
            awakeMax = awakeMinutes,
            lightMax = lightMinutes,
            deepMax = deepMinutes,
            remMax = remMinutes,
            random = random
        )

        val (avgNoise, isNoiseDanger) = generateNoiseMetrics(random, bias)

        val environmentHistory = generateEnvironmentHistory(
            timeline = stageTimeline,
            avgNoise = avgNoise,
            random = random
        )


        // 깬 횟수는 만든 단계 타임라인에서 센다 — 요약 숫자와 "깬 순간" 목록 개수가 어긋나지 않게.
        val wakeCount = countAwakenings(stageTimeline)

        // 예시 점수는 그날 지표에서 낸다(침대에 있던 시간 대비 잠든 비율·잠들기까지·깊은 잠·깬 횟수).
        // 🐛 바로 전에는 "수면 효율 = 잠든 시간 / 단계 합"으로 냈는데, 데모의 단계 시간이 잠든 시간에 맞춰
        // 줄여져 있어 그 비율이 언제나 100이었다(캘린더 점이 전부 "훌륭함"). 지표와 맞물리면서 고르게 퍼지게 한다.
        val sleepScore = demoScore(
            sleepMinutes = sleepMinutes,
            inBedMinutes = (wakeTime.toInstant(TimeZone.currentSystemDefault()) -
                bedTime.toInstant(TimeZone.currentSystemDefault())).inWholeMinutes.toDouble(),
            latencyMinutes = rawMetrics.latency,
            deepMinutes = deepMinutes,
            wakeCount = wakeCount,
            jitter = random.nextInt(-4, 5),
        )

        return ReportContract.ReportData(
            sessionId = generateSessionId(user = User.AuthInfo.Guest),
            bedTime = bedTime,
            wakeTime = wakeTime,
            sleepScore = sleepScore,
            sleepLatencyMinutes = rawMetrics.latency,
            environmentHistory = environmentHistory,
            awakeMinutes = awakeMinutes,
            lightMinutes = lightMinutes,
            deepMinutes = deepMinutes,
            remMinutes = remMinutes,
            sleepMinutes = sleepMinutes,
            targetMinutes = targetMinutes,
            stageTimeline = stageTimeline,
            wakeCount = wakeCount,
            avgNoise = avgNoise,
            isNoiseDanger = isNoiseDanger,
            dailyBedTimes = mapOf(targetDate to bedTime),
            dailyWakeTimes = mapOf(targetDate to wakeTime),
            dailySleepMinutes = mapOf(targetDate to sleepMinutes),
            dailyScores = mapOf(targetDate to sleepScore),
            dailySleepLatencyMinutes = mapOf(targetDate to rawMetrics.latency),
            dailyWakeCounts = mapOf(targetDate to wakeCount),
            dailyAvgNoises = mapOf(targetDate to avgNoise),
            dailyDeepMinutes = mapOf(targetDate to deepMinutes),
            totalWakeCount = wakeCount,
        )
    }
    /** 잠든 뒤 이어진 AWAKE 구간의 수(연속된 30초 조각은 한 번으로 센다). */
    internal fun countAwakenings(timeline: List<SleepStage>): Int {
        var sleepStarted = false
        var previousWasAwake = false
        var count = 0
        for (stage in timeline) {
            if (stage.type != SleepStageType.AWAKE) {
                sleepStarted = true
                previousWasAwake = false
                continue
            }
            if (sleepStarted && !previousWasAwake) count++
            previousWasAwake = true
        }
        return count
    }

    /** 데모 리포트용으로 뽑은 단계별 시간·입면 지연·각성 횟수. */
    private data class RawSleepMetrics(
        val awake: Double,
        val light: Double,
        val deep: Double,
        val rem: Double,
        val latency: Double,
        val wakeCount: Int
    ) {
        val totalInBed: Double get() = awake + light + deep + rem
    }
    /** 날짜를 시드로 삼아 그럴듯한 하룻밤 수치를 만든다(같은 날짜는 늘 같은 값). */
    private fun generateRawSleepMetrics(
        random: Random,
        bias: DemoProfileBias = DemoProfileBias(),
    ): RawSleepMetrics {
        val baseAwake = random.nextInt(18, 25).toDouble()
        val baseLight = random.nextInt(180, 241).toDouble()
        val baseDeep = random.nextInt(72, 97).toDouble()
        val baseRem = random.nextInt(90, 121).toDouble()
        val baseWakeCount = random.nextInt(0, 3)

        // 설문에서 "잠들기까지 오래 걸려요"를 골랐으면 데모에도 긴 잠들기 시간이 반드시 드러나게 한다.
        val latency = if (bias.forceLongLatency) {
            random.nextInt(45, 91).toDouble()
        } else {
            when (random.nextInt(100)) {
                in 0..74   -> random.nextInt(6, 21).toDouble()
                in 75..79  -> random.nextInt(21, 41).toDouble()
                in 80..89  -> random.nextInt(45, 91).toDouble()
                else -> {
                    if (random.nextBoolean())
                        random.nextInt(0, 6).toDouble()
                    else
                        random.nextInt(41, 46).toDouble()
                }
            }
        }

        // severityBias만큼 good(0) 구간을 줄이고 poor(2) 구간을 늘려, 설문에서 고른 불편함이
        // 많을수록 데모 리포트가 더 나쁜 쪽으로 기울게 한다. "자주 깨요"를 골랐으면 moderate/poor를
        // 강제해 깨는 횟수가 반드시 늘어나게 한다.
        val goodCutoff = (69 - bias.severityBias).coerceAtLeast(0)
        val moderateCutoff = (89 - bias.severityBias).coerceAtLeast(goodCutoff)
        val profile = when {
            bias.forceFrequentWaking -> if (bias.severityBias >= 20) 2 else 1
            else -> when (random.nextInt(100)) {
                in 0..goodCutoff -> 0
                in (goodCutoff + 1)..moderateCutoff -> 1
                else -> 2
            }
        }

        return when (profile) {
            0 -> RawSleepMetrics(
                awake = baseAwake,
                light = baseLight,
                deep = baseDeep,
                rem = baseRem,
                latency = latency,
                wakeCount = baseWakeCount
            )
            1 -> RawSleepMetrics(
                awake = baseAwake * 1.6,
                light = baseLight * 1.05,
                deep = baseDeep * 0.75,
                rem = baseRem * 0.85,
                latency = latency,
                wakeCount = baseWakeCount + random.nextInt(1, 3)
            )
            else -> RawSleepMetrics(
                awake = baseAwake * random.nextDouble(5.0, 8.0),
                light = baseLight * 0.8,
                deep = baseDeep * 0.2,
                rem = baseRem * 0.4,
                latency = latency,
                wakeCount = baseWakeCount + random.nextInt(4, 8)
            )
        }
    }
    /** 취침·기상 시각을 현실적인 범위 안으로 맞춘다. */
    private fun calculateConstrainedSleepTimes(
        targetDate: LocalDate,
        totalInBed: Double,
        latency: Double,
        awake: Double,
        random: Random
    ): Triple<LocalDateTime, LocalDateTime, Double> {
        val tz = TimeZone.currentSystemDefault()
        val baseBedTime = LocalDateTime(targetDate.year, targetDate.month, targetDate.day, 23, 0)
            .toInstant(tz)

        val bedTime = when (random.nextInt(100)) {
            in 0..69 -> baseBedTime.plus(random.nextInt(0, 121).minutes)
            in 70..89 -> baseBedTime.plus(random.nextInt(120, 211).minutes)
            else -> {
                if (random.nextBoolean())
                    baseBedTime.minus(random.nextInt(60, 121).minutes)
                else
                    baseBedTime.plus(random.nextInt(210, 301).minutes)
            }
        }.toLocalDateTime(tz)

        val wakeTime = bedTime.toInstant(tz)
            .plus(totalInBed.minutes).toLocalDateTime(tz)

        val sleepMinutes = (totalInBed - latency - awake).coerceAtLeast(0.0)

        return Triple(bedTime, wakeTime, sleepMinutes)
    }

    /** 데모용 소음 통계를 만든다. */
    private fun generateNoiseMetrics(
        random: Random,
        bias: DemoProfileBias = DemoProfileBias(),
    ): Pair<Float, Boolean> {
        // 설문에서 "코를 골아요"를 골랐으면 소음 위험 구간을 강제한다.
        if (bias.forceSnoring) {
            return Pair(random.nextInt(46, 66).toFloat(), true)
        }
        val goodCutoff = (69 - bias.severityBias).coerceAtLeast(0)
        val moderateCutoff = (89 - bias.severityBias).coerceAtLeast(goodCutoff)
        return when (random.nextInt(100)) {
            in 0..goodCutoff -> Pair(random.nextInt(20, 36).toFloat(), false)
            in (goodCutoff + 1)..moderateCutoff -> Pair(random.nextInt(36, 46).toFloat(), false)
            else -> Pair(random.nextInt(46, 66).toFloat(), true)
        }
    }


    /** 여러 날짜에 대해 [createPreviewData]를 각각 생성한 뒤 일별 맵들을 하나로 합친다(주간/월간 데모 데이터용). */
    fun createRangePreviewData(
        userId: Long,
        dates: List<LocalDate>,
        bias: DemoProfileBias = DemoProfileBias(),
    ): ReportContract.ReportData {
        require(dates.isNotEmpty()) { "dates는 비어있을 수 없습니다." }

        val combinedDailyScores = mutableMapOf<LocalDate, Int>()
        val combinedDailyBedTimes = mutableMapOf<LocalDate, LocalDateTime>()
        val combinedDailyWakeTimes = mutableMapOf<LocalDate, LocalDateTime>()
        val combinedDailySleepMinutes = mutableMapOf<LocalDate, Double>()
        val combinedDailyLatency = mutableMapOf<LocalDate, Double>()
        val combinedDailyWakeCounts = mutableMapOf<LocalDate, Int>()
        val combinedDailyNoises = mutableMapOf<LocalDate, Float>()
        val combinedDailyDeep = mutableMapOf<LocalDate, Double>()

        for (date in dates) {
            val singleDayData = createPreviewData(userId = userId, targetDate = date, targetMinutes = bias.targetMinutes, bias = bias)
            combinedDailyScores[date] = singleDayData.sleepScore
            combinedDailyBedTimes[date] = singleDayData.bedTime
            combinedDailyWakeTimes[date] = singleDayData.wakeTime
            combinedDailySleepMinutes[date] = singleDayData.sleepMinutes
            combinedDailyLatency[date] = singleDayData.sleepLatencyMinutes
            combinedDailyWakeCounts[date] = singleDayData.wakeCount
            combinedDailyNoises[date] = singleDayData.avgNoise
            combinedDailyDeep[date] = singleDayData.deepMinutes
        }

        val baseReport = createPreviewData(userId = userId, targetDate = dates.last(), targetMinutes = bias.targetMinutes, bias = bias)

        return baseReport.copy(
            dailyBedTimes = combinedDailyBedTimes,
            dailyWakeTimes = combinedDailyWakeTimes,
            dailySleepMinutes = combinedDailySleepMinutes,
            dailyScores = combinedDailyScores,
            dailySleepLatencyMinutes = combinedDailyLatency,
            dailyWakeCounts = combinedDailyWakeCounts,
            dailyAvgNoises = combinedDailyNoises,
            // 비교 막대의 "깊은 잠" 행이 예시에서도 보이게 한다(예전엔 비어 있어 행이 빠졌다).
            dailyDeepMinutes = combinedDailyDeep,
        )
    }
    /** 단계별 시간 합계와 맞는 수면 단계 타임라인을 만든다. */
    private fun generateTimelineMatchedWithDurations(
        baseStart: LocalDateTime,
        latencyMinutes: Double,
        awakeMax: Double,
        lightMax: Double,
        deepMax: Double,
        remMax: Double,
        random: Random
    ): List<SleepStage> {
        val timeline = mutableListOf<SleepStage>()
        val tz = TimeZone.currentSystemDefault()
        var currentInstant = baseStart.toInstant(tz)

        var awakeEpochs = (awakeMax * 2).toInt()
        var lightEpochs = (lightMax * 2).toInt()
        var deepEpochs = (deepMax * 2).toInt()
        var remEpochs = (remMax * 2).toInt()

        val latencyEpochs = (latencyMinutes * 2).toInt()
        repeat(latencyEpochs) {
            timeline.add(
                SleepStage(
                    sessionId = generateSessionId(user = User.AuthInfo.Guest),
                    type = SleepStageType.AWAKE,
                    startTime = currentInstant.toLocalDateTime(tz),
                    duration = 30.seconds
                )
            )
            currentInstant = currentInstant.plus(30.seconds)
        }

        if (latencyMinutes > 0) {
            timeline.add(
                SleepStage(
                    sessionId = generateSessionId(user = User.AuthInfo.Guest),
                    type = SleepStageType.AWAKE,
                    startTime = currentInstant.toLocalDateTime(tz),
                    duration = latencyMinutes.minutes
                )
            )
            currentInstant = currentInstant.plus(latencyMinutes.minutes)
        }
        val stageOrder = listOf(
            SleepStageType.AWAKE,
            SleepStageType.LIGHT,
            SleepStageType.DEEP,
            SleepStageType.LIGHT,
            SleepStageType.REM
        )

        // 2. 남은 수면 단계들을 30초(1 Epoch) 단위 블록으로 번갈아가며 배분
        while (awakeEpochs > 0 || lightEpochs > 0 || deepEpochs > 0 || remEpochs > 0) {
            val stageSequence = stageOrder.shuffled(random) // 자연스러운 순서 조율
            for (type in stageSequence) {
                val availableEpochs = when (type) {
                    SleepStageType.AWAKE -> awakeEpochs
                    SleepStageType.LIGHT -> lightEpochs
                    SleepStageType.DEEP -> deepEpochs
                    SleepStageType.REM -> remEpochs
                }

                if (availableEpochs <= 0) continue

                // 연속된 블록 크기 설정 (1~10분 = 2~20개 에포크). 깬 구간은 3~10분으로 잡아, 예시 리포트의
                // "깬 순간"이 몇 번의 뚜렷한 깸으로 보이게 한다(1분짜리 깸이 줄줄이 생기지 않게).
                val minChunk = if (type == SleepStageType.AWAKE) 6 else 2
                val chunkCount = minOf(availableEpochs, random.nextInt(minChunk, 21))

                repeat(chunkCount) {
                    timeline.add(
                        SleepStage(
                            sessionId = generateSessionId(user = User.AuthInfo.Guest),
                            type = type,
                            startTime = currentInstant.toLocalDateTime(tz),
                            duration = 30.seconds
                        )
                    )
                    currentInstant = currentInstant.plus(30.seconds)
                }

                when (type) {
                    SleepStageType.AWAKE -> awakeEpochs -= chunkCount
                    SleepStageType.LIGHT -> lightEpochs -= chunkCount
                    SleepStageType.DEEP -> deepEpochs -= chunkCount
                    SleepStageType.REM -> remEpochs -= chunkCount
                }
            }
        }
        return timeline
    }
    /**
     * 데모용 밤사이 소음 기록. 단계 타임라인과 같은 구간을 30초 간격으로 채워, 리포트가 소음 시각을
     * 재구성할 때([com.somniwave.app.util.NoiseAwakeningCorrelator]) 단계와 정확히 겹치게 한다.
     * 잠든 뒤 깬 구간을 하나 걸러 그 2분 전에 소음 스파이크를 넣어, 예시의 "깬 순간"에 "소음"과
     * "뚜렷한 원인 없음"이 섞여 보이게 한다.
     */
    internal fun generateEnvironmentHistory(
        timeline: List<SleepStage>,
        avgNoise: Float,
        random: Random
    ): List<EnvironmentFeature.Snapshot> {
        if (timeline.isEmpty()) return emptyList()
        val tz = TimeZone.currentSystemDefault()
        val start = timeline.first().startTime.toInstant(tz)
        val end = timeline.last().startTime.toInstant(tz) + timeline.last().duration
        val slotCount = ((end - start).inWholeSeconds / 30).toInt() + 1
        val noise = FloatArray(slotCount) {
            (avgNoise + random.nextDouble(-2.0, 2.0).toFloat()).coerceAtLeast(0f)
        }

        var sleepStarted = false
        var previousWasAwake = false
        var awakeningIndex = 0
        for (stage in timeline) {
            if (stage.type != SleepStageType.AWAKE) {
                sleepStarted = true
                previousWasAwake = false
                continue
            }
            if (sleepStarted && !previousWasAwake) {
                if (awakeningIndex % 2 == 0) {
                    val slot = ((stage.startTime.toInstant(tz) - start).inWholeSeconds / 30).toInt() - DEMO_SPIKE_LEAD_SLOTS
                    if (slot in noise.indices) {
                        noise[slot] = maxOf(avgNoise + 18f, 50f) + random.nextInt(0, 8)
                    }
                }
                awakeningIndex++
            }
            previousWasAwake = true
        }
        return noise.map { EnvironmentFeature.Snapshot(noise = it) }
    }

    /** 데모 소음 스파이크를 깬 시각보다 몇 칸(30초) 앞에 둘지. 4칸 = 2분. */
    private const val DEMO_SPIKE_LEAD_SLOTS = 4

    /**
     * 예시 리포트 점수(30~98). 실제 리포트와 같은 식([SleepStatisticsCalculator.sleepScore])을 쓴다.
     * [jitter] 는 같은 지표라도 날마다 조금씩 다르게 보이게 하는 값.
     */
    internal fun demoScore(
        sleepMinutes: Double,
        inBedMinutes: Double,
        latencyMinutes: Double,
        deepMinutes: Double,
        wakeCount: Int,
        jitter: Int = 0,
    ): Int {
        val rest = (sleepMinutes - deepMinutes).coerceAtLeast(0.0)
        val duration = SleepSession.Duration(
            awakeMinutes = (inBedMinutes - sleepMinutes - latencyMinutes).coerceAtLeast(0.0),
            lightMinutes = rest * 0.7,
            deepMinutes = deepMinutes,
            remMinutes = rest * 0.3,
            targetMinutes = SleepStatisticsCalculator.DEFAULT_TARGET_MINUTES,
            sleepLatencyMinutes = latencyMinutes,
        )
        return (SleepStatisticsCalculator.sleepScore(duration, wakeCount) + jitter).coerceIn(30, 98)
    }
}
