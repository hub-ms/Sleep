package com.somniwave.app.ui.report

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.report_interpret_best_worst
import com.somniwave.app.resources.report_interpret_deep
import com.somniwave.app.resources.report_interpret_deep_down
import com.somniwave.app.resources.report_interpret_deep_up
import com.somniwave.app.resources.report_interpret_focus_intro
import com.somniwave.app.resources.report_interpret_goal_faster_onset
import com.somniwave.app.resources.report_interpret_goal_fewer_wakes
import com.somniwave.app.resources.report_interpret_goal_keep
import com.somniwave.app.resources.report_interpret_goal_more_sleep
import com.somniwave.app.resources.report_interpret_goal_quieter
import com.somniwave.app.resources.report_interpret_goal_regular
import com.somniwave.app.resources.report_interpret_hours_minutes
import com.somniwave.app.resources.report_interpret_irregular
import com.somniwave.app.resources.report_interpret_latency
import com.somniwave.app.resources.report_interpret_minutes
import com.somniwave.app.resources.report_interpret_month_title
import com.somniwave.app.resources.report_interpret_next_goal
import com.somniwave.app.resources.report_interpret_next_month
import com.somniwave.app.resources.report_interpret_next_week
import com.somniwave.app.resources.report_interpret_noise
import com.somniwave.app.resources.report_interpret_noise_quiet
import com.somniwave.app.resources.report_interpret_prev_month
import com.somniwave.app.resources.report_interpret_prev_week
import com.somniwave.app.resources.report_interpret_regular
import com.somniwave.app.resources.report_interpret_sleep_enough
import com.somniwave.app.resources.report_interpret_sleep_short
import com.somniwave.app.resources.report_interpret_topic_deep
import com.somniwave.app.resources.report_interpret_topic_latency
import com.somniwave.app.resources.report_interpret_topic_noise
import com.somniwave.app.resources.report_interpret_topic_regularity
import com.somniwave.app.resources.report_interpret_topic_sleep
import com.somniwave.app.resources.report_interpret_topic_wake
import com.somniwave.app.resources.report_interpret_trend_down
import com.somniwave.app.resources.report_interpret_trend_flat
import com.somniwave.app.resources.report_interpret_trend_up
import com.somniwave.app.resources.report_interpret_vs_prev_down
import com.somniwave.app.resources.report_interpret_vs_prev_same
import com.somniwave.app.resources.report_interpret_vs_prev_up
import com.somniwave.app.resources.report_interpret_wake
import com.somniwave.app.resources.report_interpret_week_title
import com.somniwave.app.resources.report_metric_sleep_score
import com.somniwave.app.resources.report_period_compare_month_title
import com.somniwave.app.resources.report_period_compare_no_prev
import com.somniwave.app.resources.report_period_compare_week_title
import com.somniwave.app.resources.report_period_current_month
import com.somniwave.app.resources.report_period_current_week
import com.somniwave.app.resources.report_period_metric_deep
import com.somniwave.app.resources.report_period_metric_latency
import com.somniwave.app.resources.report_period_metric_score
import com.somniwave.app.resources.report_period_metric_sleep
import com.somniwave.app.resources.report_period_metric_wake
import com.somniwave.app.resources.report_period_prev_month
import com.somniwave.app.resources.report_period_prev_week
import com.somniwave.app.resources.report_period_trend_empty
import com.somniwave.app.resources.report_period_trend_selected_score
import com.somniwave.app.resources.report_premium_lock_period_title
import com.somniwave.app.ui.component.ChartStyle
import com.somniwave.app.ui.component.PremiumLockOverlay
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.caption
import com.somniwave.app.ui.theme.title
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt

enum class InsightPeriod { WEEK, MONTH }

