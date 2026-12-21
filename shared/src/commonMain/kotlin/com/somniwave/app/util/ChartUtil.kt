package com.somniwave.app.util

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.format
import kotlinx.datetime.format.char
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** 리포트 그래프의 좌표 계산 도우미. 수면 시각 축은 밤 21시를 0분으로 놓고 다음 날 정오까지를 기본 범위로 쓴다. */
object ChartUtil {
    private const val BASE_HOUR = 21
    // AndroidTrackingManager.flushPendingNoiseMinute() writes one Leq point per 60 seconds.
    private const val SAMPLE_INTERVAL_SECONDS = 60

    private const val NOISE_BUCKET_MINUTES = 10

    private const val NOISE_BUCKET_SAMPLE_COUNT = NOISE_BUCKET_MINUTES * 60 / SAMPLE_INTERVAL_SECONDS

    /** 소음 Y축 눈금 칸 수(라벨은 +1 개). */
    const val NOISE_AXIS_STEPS = 4

    /** 소음 그래프에서 위험(error 색)으로 바뀌는 기준. 풀이 문구의 권장치 45dB 와 같다. */
    const val NOISE_RISK_DB = 45f

    /** 기준선 위아래로 이만큼(dB)은 두 색을 부드럽게 섞는다. */
    const val NOISE_RISK_BLEND_DB = 3f
    /**
     * 소음 Y축의 최소 폭(dB).
     *
     * 조용한 밤은 10분 평균의 편차가 1dB 도 안 돼서, 범위를 그대로 쓰면 눈금이 전부 같은
     * 숫자가 되고 곡선은 잡음 수준의 흔들림을 화면 전체로 확대해 보여준다.
     */
    private const val MIN_NOISE_AXIS_SPAN = 4f
    private val TIME_FORMATTER = LocalTime.Format {
        hour()          // 시 (2자리 자동으로 맞춰짐)
        char(':')       // 구분자
        minute()        // 분 (2자리 자동으로 맞춰짐)
    }

    /** 시각을 21시 기준 경과 분으로 바꾼다(자정을 넘긴 시각은 24시간을 더한다). */
    private fun timeToRelativeMinutes(time: LocalDateTime): Int {
        return if (time.hour >= BASE_HOUR) {
            (time.hour - BASE_HOUR) * 60 + time.minute
        } else {
            (time.hour + (24 - BASE_HOUR)) * 60 + time.minute
        }
    }
    /** 21시 기준 경과 분을 "HH:mm" 라벨로 되돌린다. */
    private fun relativeMinutesToTimeString(relativeMinutes: Int): String {
        val rawHour = (BASE_HOUR + relativeMinutes / 60) % 24
        val minute = relativeMinutes % 60
        return LocalTime(rawHour, minute).format(TIME_FORMATTER)
    }
    /** 주어진 시각들을 모두 담는 Y축 범위(21시 기준 분, 5분 단위로 맞춘다). 비어 있으면 21:00~12:00. */
    fun calculateTimeRange(inputTimes: List<LocalDateTime>): Pair<Int, Int> {
        if (inputTimes.isEmpty()) return Pair(0, 900) // 기본 범위 (21:00 ~ 12:00 = 15시간)

        val minutesList = inputTimes.map { timeToRelativeMinutes(it) }
        val minMin = minutesList.minOrNull() ?: 0
        val maxMin = minutesList.maxOrNull() ?: 1440

        val snappedMin = (floor(minMin / 5f) * 5).toInt()
        val snappedMax = (ceil(maxMin / 5f) * 5).toInt()

        return Pair(max(0, snappedMin), min(1440, snappedMax))
    }
    /** 입면 지연 그래프의 Y축 범위(분, 5분 단위, 최소 상한 10분). 비어 있으면 0~60분. */
    fun calculateLatencyMinutesRange(inputLatencyMinutes: List<Double>): Pair<Int, Int> {
        if (inputLatencyMinutes.isEmpty()) return Pair(0, 60)

        val minLatency = inputLatencyMinutes.min().toInt()
        val maxLatency = inputLatencyMinutes.max().toInt()

        val snappedMin = (floor(minLatency / 5f) * 5).toInt()
        val snappedMax = (ceil(maxLatency / 5f) * 5).toInt()

        return Pair(max(0, snappedMin), max(10, snappedMax))
    }
    /** 넘겨준 데이터 종류(시각·소음·입면 지연)에 맞는 Y축 눈금 라벨을 만든다. */
    fun generateYLabels(
        inputTimes: List<LocalDateTime> = emptyList(),
        inputNoises: List<Float> = emptyList(),
        inputLatencyMinutes: List<Double> = emptyList(),
        // 🐛 버그 수정: 분(分) 단위만 썼더니 60분이 넘으면 "135분"처럼 어색하게 보였다.
        // 기본값은 기존 동작(한국어 "분") 그대로 두고, 호출부가 현지화된 단위 문자열을
        // 넘기면 그걸 쓴다.
        hourUnit: String = "시간",
        minuteUnit: String = "분",
    ): List<String> = when {
        inputTimes.isNotEmpty() -> {
            val (minBound, maxBound) = calculateTimeRange(inputTimes)
            listOf(relativeMinutesToTimeString(minBound), relativeMinutesToTimeString(maxBound))
        }
        inputNoises.isNotEmpty() -> {
            val (lower, upper) = noiseAxisBounds(inputNoises)
            // 정수 나눗셈으로 계산하던 시절에는 lower=31, upper=41 일 때
            // 31,33,36,38,41(간격 2,3,2,3)이 **균등 간격** 눈금 위에 찍혀 축이 비선형으로
            // 읽혔다. 실수로 나눈 뒤 반올림한다.
            (0..NOISE_AXIS_STEPS).map { i ->
                (lower + (upper - lower) * i / NOISE_AXIS_STEPS).roundToInt().toString()
            }
        }
        inputLatencyMinutes.isNotEmpty() -> {
            val (minBound, maxBound) = calculateLatencyMinutesRange(inputLatencyMinutes)
            listOf(
                formatMinutesLabel(minBound, hourUnit, minuteUnit),
                formatMinutesLabel(maxBound, hourUnit, minuteUnit)
            )
        }
        else -> listOf("0", "25", "50", "75", "100")
    }

