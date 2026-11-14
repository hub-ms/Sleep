package com.soundsleeper.app.util

import com.soundsleeper.app.util.ChartUtil.chunkedAverageOrNull
import com.soundsleeper.app.util.ChartUtil.trimAndInterpolateGaps
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 소음 그래프의 축 계산.
 *
 * 이 파일은 회귀 방지가 목적이다. 눈금 라벨과 곡선이 **서로 다른 범위**를 쓰던 버그 때문에
 * 조용한 밤이면 거의 항상 눈금과 선이 어긋나 보였다.
 */
class ChartUtilTest {

    @Test
    fun `라벨과 곡선이 같은 범위를 쓴다`() {
        val values = listOf(31.2f, 33.8f, 32.1f)
        val (lower, upper) = ChartUtil.noiseAxisBounds(values)
        val labels = ChartUtil.generateYLabels(inputNoises = values)

        // 라벨의 양 끝이 곧 축의 양 끝이어야 한다.
        assertEquals(lower.toInt().toString(), labels.first())
        assertEquals(upper.toInt().toString(), labels.last())
    }

    @Test
    fun `편차가 거의 없는 밤에도 축이 최소 폭을 갖는다`() {
        // 10분 평균을 쓰면 값의 폭이 1dB 도 안 되는 일이 흔하다. 그대로 쓰면 눈금이
        // 전부 같은 숫자가 되고 곡선은 잡음을 화면 전체로 확대해 보여준다.
        val (lower, upper) = ChartUtil.noiseAxisBounds(listOf(32.0f, 32.3f))
        assertTrue(upper - lower >= 4f, "최소 폭 4dB 를 보장해야 한다: $lower~$upper")
    }

    @Test
    fun `눈금 숫자가 균등 간격이다`() {
        // 정수 나눗셈으로 계산하던 시절에는 31,33,36,38,41(간격 2,3,2,3)이
        // 균등 간격 눈금 위에 찍혀 축이 비선형으로 읽혔다.
        val labels = ChartUtil.generateYLabels(inputNoises = listOf(31f, 41f))
            .map { it.toInt() }
        val gaps = labels.zipWithNext { a, b -> b - a }.toSet()
        assertEquals(1, gaps.size, "간격이 제각각이다: $labels")
    }

    @Test
    fun `빈 입력에도 축이 무너지지 않는다`() {
        val (lower, upper) = ChartUtil.noiseAxisBounds(emptyList())
        assertTrue(upper > lower)
    }

    @Test
    fun `측정값이 없는 버킷은 null 이 된다`() {
        // 0f 는 "마이크가 아무것도 못 줬다"는 센티넬이다. 실제 dB 는 30 아래로 내려가지 않는다.
        val buckets = listOf(0f, 0f).chunkedAverageOrNull(bucketSize = 2)
        assertEquals(listOf<Float?>(null), buckets)
    }

    @Test
    fun `유효한 값만 평균 낸다`() {
        val buckets = listOf(30f, 0f, 40f, 0f).chunkedAverageOrNull(bucketSize = 4)
        assertEquals(listOf<Float?>(35f), buckets)
    }

    @Test
    fun `앞뒤 빈 구간은 잘라내고 가운데 구멍은 보간한다`() {
        val result = listOf<Float?>(null, 30f, null, null, 36f, null).trimAndInterpolateGaps()
        assertEquals(listOf(30f, 32f, 34f, 36f), result)
    }

    @Test
    fun `전부 비어 있으면 빈 목록 - 그래프 대신 안내 문구가 떠야 한다`() {
        assertEquals(emptyList(), listOf<Float?>(null, null).trimAndInterpolateGaps())
    }

    // ── calculateTimeRange / calculateLatencyMinutesRange ──────────────

    @Test
    fun `calculateTimeRange는 입력이 비면 기본 범위(0~900)를 쓴다`() {
        assertEquals(0 to 900, ChartUtil.calculateTimeRange(emptyList()))
    }

    @Test
    fun `calculateTimeRange는 BASE_HOUR(21시) 기준 경과분으로 변환해 5분 단위로 스냅한다`() {
        // 21:00 -> 0분, 06:00(다음날) -> (6+3)*60 = 540분
        val range = ChartUtil.calculateTimeRange(
            listOf(LocalDateTime(2026, 1, 1, 21, 0), LocalDateTime(2026, 1, 2, 6, 0))
        )
        assertEquals(0 to 540, range)
    }

    @Test
    fun `calculateLatencyMinutesRange는 입력이 비면 기본 범위(0~60)를 쓴다`() {
        assertEquals(0 to 60, ChartUtil.calculateLatencyMinutesRange(emptyList()))
    }

    @Test
    fun `calculateLatencyMinutesRange는 5분 단위로 스냅하고 최대폭 최소 10분을 보장한다`() {
        assertEquals(10 to 40, ChartUtil.calculateLatencyMinutesRange(listOf(12.0, 37.0)))
        // 최소~최대 폭이 10분 미만이면 10분으로 보장된다.
        assertEquals(0 to 10, ChartUtil.calculateLatencyMinutesRange(listOf(2.0, 3.0)))
    }

    // ── timeToY / scoreToY ──────────────────────────────────────────────

    @Test
    fun `timeToY는 범위의 시작을 차트 맨 아래(chartHeight)로, 끝을 맨 위(0)로 매핑한다`() {
        val inputTimes = listOf(LocalDateTime(2026, 1, 1, 21, 0), LocalDateTime(2026, 1, 2, 6, 0))

        assertEquals(100f, ChartUtil.timeToY(100f, LocalDateTime(2026, 1, 1, 21, 0), inputTimes))
        assertEquals(0f, ChartUtil.timeToY(100f, LocalDateTime(2026, 1, 2, 6, 0), inputTimes))
        // 정확히 중간(270분/540분 = 0.5) -> 21:00 + 4시간30분 = 01:30
        assertEquals(50f, ChartUtil.timeToY(100f, LocalDateTime(2026, 1, 2, 1, 30), inputTimes))
    }

    @Test
    fun `scoreToY는 0~100 밖의 점수도 0~chartHeight로 클램프한다`() {
        assertEquals(0f, ChartUtil.scoreToY(100f, 100))
        assertEquals(100f, ChartUtil.scoreToY(100f, 0))
        assertEquals(50f, ChartUtil.scoreToY(100f, 50))
        assertEquals(0f, ChartUtil.scoreToY(100f, 150), "100 초과는 100으로 클램프")
        assertEquals(100f, ChartUtil.scoreToY(100f, -10), "0 미만은 0으로 클램프")
    }
}