@Composable
fun PeriodInsightSection(
    period: InsightPeriod,
    selectedDate: LocalDate,
    weekStartDate: LocalDate,
    weekData: ReportContract.ReportData?,
    prevWeekData: ReportContract.ReportData?,
    monthData: ReportContract.ReportData?,
    prevMonthData: ReportContract.ReportData?,
) {
    val (start, days, current, _) = when (period) {
        InsightPeriod.WEEK -> PeriodInput(weekStartDate, 7, weekData, prevWeekData)
        InsightPeriod.MONTH -> {
            val monthStart = LocalDate(selectedDate.year, selectedDate.month, 1)
            val nextMonth = monthStart.plus(1, DateTimeUnit.MONTH)
            PeriodInput(monthStart, (nextMonth.toEpochDays() - monthStart.toEpochDays()).toInt(), monthData, prevMonthData)
        }
    }
    val series = remember(current, start, days) { PeriodComparison.dailyScoreSeries(current, start, days) }
    val selectedScore = current?.dailyScores?.get(selectedDate)?.takeIf { it > 0 }
    val average = series.filterNotNull().takeIf { it.isNotEmpty() }?.average()
    val trendTitle = stringResource(Res.string.report_metric_sleep_score)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = trendTitle,
                style = MaterialTheme.typography.title,
                color = SleepTheme.textPrimary,
            )
            selectedScore?.let {
                ReportMetricValueText(text = stringResource(Res.string.report_period_trend_selected_score, it))
            }
        }
        ScoreTrendChart(
            series = series,
            start = start,
            average = average,
            selectedIndex = (selectedDate.toEpochDays() - start.toEpochDays()).toInt()
        )
    }
}

@Composable
fun PeriodComparisonSection(
    period: InsightPeriod,
    current: ReportContract.ReportData?,
    previous: ReportContract.ReportData?,
    useReferenceRanges: Boolean = false,
    targetSleepMinutes: Int = 450,
) {
    val rows = remember(current, previous, useReferenceRanges, targetSleepMinutes) {
        PeriodComparison.build(current, previous, useReferenceRanges, targetSleepMinutes)
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SectionTitle(
            stringResource(
                if (period == InsightPeriod.WEEK) Res.string.report_period_compare_week_title
                else Res.string.report_period_compare_month_title
            )
        )
        ComparisonBars(rows = rows, period = period, useReferenceRanges = useReferenceRanges)
    }
}

@Composable
fun PeriodPremiumLockCard(period: InsightPeriod, onUnlockClick: () -> Unit) {
    PremiumLockOverlay(
        isLocked = true,
        title = stringResource(Res.string.report_premium_lock_period_title),
        onUnlockClick = onUnlockClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = SleepTheme.surface,
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SectionTitle(
                    stringResource(
                        if (period == InsightPeriod.WEEK) Res.string.report_period_compare_week_title
                        else Res.string.report_period_compare_month_title
                    )
                )
                ComparisonBars(rows = LOCKED_SAMPLE_ROWS, period = period)
            }
        }
    }
}

private val LOCKED_SAMPLE_ROWS = listOf(
    PeriodComparison.Row(PeriodComparison.Metric.SLEEP_MINUTES, current = 412.0, previous = 385.0),
    PeriodComparison.Row(PeriodComparison.Metric.SCORE, current = 78.0, previous = 71.0),
    PeriodComparison.Row(PeriodComparison.Metric.LATENCY_MINUTES, current = 14.0, previous = 22.0),
    PeriodComparison.Row(PeriodComparison.Metric.DEEP_RATIO, current = 19.0, previous = 16.0),
    PeriodComparison.Row(PeriodComparison.Metric.WAKE_COUNT, current = 2.0, previous = 3.0),
)

@Composable
private fun SectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.title,
        color = SleepTheme.textPrimary,
        modifier = Modifier.fillMaxWidth(),
    )
}

private data class PeriodInput(
    val start: LocalDate,
    val days: Int,
    val current: ReportContract.ReportData?,
    val previous: ReportContract.ReportData?,
)

