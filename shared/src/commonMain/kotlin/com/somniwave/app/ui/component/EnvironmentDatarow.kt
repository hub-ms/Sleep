package com.somniwave.app.ui.component

import androidx.compose.ui.graphics.PathEffect
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.report_chart_no_data
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.somniwave.app.domain.model.EnvironmentFeature
import com.somniwave.app.enum_.EnvironmentCategory
import com.somniwave.app.ui.home.EnvironmentStatus
import com.somniwave.app.ui.report.AXIS_BOTTOM_INSET
import com.somniwave.app.ui.report.CHART_TOP_PADDING
import com.somniwave.app.ui.report.LABEL_WIDTH
import com.somniwave.app.ui.report.Y_AXIS_PADDING
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.SleepTheme.primary
import com.somniwave.app.util.ChartUtil.chunkedLeqOrNull
import com.somniwave.app.util.ChartUtil.trimAndInterpolateGaps
import com.somniwave.app.util.ChartUtil

/** 환경 그래프에 보여줄 요약 값(평균·최대 소음 등). */
data class EnvironmentValues(
    val noiseAvg: Float = 0f,
    val noiseMax: Float = 0f,
    val noiseMin: Float = 0f,
    val isNoiseDanger: Boolean = false,
    val history: List<EnvironmentFeature.Snapshot> = emptyList()
)

/** 지표 값으로 좋음/보통/나쁨 상태를 정한다. */
@Composable
fun EnvironmentCategory.toStatus(values: EnvironmentValues): EnvironmentStatus = when (this) {
    EnvironmentCategory.NOISE -> EnvironmentStatus(
        primaryColor = when {
            values.noiseAvg == 0f -> SleepTheme.textPrimary
            values.isNoiseDanger -> SleepTheme.warning
            else -> primary
        }
    )
}