    /** 분을 60 넘으면 "N시간M분", 아니면 "N분"으로. [DateTimeUtil.formatSleepDurationFromMillis]와 같은 규칙. */
    private fun formatMinutesLabel(totalMinutes: Int, hourUnit: String, minuteUnit: String): String {
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return if (hours == 0) "$minutes$minuteUnit" else "$hours$hourUnit $minutes$minuteUnit"
    }
    /**
     * 소음 그래프의 Y축 범위. **눈금 라벨과 곡선이 반드시 이 값을 함께 써야 한다.**
     *
     * 예전에는 라벨만 최소 폭 4dB 를 보장하고(`coerceAtLeast(lower + 4)`) 곡선은 실제
     * min~max 를 그대로 썼다. 야간 소음 편차는 보통 4dB 미만이라 거의 매번 둘의 스케일이
     * 달라졌고, 눈금선과 선의 높이가 서로 맞지 않는 것처럼 보였다.
     */
    fun noiseAxisBounds(values: List<Float>): Pair<Float, Float> {
        if (values.isEmpty()) return 0f to MIN_NOISE_AXIS_SPAN
        val lower = floor(values.min())
        val rawSpan = max(ceil(values.max()) - lower, MIN_NOISE_AXIS_SPAN)
        // 폭을 눈금 칸 수의 배수로 올림한다. 이렇게 하지 않으면 칸 하나가 2.5dB 같은
        // 소수가 되고, 라벨을 정수로 반올림하는 순간 31,34,36,39,41 처럼 간격이 다시
        // 들쭉날쭉해진다(균등 간격 눈금 위에 불균등한 숫자가 찍힌다).
        val span = ceil(rawSpan / NOISE_AXIS_STEPS) * NOISE_AXIS_STEPS
        return lower to lower + span
    }

    /** 시각을 그래프 높이 안의 Y 좌표로 바꾼다(위가 이른 시각). */
    fun timeToY(chartHeight: Float, time: LocalDateTime, inputTimes: List<LocalDateTime>): Float {
        val (minBound, maxBound) = calculateTimeRange(inputTimes)
        val range = (maxBound - minBound).coerceAtLeast(1)
        val currentMins = timeToRelativeMinutes(time)

        val clampedMins = currentMins.coerceIn(minBound, maxBound)
        val ratio = (clampedMins - minBound).toFloat() / range.toFloat()
        return chartHeight * (1f - ratio)
    }
    /** 수면 점수(0~100)를 Y 좌표로 바꾼다(위가 100점). */
    fun scoreToY(chartHeight: Float, score: Int): Float {
        val clampedScore = score.coerceIn(0, 100)
        return chartHeight * (1f - clampedScore / 100f)
    }
    /** 소음 표본을 [bucketSize]개씩 묶어 산술평균한다. 0 이하(측정 안 됨)는 빼고, 유효값이 없는 묶음은 null. */
    fun List<Float>.chunkedAverageOrNull(
        bucketSize: Int = NOISE_BUCKET_SAMPLE_COUNT,
    ): List<Float?> {
        require(bucketSize > 0) { "bucketSize must be positive but was $bucketSize" }
        return chunked(bucketSize).map { bucket ->
            val valid = bucket.filter { it > 0f }
            if (valid.isEmpty()) null else valid.sum() / valid.size
        }
    }