@Composable
private fun ScoreTrendChart(series: List<Int?>, start: LocalDate, average: Double?, selectedIndex: Int) {
    if (average == null) {
        Text(
            text = stringResource(Res.string.report_period_trend_empty),
            style = MaterialTheme.typography.caption,
            color = SleepTheme.textSecondary,
        )
        return
    }
    val barColor = SleepTheme.primary
    val gridColor = ChartStyle.gridColor
    val avgColor = SleepTheme.primary

    val textMeasurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.caption.copy(color = SleepTheme.textTertiary)
    val xLabelIndices = remember(series.size) {
        if (series.size <= 7) series.indices.toList()
        else series.indices.filter { it % 7 == 0 }
    }
    Canvas(modifier = Modifier.fillMaxWidth().height(100.dp + 20.dp)) {
        val chartHeight = size.height - 20.dp.toPx()
        val axisEndX = size.width * CHART_Y_AXIS_FRACTION
        val n = series.size.coerceAtLeast(1)
        val slot = (size.width - axisEndX) / n
        fun x(i: Int) = axisEndX + slot * (i + 0.5f)
        fun y(score: Number) = chartHeight * (1f - score.toFloat() / 100f)

        listOf(0, 50, 100).forEach { g ->
            drawLine(gridColor, Offset(axisEndX, y(g)), Offset(size.width, y(g)), strokeWidth = ChartStyle.gridStroke.toPx())
            val measured = textMeasurer.measure(g.toString(), labelStyle)
            drawText(
                measured,
                topLeft = Offset(
                    axisEndX - measured.size.width - CHART_Y_LABEL_GAP.toPx(),
                    y(g) - measured.size.height / 2f,
                ),
            )
        }
        val barWidthPx = minOf(12.dp.toPx(), slot * 0.6f)
        series.forEachIndexed { i, score ->
            if (score == null) return@forEachIndexed
            val top = y(score)
            val barTopLeft = Offset(x(i) - barWidthPx / 2f, top)
            val barSize = Size(barWidthPx, (chartHeight - top).coerceAtLeast(1f))
            drawRoundRect(
                color = barColor,
                topLeft = barTopLeft,
                size = barSize,
                cornerRadius = CornerRadius(16.dp.toPx()),
                alpha = if (i == selectedIndex) 1f else 0.85f,
            )
            if (i == selectedIndex) {
                drawRoundRect(
                    color = Color.White,
                    topLeft = barTopLeft,
                    size = barSize,
                    cornerRadius = CornerRadius(16.dp.toPx()),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()),
                )
            }
        }
        drawLine(
            color = avgColor,
            start = Offset(axisEndX, y(average)),
            end = Offset(size.width, y(average)),
            strokeWidth = ChartStyle.averageStroke.toPx(),
            pathEffect = ChartStyle.averageDash,
        )
        xLabelIndices.forEach { i ->
            val d = start.plus(i, DateTimeUnit.DAY)
            val text = d.day.toString()
            val isSelected = (i == selectedIndex)
            val measured = textMeasurer.measure(text, labelStyle)
            val labelX = x(i)
            val labelY = chartHeight + 4.dp.toPx()
            drawText(measured, topLeft = Offset(labelX - measured.size.width / 2f, labelY))
        }
    }
}

@Composable
private fun ComparisonBars(
    rows: List<PeriodComparison.Row>,
    period: InsightPeriod,
    useReferenceRanges: Boolean = false,
) {
    if (rows.isEmpty()) {
        Text(
            text = stringResource(Res.string.report_period_trend_empty),
            style = MaterialTheme.typography.caption,
            color = SleepTheme.textSecondary,
        )
        return
    }
    val currentLabel = stringResource(
        if (period == InsightPeriod.WEEK) Res.string.report_period_current_week else Res.string.report_period_current_month
    )
    val prevLabel = stringResource(
        if (period == InsightPeriod.WEEK) Res.string.report_period_prev_week else Res.string.report_period_prev_month
    )
    if (!useReferenceRanges) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            LegendDot(SleepTheme.primary, currentLabel)
            LegendDot(SleepTheme.textPrimary.copy(alpha = 0.3f), prevLabel)
        }
    }
    if (useReferenceRanges) {
        Text(
            text = "아직 기간이 끝나지 않아 각 지표를 권장 범위와 비교해요.",
            style = MaterialTheme.typography.caption,
            color = SleepTheme.textSecondary,
        )
    }
    rows.forEach { row -> ComparisonBarRow(row, useReferenceRanges) }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(color))
        Text(text = label, style = MaterialTheme.typography.caption, color = SleepTheme.textSecondary)
    }
}