/** 밤사이 소음 곡선 그래프(10분 Leq, 빈 구간 보간). */
@Composable
fun EnvironmentChart(
    category: EnvironmentCategory,
    values: EnvironmentValues, // values.history에 전체 데이터 리스트가 있다고 가정
    color: Color,
    labelStyle: TextStyle,
    /**
     * 강조할 시각의 측정 구간 내 위치(0~1, [com.somniwave.app.util.NoiseAwakeningCorrelator.sessionFraction]).
     * 리포트의 "밤사이 깬 순간"을 누르면 그 시각에 점과 세로 점선을 찍는다. null 이면 강조 없음.
     */
    highlightSessionFraction: Float? = null,
    /** 주면 [ChartUtil.NOISE_RISK_DB] 위 구간을 이 색으로, 아래는 [color] 로 그라데이션해 그린다. */
    riskColor: Color? = null,
) {
    // 1분 Leq 표본을 10개씩 묶어 10분 간격으로 표시한다. 원시 표본을 과도하게 단순화하지 않으면서 실제 밤사이 변화를 유지한다.
    // 0(측정값 없음)을 단순히 걸러내던 예전 방식은 센서 공백만큼 x축을 조용히 압축해
    // 시간 축이 실제와 어긋났다. 지금은 끝단 결측만 잘라내고 중간은 보간한다.
    val buckets = remember(category, values.history) {
        when (category) {
            EnvironmentCategory.NOISE -> values.history.map { it.noise }
        }.chunkedLeqOrNull()
    }
    val dataPoints = remember(buckets) { buckets.trimAndInterpolateGaps() }
    // 강조 시각 → 그래프 가로 위치(0~1). 앞쪽에서 잘린 빈 묶음 수만큼 보정한다.
    val highlightPlotFraction = remember(highlightSessionFraction, buckets, dataPoints) {
        highlightSessionFraction?.let { fraction ->
            ChartUtil.noisePlotFraction(
                sessionFraction = fraction,
                rawSampleCount = values.history.size,
                leadingTrimmedBuckets = buckets.indexOfFirst { it != null }.coerceAtLeast(0),
                plottedPointCount = dataPoints.size,
            )
        }
    }
    val highlightColor = SleepTheme.secondary
    val highlightRingColor = SleepTheme.textPrimary

    val environmentGraphYLabels = remember(category, dataPoints) {
        when (category) {
            EnvironmentCategory.NOISE -> ChartUtil.generateYLabels(inputNoises = dataPoints)
        }
    }

    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    var viewportWidthPx by remember { mutableFloatStateOf(0f) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { size -> viewportWidthPx = size.width.toFloat() }
    ) {
        if (viewportWidthPx > 0f && dataPoints.isNotEmpty()) {
            // SleepTimeLineChart(수면 단계 그래프)와 플롯 가로 길이를 맞추기 위해, 왼쪽 라벨 폭(LABEL_WIDTH)
            // 뒤에 Y_AXIS_PADDING만큼의 간격을, 오른쪽 끝에도 동일하게 Y_AXIS_PADDING만큼의 여백을 둔다.
            val usableWidthPx =
                (viewportWidthPx - with(density) { LABEL_WIDTH.toPx() + Y_AXIS_PADDING.toPx() * 2 }).coerceAtLeast(
                    1f
                )
            val stepX = if (dataPoints.size > 1) usableWidthPx / (dataPoints.size - 1) else 0f

            // 눈금 라벨과 **같은** 범위를 쓴다. 각자 계산하던 시절에는 둘이 어긋났다.
            val (axisMin, axisMax) = ChartUtil.noiseAxisBounds(dataPoints)
            val range = (axisMax - axisMin).coerceAtLeast(1f)
            // 예전에는 눈금선 색이 SleepTheme.surface 였는데, 이 차트를 감싼 카드의 배경도
            // 같은 SleepTheme.surface 라 **완전히 같은 색**이었다 — 선이 보일 수가 없었다.
            val dividerColor = ChartStyle.gridColor

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp) // 높이를 조금 키우면 시인성이 좋아집니다.
            ) {
                Canvas(modifier = Modifier.width(LABEL_WIDTH).fillMaxHeight()) {
                    // i = 0 을 size.height 에 두면 맨 아래 숫자의 절반이 캔버스 밖으로 나가
                    // 잘린다. 선 굵기의 절반만큼 띄운다(플롯 캔버스와 같은 기준).
                    val plotBottom = size.height - AXIS_BOTTOM_INSET.toPx()
                    val usableHeight = (plotBottom - CHART_TOP_PADDING.toPx()).coerceAtLeast(1f)
                    val stepY = usableHeight / (environmentGraphYLabels.size - 1).coerceAtLeast(1)

                    environmentGraphYLabels.forEachIndexed { i, label ->
                        val y = plotBottom - i * stepY
                        val measured = textMeasurer.measure(style = labelStyle, text = label)
                        drawText(
                            textLayoutResult = measured,
                            topLeft = Offset(
                                x = (size.width - Y_AXIS_PADDING.toPx() - measured.size.width).coerceAtLeast(
                                    0f
                                ),
                                y = y - measured.size.height / 2f
                            )
                        )
                    }
                }
                Spacer(modifier = Modifier.width(Y_AXIS_PADDING))
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(end = Y_AXIS_PADDING)
                ) {
                    Canvas(
                        modifier = Modifier.fillMaxSize()
                    ) {
                        val plotBottom = size.height - AXIS_BOTTOM_INSET.toPx()
                        val usableHeight =
                            (plotBottom - CHART_TOP_PADDING.toPx()).coerceAtLeast(1f)
                        val stepY =
                            usableHeight / (environmentGraphYLabels.size - 1).coerceAtLeast(1)
                        environmentGraphYLabels.indices.forEach { i ->
                            val y = plotBottom - i * stepY
                            drawLine(
                                color = dividerColor,
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = 1.dp.toPx()
                            )
                        }

                        /** 소음 값을 그래프 Y 좌표로 바꾼다. */
                        fun yFor(value: Float): Float {
                            val normalized = (value - axisMin) / range
                            return plotBottom - (normalized * usableHeight)
                        }

                        // 20분 미만 세션은 10분 버킷이 하나뿐이라 점이 1개다. 그러면
                        // monotoneCubicPath 가 moveTo 만 하고 끝나 **선이 아예 안 그려지는데**
                        // 가드는 통과해서 "데이터 없음" 문구조차 뜨지 않았다. 양 끝에 같은
                        // 값을 놓아 수평선으로 그린다.
                        val points = if (dataPoints.size == 1) {
                            val y = yFor(dataPoints[0])
                            listOf(Offset(0f, y), Offset(size.width, y))
                        } else {
                            dataPoints.mapIndexed { index, value ->
                                Offset(index * stepX, yFor(value))
                            }
                        }
                        // 예전에는 중점을 향해 quadraticTo 로 이어서 실제 데이터 점을 지나지 않았다.
                        // monotone cubic 은 점을 정확히 지나면서 구간 밖으로 튀지 않는다.
                        val path = ChartUtil.monotoneCubicPath(points)
                        val fillPath = Path().apply {
                            addPath(path)
                            if (points.isNotEmpty()) {
                                lineTo(points.last().x, plotBottom)
                                lineTo(points.first().x, plotBottom)
                                close()
                            }
                        }
                        if (riskColor == null) {
                            drawPath(
                                path = fillPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(color.copy(0.2f), Color.Transparent),
                                    startY = CHART_TOP_PADDING.toPx(),
                                    endY = plotBottom
                                )
                            )
                            drawPath(
                                path = path,
                                color = color,
                                style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
                            )
                        } else {
                            // 위험 기준(45dB)보다 높은 곳은 error, 낮은 곳은 primary. 경계 ±3dB 는 섞는다.
                            // 기준이 축 밖이면 위치가 0 또는 1 로 눌려 한 가지 색으로만 그려진다.
                            val height = size.height.coerceAtLeast(1f)
                            val riskTop = (yFor(ChartUtil.NOISE_RISK_DB + ChartUtil.NOISE_RISK_BLEND_DB) / height).coerceIn(0f, 1f)
                            val riskBottom = (yFor(ChartUtil.NOISE_RISK_DB - ChartUtil.NOISE_RISK_BLEND_DB) / height).coerceIn(riskTop, 1f)
                            drawPath(
                                path = fillPath,
                                brush = Brush.verticalGradient(
                                    0f to riskColor.copy(0.2f),
                                    riskTop to riskColor.copy(0.2f),
                                    riskBottom to color.copy(0.15f),
                                    1f to Color.Transparent,
                                    startY = 0f,
                                    endY = height,
                                )
                            )
                            drawPath(
                                path = path,
                                brush = Brush.verticalGradient(
                                    0f to riskColor,
                                    riskTop to riskColor,
                                    riskBottom to color,
                                    1f to color,
                                    startY = 0f,
                                    endY = height,
                                ),
                                style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }

                        // 선택한 깬 순간: 세로 점선 + 곡선 위 점(인접한 두 점 사이를 선형 보간한 높이).
                        highlightPlotFraction?.let { fraction ->
                            val x = fraction * size.width
                            val y = if (points.size < 2) points.firstOrNull()?.y ?: plotBottom else {
                                val pos = fraction * (points.size - 1)
                                val i = pos.toInt().coerceIn(0, points.size - 2)
                                val t = pos - i
                                points[i].y + (points[i + 1].y - points[i].y) * t
                            }
                            drawLine(
                                color = highlightColor.copy(alpha = 0.6f),
                                start = Offset(x, CHART_TOP_PADDING.toPx()),
                                end = Offset(x, plotBottom),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                            )
                            drawCircle(color = highlightRingColor, radius = 6.dp.toPx(), center = Offset(x, y))
                            drawCircle(color = highlightColor, radius = 4.dp.toPx(), center = Offset(x, y))
                        }
                    }
                }
            }
        } else {
            // 데이터가 없을 때의 UI
            Box(
                modifier = Modifier.fillMaxWidth().height(120.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(Res.string.report_chart_no_data),
                    style = labelStyle,
                    color = SleepTheme.textSecondary
                )
            }
        }
    }
}