package com.soundsleeper.app.ui.report

import com.soundsleeper.app.ui.component.PremiumLockOverlay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.ic_lock
import com.soundsleeper.app.resources.report_period_compare_month_title
import com.soundsleeper.app.resources.report_period_compare_no_prev
import com.soundsleeper.app.resources.report_period_compare_week_title
import com.soundsleeper.app.resources.report_period_current_month
import com.soundsleeper.app.resources.report_period_current_week
import com.soundsleeper.app.resources.report_period_lock_description
import com.soundsleeper.app.resources.report_period_lock_title
import com.soundsleeper.app.resources.report_period_metric_deep
import com.soundsleeper.app.resources.report_period_metric_latency
import com.soundsleeper.app.resources.report_period_metric_score
import com.soundsleeper.app.resources.report_period_metric_sleep
import com.soundsleeper.app.resources.report_period_metric_wake
import com.soundsleeper.app.resources.report_period_prev_month
import com.soundsleeper.app.resources.report_period_prev_week
import com.soundsleeper.app.resources.report_period_trend_average
import com.soundsleeper.app.resources.report_period_trend_empty
import com.soundsleeper.app.resources.report_period_trend_month_title
import com.soundsleeper.app.resources.report_period_trend_week_title
import com.soundsleeper.app.resources.report_range_month
import com.soundsleeper.app.resources.report_range_week
import com.soundsleeper.app.ui.component.PillChipGroup
import com.soundsleeper.app.ui.theme.IconSize
import com.soundsleeper.app.ui.theme.SleepTheme
import com.soundsleeper.app.ui.theme.bodyText
import com.soundsleeper.app.ui.theme.caption
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt

/** 기간 인사이트의 기간. 리포트 상단 탭(이번 주 / 이번 달)이 정한다. */
enum class InsightPeriod { WEEK, MONTH }

/**
 * 기간 인사이트(프리미엄): (1) 그 기간 일별 수면 점수의 추세 그래프와 평균선, (2) 지난 주/지난 달
 * 대비 지표별 가로 막대 비교와 증감 숫자. 무료 사용자에게는 같은 카드를 흐리게 잠가 보여 준다.
 *
 * 예전에는 캘린더를 펼쳤을 때만 보였고 자체 "이번 주/이번 달" 칩을 따로 가졌다. 지금은 리포트
 * 상단 탭의 이번 주·이번 달 콘텐츠 아래에 붙고, 기간은 그 탭이 [period] 로 넘겨 준다.
 */
@Composable
fun PeriodInsightSection(
    period: InsightPeriod,
    selectedDate: LocalDate,
    weekStartDate: LocalDate,
    weekData: ReportContract.ReportData?,
    prevWeekData: ReportContract.ReportData?,
    monthData: ReportContract.ReportData?,
    prevMonthData: ReportContract.ReportData?,
    isUserPremium: Boolean,
    onUpgradeClicked: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val (start, days, current, previous) = when (period) {
            InsightPeriod.WEEK -> PeriodInput(weekStartDate, 7, weekData, prevWeekData)
            InsightPeriod.MONTH -> {
                val monthStart = LocalDate(selectedDate.year, selectedDate.month, 1)
                val nextMonth = monthStart.plus(1, DateTimeUnit.MONTH)
                PeriodInput(monthStart, (nextMonth.toEpochDays() - monthStart.toEpochDays()).toInt(), monthData, prevMonthData)
            }
        }
        val series = remember(current, start, days) { PeriodComparison.dailyScoreSeries(current, start, days) }
        val rows = remember(current, previous) { PeriodComparison.build(current, previous) }

        PremiumLockOverlay(
            isLocked = !isUserPremium,
            title = stringResource(Res.string.report_period_lock_title),
            description = stringResource(Res.string.report_period_lock_description),
            onUnlockClick = onUpgradeClicked,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InsightCard(
                    title = stringResource(
                        if (period == InsightPeriod.WEEK) Res.string.report_period_trend_week_title
                        else Res.string.report_period_trend_month_title
                    )
                ) {
                    ScoreTrendChart(series = series, start = start)
                }
                InsightCard(
                    title = stringResource(
                        if (period == InsightPeriod.WEEK) Res.string.report_period_compare_week_title
                        else Res.string.report_period_compare_month_title
                    )
                ) {
                    ComparisonBars(rows = rows, period = period)
                }
            }
        }
    }
}