@Composable
private fun ComparisonBarRow(row: PeriodComparison.Row, useReferenceRanges: Boolean = false) {
    val label = stringResource(
        when (row.metric) {
            PeriodComparison.Metric.SLEEP_MINUTES -> Res.string.report_period_metric_sleep
            PeriodComparison.Metric.SCORE -> Res.string.report_period_metric_score
            PeriodComparison.Metric.LATENCY_MINUTES -> Res.string.report_period_metric_latency
            PeriodComparison.Metric.DEEP_RATIO -> Res.string.report_period_metric_deep
            PeriodComparison.Metric.WAKE_COUNT -> Res.string.report_period_metric_wake
        }
    )
    val referenceMaximum = if (useReferenceRanges) when (row.metric) {
        PeriodComparison.Metric.SLEEP_MINUTES -> 540.0
        PeriodComparison.Metric.LATENCY_MINUTES -> 50.0
        PeriodComparison.Metric.DEEP_RATIO -> 23.0
        PeriodComparison.Metric.WAKE_COUNT -> 6.0
        PeriodComparison.Metric.SCORE -> 100.0
    } else 0.0
    val range = referenceBounds(row.metric)
    val maxValue = maxOf(row.current, row.previous ?: 0.0, referenceMaximum, range?.second ?: 0.0).takeIf { it > 0 } ?: 1.0
    val isInsideRecommendedRange = range?.let { row.current in it.first..it.second } ?: true
    val currentBarColor = if (useReferenceRanges && range != null) {
        if (isInsideRecommendedRange) SleepTheme.primary else SleepTheme.error
    } else SleepTheme.primary
    val displayedValue = if (row.metric == PeriodComparison.Metric.SLEEP_MINUTES && row.targetRatioPercent != null) {
        "${row.targetRatioPercent}% 목표 대비"
    } else formatMetric(row.metric, row.current)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                style = MaterialTheme.typography.caption,
                color = SleepTheme.textSecondary,
                modifier = Modifier.weight(1f),
            )
            ReportMetricValueText(
                text = displayedValue,
            )
            row.delta?.let { d ->
                ReportMetricValueText(
                    text = formatDelta(row.metric, d),
                    textAlign = TextAlign.End,
                    modifier = Modifier.padding(start = 8.dp).width(64.dp),
                )
            } ?: row.referenceRange?.let { reference ->
                Text(
                    text = reference,
                    style = MaterialTheme.typography.caption,
                    color = SleepTheme.textSecondary,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
        if (useReferenceRanges) {
            ReferenceRangeBar(
                fraction = (row.current / maxValue).toFloat(),
                color = currentBarColor,
                lower = range?.first,
                upper = range?.second,
                maxValue = maxValue,
            )
        } else {
            Bar(fraction = (row.current / maxValue).toFloat(), color = currentBarColor)
            row.previous?.let { Bar(fraction = (it / maxValue).toFloat(), color = SleepTheme.textPrimary.copy(alpha = 0.3f)) }
        }
    }
}

private val PERIOD_GRAPH_BAR_HEIGHT = 32.dp // VerticalTimeline 의 NODE_SIZE(32dp)와 동일

@Composable
private fun Bar(fraction: Float, color: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(PERIOD_GRAPH_BAR_HEIGHT)
            .clip(RoundedCornerShape(50))
            .background(SleepTheme.textPrimary.copy(alpha = 0.06f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                .height(PERIOD_GRAPH_BAR_HEIGHT)
                .clip(RoundedCornerShape(50))
                .background(color)
        )
    }
}

private fun referenceBounds(metric: PeriodComparison.Metric): Pair<Double, Double>? = when (metric) {
    PeriodComparison.Metric.SLEEP_MINUTES -> 420.0 to 540.0
    PeriodComparison.Metric.LATENCY_MINUTES -> 0.0 to 10.0
    PeriodComparison.Metric.DEEP_RATIO -> 13.0 to 23.0
    PeriodComparison.Metric.WAKE_COUNT -> 0.0 to 1.0
    PeriodComparison.Metric.SCORE -> null
}

@Composable
private fun ReferenceRangeBar(
    fraction: Float,
    color: Color,
    lower: Double?,
    upper: Double?,
    maxValue: Double,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(PERIOD_GRAPH_BAR_HEIGHT)
            .clip(RoundedCornerShape(50))
            .background(SleepTheme.textPrimary.copy(alpha = 0.06f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                .height(PERIOD_GRAPH_BAR_HEIGHT)
                .clip(RoundedCornerShape(50))
                .background(color)
        )
        val textPrimary = SleepTheme.textPrimary
        Canvas(modifier = Modifier.fillMaxSize()) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 2.dp.toPx()))
            listOfNotNull(lower, upper).forEach { bound ->
                val x = (bound / maxValue).toFloat().coerceIn(0f, 1f) * size.width
                drawLine(
                    color = textPrimary,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dash,
                )
            }
        }
    }
}