    /** dB 표본을 에너지 평균(Leq)으로 묶는다. 소음 그래프도 요약 평균과 같은 물리량을 사용한다. */
    fun List<Float>.chunkedLeqOrNull(
        bucketSize: Int = NOISE_BUCKET_SAMPLE_COUNT,
    ): List<Float?> {
        require(bucketSize > 0) { "bucketSize must be positive but was $bucketSize" }
        return chunked(bucketSize).map { bucket ->
            NoiseLevel.leq(bucket.filter { it > 0f })
        }
    }
    /**
     * 측정 구간 안의 위치([sessionFraction], 0~1)를 소음 그래프 위 가로 위치(0~1)로 바꾼다.
     *
     * 그래프는 원 표본 [rawSampleCount]개를 [bucketSize]개씩 묶은 평균점을 0..(점 개수-1) 칸에 찍고,
     * 앞쪽에서 값이 없던 묶음 [leadingTrimmedBuckets]개를 잘라 낸다. 같은 변환을 거꾸로 적용한다.
     * 잘려 나간 앞뒤 구간에 떨어지면 null.
     */
    fun noisePlotFraction(
        sessionFraction: Float,
        rawSampleCount: Int,
        leadingTrimmedBuckets: Int,
        plottedPointCount: Int,
        bucketSize: Int = NOISE_BUCKET_SAMPLE_COUNT,
    ): Float? {
        if (rawSampleCount <= 0 || plottedPointCount <= 0 || bucketSize <= 0) return null
        if (plottedPointCount == 1) return 0.5f
        val rawIndex = sessionFraction.coerceIn(0f, 1f) * (rawSampleCount - 1)
        val pointIndex = rawIndex / bucketSize - leadingTrimmedBuckets
        if (pointIndex < -0.5f || pointIndex > plottedPointCount - 0.5f) return null
        return (pointIndex / (plottedPointCount - 1)).coerceIn(0f, 1f)
    }

    /** 앞뒤의 null은 잘라 내고, 가운데 빈 구간은 양옆 값으로 선형 보간해 끊김 없는 곡선용 값으로 만든다. */
    fun List<Float?>.trimAndInterpolateGaps(): List<Float> {
        val trimmed = dropWhile { it == null }.dropLastWhile { it == null }
        if (trimmed.isEmpty()) return emptyList()

        val result = trimmed.toMutableList()
        var i = 0
        while (i < result.size) {
            if (result[i] == null) {
                // 앞뒤를 잘라냈으므로 이 지점의 좌우에는 반드시 유효값이 있다.
                val left = result[i - 1]!!
                var j = i
                while (result[j] == null) j++
                val right = result[j]!!
                val span = j - (i - 1)
                for (k in i until j) {
                    result[k] = left + (right - left) * (k - (i - 1)) / span
                }
                i = j
            }
            i++
        }
        return result.map { it!! }
    }
    /** 점들을 지나며 넘치지 않는(단조) 3차 곡선 경로를 만든다. 값이 실제보다 튀어 보이는 오버슈트를 막는다. */
    fun monotoneCubicPath(points: List<Offset>): Path {
        val path = Path()
        if (points.isEmpty()) return path

        path.moveTo(points[0].x, points[0].y)
        if (points.size == 1) return path

        val n = points.size
        // 구간 기울기
        val slopes = FloatArray(n - 1) { i ->
            val dx = points[i + 1].x - points[i].x
            if (dx == 0f) 0f else (points[i + 1].y - points[i].y) / dx
        }

        // 각 점의 접선 기울기 초기값
        val tangents = FloatArray(n)
        tangents[0] = slopes[0]
        tangents[n - 1] = slopes[n - 2]
        for (i in 1 until n - 1) {
            tangents[i] = if (slopes[i - 1] * slopes[i] <= 0f) 0f else (slopes[i - 1] + slopes[i]) / 2f
        }

        // 단조성 보정
        for (i in 0 until n - 1) {
            if (slopes[i] == 0f) {
                tangents[i] = 0f
                tangents[i + 1] = 0f
                continue
            }
            val alpha = tangents[i] / slopes[i]
            val beta = tangents[i + 1] / slopes[i]
            if (alpha < 0f) tangents[i] = 0f
            if (beta < 0f) tangents[i + 1] = 0f
            val magnitude = alpha * alpha + beta * beta
            if (magnitude > 9f) {
                val tau = 3f / sqrt(magnitude)
                tangents[i] = tau * alpha * slopes[i]
                tangents[i + 1] = tau * beta * slopes[i]
            }
        }

        for (i in 0 until n - 1) {
            val dx = points[i + 1].x - points[i].x
            path.cubicTo(
                points[i].x + dx / 3f, points[i].y + tangents[i] * dx / 3f,
                points[i + 1].x - dx / 3f, points[i + 1].y - tangents[i + 1] * dx / 3f,
                points[i + 1].x, points[i + 1].y
            )
        }
        return path
    }
}