private data class PeriodInput(
    val start: LocalDate,
    val days: Int,
    val current: ReportContract.ReportData?,
    val previous: ReportContract.ReportData?,
)

@Composable
private fun InsightCard(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SleepTheme.surface, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyText,
            fontWeight = FontWeight.Bold,
            color = SleepTheme.onBackground,
        )
        content()
    }
}

/** 일별 점수 선 그래프 + 평균 점선. 기록 없는 날은 선을 끊는다. */
@Composable
private fun ScoreTrendChart(series: List<Int?>, start: LocalDate) {
    val recorded = series.filterNotNull()
    if (recorded.isEmpty()) {
        Text(
            text = stringResource(Res.string.report_period_trend_empty),
            style = MaterialTheme.typography.caption,
            color = SleepTheme.textSecondary,
        )
        return
    }
    val average = recorded.average()
    val lineColor = SleepTheme.primary
    val gridColor = SleepTheme.onBackground.copy(alpha = 0.12f)
    val avgColor = SleepTheme.onBackground.copy(alpha = 0.5f)

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.width(16.dp).height(2.dp).background(avgColor))
        Text(
            text = stringResource(Res.string.report_period_trend_average, average.roundToInt()),
            style = MaterialTheme.typography.caption,
            color = SleepTheme.textSecondary,
        )
    }
    Canvas(modifier = Modifier.fillMaxWidth().height(140.dp)) {
        val n = series.size
        val stepX = if (n > 1) size.width / (n - 1) else size.width
        fun y(score: Number) = size.height * (1f - score.toFloat() / 100f)

        listOf(0, 50, 100).forEach { g ->
            drawLine(gridColor, Offset(0f, y(g)), Offset(size.width, y(g)), strokeWidth = 1f)
        }
        drawLine(
            color = avgColor,
            start = Offset(0f, y(average)),
            end = Offset(size.width, y(average)),
            strokeWidth = 2f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
        )
        val path = Path()
        var penDown = false
        series.forEachIndexed { i, score ->
            if (score == null) {
                penDown = false
                return@forEachIndexed
            }
            val p = Offset(i * stepX, y(score))
            if (penDown) path.lineTo(p.x, p.y) else path.moveTo(p.x, p.y)
            penDown = true
        }
        drawPath(path, lineColor, style = Stroke(width = 5f, cap = StrokeCap.Round))
        series.forEachIndexed { i, score ->
            if (score != null) drawCircle(lineColor, radius = if (n > 10) 5f else 8f, center = Offset(i * stepX, y(score)))
        }
    }
    // x축: 첫날, 가운데, 마지막 날만 표시한다(한 달이면 날짜가 빽빽해 읽을 수 없다).
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        val last = start.plus(series.size - 1, DateTimeUnit.DAY)
        val mid = start.plus((series.size - 1) / 2, DateTimeUnit.DAY)
        listOf(start, mid, last).forEach { d ->
            Text(
                text = "${d.month.ordinal + 1}/${d.day}",
                style = MaterialTheme.typography.caption,
                color = SleepTheme.textSecondary,
            )
        }
    }
}

/** 지표별 지난 기간/이번 기간 가로 막대 두 개와 증감 숫자. */
@Composable
private fun ComparisonBars(rows: List<PeriodComparison.Row>, period: InsightPeriod) {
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
    // 범례
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        LegendDot(SleepTheme.primary, currentLabel)
        LegendDot(SleepTheme.onBackground.copy(alpha = 0.3f), prevLabel)
    }
    if (rows.all { it.previous == null }) {
        Text(
            text = stringResource(Res.string.report_period_compare_no_prev),
            style = MaterialTheme.typography.caption,
            color = SleepTheme.textSecondary,
        )
    }
    rows.forEach { row -> ComparisonBarRow(row) }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(color))
        Text(text = label, style = MaterialTheme.typography.caption, color = SleepTheme.textSecondary)
    }
}