private fun formatMetric(metric: PeriodComparison.Metric, value: Double): String = when (metric) {
    PeriodComparison.Metric.SLEEP_MINUTES,
    PeriodComparison.Metric.LATENCY_MINUTES -> formatMinutes(value)
    PeriodComparison.Metric.DEEP_RATIO -> "${formatDecimal(value)}%"
    PeriodComparison.Metric.SCORE -> "${formatDecimal(value)}점"
    PeriodComparison.Metric.WAKE_COUNT -> "${value.roundToInt()}회"
}

private fun formatDelta(metric: PeriodComparison.Metric, delta: Double): String {
    val sign = if (delta > 0) "+" else if (delta < 0) "−" else "±"
    val a = abs(delta)
    val body = when (metric) {
        PeriodComparison.Metric.SLEEP_MINUTES,
        PeriodComparison.Metric.LATENCY_MINUTES -> formatMinutes(a)
        PeriodComparison.Metric.DEEP_RATIO -> "${formatDecimal(a)}%"
        PeriodComparison.Metric.SCORE -> "${formatDecimal(a)}점"
        PeriodComparison.Metric.WAKE_COUNT -> "${a.roundToInt()}회"
    }
    return sign + body
}

private fun formatMinutes(minutes: Double): String {
    // 평균 분은 정수로 반올림하고, 60분 이상은 항상 시·분으로 표시한다.
    val totalMinutes = minutes.coerceAtLeast(0.0).roundToInt()
    val hours = totalMinutes / 60
    val remainingMinutes = totalMinutes % 60
    return if (hours == 0) "${remainingMinutes}분" else "${hours}시간 ${remainingMinutes}분"
}

private fun formatDecimal(value: Double): String {
    val rounded = kotlin.math.round(value * 10.0) / 10.0
    return if (kotlin.math.abs(rounded - rounded.toLong().toDouble()) < 0.0001) {
        rounded.toLong().toString()
    } else {
        rounded.toString()
    }
}

@Composable
fun PeriodInterpretationCard(
    period: InsightPeriod,
    selectedDate: LocalDate,
    weekStartDate: LocalDate,
    current: ReportContract.ReportData?,
    previous: ReportContract.ReportData?,
    goalMinutes: Int,
    concernKeys: List<String> = emptyList(),
    desiredChangeKey: String? = null,
) {
    val (start, days) = when (period) {
        InsightPeriod.WEEK -> weekStartDate to 7
        InsightPeriod.MONTH -> {
            val monthStart = LocalDate(selectedDate.year, selectedDate.month, 1)
            monthStart to (monthStart.plus(1, DateTimeUnit.MONTH).toEpochDays() - monthStart.toEpochDays()).toInt()
        }
    }
    val lines = remember(current, previous, start, days, goalMinutes, concernKeys, desiredChangeKey) {
        PeriodInsightWriter.write(current, previous, start, days, goalMinutes, concernKeys, desiredChangeKey)
    }
    if (lines.isEmpty()) return
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = SleepTheme.surface,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(
                    if (period == InsightPeriod.WEEK) Res.string.report_interpret_week_title
                    else Res.string.report_interpret_month_title
                ),
                style = MaterialTheme.typography.title,
                color = SleepTheme.textPrimary,
            )
            val variationSeed = (selectedDate.day + selectedDate.month.ordinal) % 3
            val texts = lines.map { line -> line to interpretText(line, period, variationSeed) }
            val goal = texts.firstOrNull { it.first is PeriodInsightWriter.Line.NextGoal }
            texts.filter { it.first !is PeriodInsightWriter.Line.NextGoal }.forEach { (line, message) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text("•", style = MaterialTheme.typography.body, color = SleepTheme.primary)
                    Text(
                        text = message,
                        style = MaterialTheme.typography.body,
                        color = SleepTheme.textSecondary,
                    )
                }
            }
            goal?.let { (_, message) ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.body,
                    color = SleepTheme.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun interpretText(
    line: PeriodInsightWriter.Line,
    period: InsightPeriod,
    variation: Int = 0,
): String = when (line) {
    is PeriodInsightWriter.Line.InsufficientRecords -> {
        val periodName = if (line.isMonth) "이번 달" else "이번 주"
        when (variation) {
            0 -> "$periodName 기록이 ${if (line.isMonth) 7 else 3}일 이상 쌓이면 수면 흐름을 더 자세히 살펴볼 수 있어요. 지금은 ${line.recordedDays}일 기록되어 있어요."
            1 -> "조금 더 기록이 모이면 $periodName 수면 풀이를 보여드릴게요. 현재까지 ${line.recordedDays}일의 기록이 있어요."
            else -> "$periodName 수면 풀이를 준비하고 있어요. ${line.recordedDays}일 더 기록이 쌓이면 더 풍부하게 살펴볼 수 있어요."
        }
    }
    is PeriodInsightWriter.Line.SleepVsGoal -> {
        val avg = hoursMinutes(line.avgMinutes)
        val goal = hoursMinutes(line.goalMinutes)
        val goalPercent = if (line.goalMinutes > 0) (line.avgMinutes * 100.0 / line.goalMinutes).roundToInt() else 0
        val comparison = when {
            line.diffMinutes >= 0 -> stringResource(Res.string.report_interpret_sleep_enough, avg, goal)
            else -> stringResource(Res.string.report_interpret_sleep_short, avg, goal, hoursMinutes(-line.diffMinutes))
        }
        val ratio = when (variation) {
            0 -> "목표의 ${goalPercent}%예요."
            1 -> "설정한 목표 수면 시간의 ${goalPercent}%에 해당해요."
            else -> "목표 수면 시간과 비교하면 ${goalPercent}%예요."
        }
        "$comparison $ratio"
    }
    is PeriodInsightWriter.Line.Latency -> {
        val detail = stringResource(
            Res.string.report_interpret_latency,
            hoursMinutes(line.avgMinutes),
            line.worstDate.month.ordinal + 1,
            line.worstDate.day,
            hoursMinutes(line.worstMinutes),
        )
        if (variation == 1) "잠드는 데 걸린 시간을 살펴보면, $detail" else detail
    }
    is PeriodInsightWriter.Line.ScoreTrend -> {
        val head = when (line.trend) {
            1 -> stringResource(Res.string.report_interpret_trend_up, line.changePoints)
            -1 -> stringResource(Res.string.report_interpret_trend_down, line.changePoints)
            else -> stringResource(Res.string.report_interpret_trend_flat)
        }
        head + " " + stringResource(
            Res.string.report_interpret_best_worst,
            line.bestDate.month.ordinal + 1, line.bestDate.day, line.bestScore,
            line.worstDate.month.ordinal + 1, line.worstDate.day, line.worstScore,
        )
    }
    is PeriodInsightWriter.Line.VsPrevious -> {
        val prev = stringResource(
            if (period == InsightPeriod.WEEK) Res.string.report_interpret_prev_week else Res.string.report_interpret_prev_month
        )
        when {
            line.deltaPoints > 0 -> stringResource(Res.string.report_interpret_vs_prev_up, prev, line.deltaPoints)
            line.deltaPoints < 0 -> stringResource(Res.string.report_interpret_vs_prev_down, prev, -line.deltaPoints)
            else -> stringResource(Res.string.report_interpret_vs_prev_same, prev)
        }
    }
    is PeriodInsightWriter.Line.FocusIntro -> {
        val topic = stringResource(
            when (line.topic) {
                PeriodInsightWriter.Topic.SLEEP -> Res.string.report_interpret_topic_sleep
                PeriodInsightWriter.Topic.LATENCY -> Res.string.report_interpret_topic_latency
                PeriodInsightWriter.Topic.WAKE -> Res.string.report_interpret_topic_wake
                PeriodInsightWriter.Topic.NOISE -> Res.string.report_interpret_topic_noise
                PeriodInsightWriter.Topic.DEEP -> Res.string.report_interpret_topic_deep
                PeriodInsightWriter.Topic.REGULARITY -> Res.string.report_interpret_topic_regularity
            }
        )
        when (variation) {
            0 -> "설문에서 알려주신 고민을 바탕으로 ${topic}부터 살펴봤어요."
            1 -> "${topic} 흐름을 먼저 정리해 봤어요. 평소의 고민과 바람을 참고했어요."
            else -> "말씀해 주신 수면 목표에 맞춰 ${topic}을(를) 중심으로 살펴봤어요."
        }
    }
    is PeriodInsightWriter.Line.WakeCount -> stringResource(
        Res.string.report_interpret_wake,
        (line.avgTimesTenths / 10.0).roundToInt().toString(),
        line.worstDate.month.ordinal + 1,
        line.worstDate.day,
        line.worstCount,
    )
    is PeriodInsightWriter.Line.Noise -> {
        if (line.loudNights > 0) {
            when (variation) {
                0 -> "밤사이 평균 소음은 ${line.avgDb}dB였고, 45dB를 넘은 날은 ${line.loudNights}일이에요."
                1 -> "평균 소음은 ${line.avgDb}dB였어요. 기록 중 ${line.loudNights}일은 45dB보다 높았어요."
                else -> "주변 소음은 평균 ${line.avgDb}dB였고, 조금 더 높게 기록된 밤은 ${line.loudNights}일이에요."
            }
        } else {
            when (variation) {
                0 -> "밤사이 평균 소음은 ${line.avgDb}dB로 기록됐어요."
                1 -> "측정된 주변 소음은 평균 ${line.avgDb}dB였어요."
                else -> "이번 기간의 평균 소음은 ${line.avgDb}dB였어요."
            }
        }
    }
    is PeriodInsightWriter.Line.Deep -> {
        val avg = hoursMinutes(line.avgMinutes)
        val delta = line.deltaVsPreviousMinutes
        val prev = stringResource(
            if (period == InsightPeriod.WEEK) Res.string.report_interpret_prev_week else Res.string.report_interpret_prev_month
        )
        when {
            delta == null || delta == 0 -> "깊은 수면으로 분류된 시간은 평균 ${avg}였어요."
            delta > 0 -> "깊은 수면으로 분류된 시간은 평균 ${avg}로, ${prev}보다 ${hoursMinutes(delta)} 늘었어요."
            else -> "깊은 수면으로 분류된 시간은 평균 ${avg}로, ${prev}보다 ${hoursMinutes(-delta)} 줄었어요."
        }
    }
    is PeriodInsightWriter.Line.Regularity -> when {
        line.spreadMinutes <= 30 && variation == 1 -> "취침 시각은 평균 ${line.spreadMinutes}분 안에서 비슷하게 이어졌어요."
        line.spreadMinutes <= 30 -> "취침 시각 차이가 평균 ${line.spreadMinutes}분 정도로 크지 않았어요."
        variation == 1 -> "취침 시각이 평균 ${line.spreadMinutes}분 정도 달랐어요. 일정한 시간에 잠자리에 들도록 작은 루틴을 만들어 보세요."
        else -> "취침 시각은 평균 ${line.spreadMinutes}분 정도 오갔어요. 매일 비슷한 준비 순서를 정해 보면 좋아요."
    }
    is PeriodInsightWriter.Line.NextGoal -> {
        val action = when (line.goal) {
            PeriodInsightWriter.Goal.MORE_SLEEP -> "평소보다 취침 준비를 ${line.value}분 일찍 시작해 목표 수면 시간에 가까워져 봐요."
            PeriodInsightWriter.Goal.FASTER_ONSET -> "잠들기 전 30분은 조명을 낮추고 화면 대신 가벼운 읽을거리를 골라, 하루를 천천히 마무리해 봐요."
            PeriodInsightWriter.Goal.FEWER_WAKES -> "잠자리에 들기 전에 침실 온도와 빛을 편안하게 정리하고, 밤중에 깼던 날의 환경을 살펴봐요."
            PeriodInsightWriter.Goal.QUIETER -> "창문과 주변 기기의 소리를 확인하고, 편안하게 느껴지는 잔잔한 수면 음악을 골라봐요."
            PeriodInsightWriter.Goal.REGULAR_BEDTIME -> "취침 알림을 켜고 매일 비슷한 시간에 잠자리에 들 준비를 시작해 봐요."
            PeriodInsightWriter.Goal.KEEP -> "지금처럼 나에게 편안한 취침·기상 리듬을 이어가 봐요."
        }
        val prefix = when (variation) {
            0 -> if (period == InsightPeriod.WEEK) "다음 주에는" else "다음 달에는"
            1 -> if (period == InsightPeriod.WEEK) "다가오는 한 주에는" else "다가오는 한 달에는"
            else -> if (period == InsightPeriod.WEEK) "이번 주에 이어" else "이번 달에 이어"
        }
        "$prefix $action"
    }
}

@Composable
private fun hoursMinutes(totalMinutes: Int): String {
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return if (h == 0) {
        stringResource(Res.string.report_interpret_minutes, m)
    } else {
        stringResource(Res.string.report_interpret_hours_minutes, h, m)
    }
}