@Composable
private fun ComparisonBarRow(row: PeriodComparison.Row) {
    val label = stringResource(
        when (row.metric) {
            PeriodComparison.Metric.SLEEP_MINUTES -> Res.string.report_period_metric_sleep
            PeriodComparison.Metric.SCORE -> Res.string.report_period_metric_score
            PeriodComparison.Metric.LATENCY_MINUTES -> Res.string.report_period_metric_latency
            PeriodComparison.Metric.DEEP_MINUTES -> Res.string.report_period_metric_deep
            PeriodComparison.Metric.WAKE_COUNT -> Res.string.report_period_metric_wake
        }
    )
    val maxValue = maxOf(row.current, row.previous ?: 0.0).takeIf { it > 0 } ?: 1.0
    val deltaColor = when (row.isImproved) {
        true -> SleepTheme.primary
        false -> SleepTheme.warning
        null -> SleepTheme.textSecondary
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                style = MaterialTheme.typography.caption,
                color = SleepTheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = formatMetric(row.metric, row.current),
                style = MaterialTheme.typography.bodyText,
                fontWeight = FontWeight.Bold,
                color = SleepTheme.onBackground,
            )
            row.delta?.let { d ->
                Text(
                    text = formatDelta(row.metric, d),
                    style = MaterialTheme.typography.caption,
                    fontWeight = FontWeight.Bold,
                    color = deltaColor,
                    textAlign = TextAlign.End,
                    modifier = Modifier.padding(start = 8.dp).width(64.dp),
                )
            }
        }
        Bar(fraction = (row.current / maxValue).toFloat(), color = SleepTheme.primary)
        row.previous?.let { Bar(fraction = (it / maxValue).toFloat(), color = SleepTheme.onBackground.copy(alpha = 0.3f)) }
    }
}

@Composable
private fun Bar(fraction: Float, color: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(50))
            .background(SleepTheme.onBackground.copy(alpha = 0.06f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                .height(8.dp)
                .clip(RoundedCornerShape(50))
                .background(color)
        )
    }
}

private fun formatMetric(metric: PeriodComparison.Metric, value: Double): String = when (metric) {
    PeriodComparison.Metric.SLEEP_MINUTES, PeriodComparison.Metric.DEEP_MINUTES -> formatMinutes(value)
    PeriodComparison.Metric.SCORE -> "${value.roundToInt()}점"
    PeriodComparison.Metric.LATENCY_MINUTES -> "${value.roundToInt()}분"
    PeriodComparison.Metric.WAKE_COUNT -> "${(value * 10).roundToInt() / 10.0}회"
}

private fun formatDelta(metric: PeriodComparison.Metric, delta: Double): String {
    val sign = if (delta > 0) "+" else if (delta < 0) "−" else "±"
    val a = abs(delta)
    val body = when (metric) {
        PeriodComparison.Metric.SLEEP_MINUTES, PeriodComparison.Metric.DEEP_MINUTES -> formatMinutes(a)
        PeriodComparison.Metric.SCORE -> "${a.roundToInt()}점"
        PeriodComparison.Metric.LATENCY_MINUTES -> "${a.roundToInt()}분"
        PeriodComparison.Metric.WAKE_COUNT -> "${(a * 10).roundToInt() / 10.0}회"
    }
    return sign + body
}

private fun formatMinutes(minutes: Double): String {
    val total = minutes.roundToInt()
    val h = total / 60
    val m = total % 60
    return when {
        h == 0 -> "${m}분"
        m == 0 -> "${h}시간"
        else -> "${h}시간 ${m}분"
    }
}

