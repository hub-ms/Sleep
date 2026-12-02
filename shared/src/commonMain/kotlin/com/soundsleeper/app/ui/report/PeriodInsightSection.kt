package com.soundsleeper.app.ui.report

import com.soundsleeper.app.ui.theme.bodyHighlight
import androidx.compose.material3.Surface
import com.soundsleeper.app.resources.report_interpret_hours_minutes
import com.soundsleeper.app.resources.report_interpret_hours
import com.soundsleeper.app.resources.report_interpret_minutes
import com.soundsleeper.app.resources.report_interpret_vs_prev_same
import com.soundsleeper.app.resources.report_interpret_vs_prev_down
import com.soundsleeper.app.resources.report_interpret_vs_prev_up
import com.soundsleeper.app.resources.report_interpret_prev_month
import com.soundsleeper.app.resources.report_interpret_prev_week
import com.soundsleeper.app.resources.report_interpret_best_worst
import com.soundsleeper.app.resources.report_interpret_trend_flat
import com.soundsleeper.app.resources.report_interpret_trend_down
import com.soundsleeper.app.resources.report_interpret_trend_up
import com.soundsleeper.app.resources.report_interpret_latency
import com.soundsleeper.app.resources.report_interpret_sleep_short
import com.soundsleeper.app.resources.report_interpret_sleep_enough
import com.soundsleeper.app.resources.report_interpret_month_title
import com.soundsleeper.app.resources.report_interpret_week_title
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.soundsleeper.app.resources.report_premium_lock_period_description
import com.soundsleeper.app.resources.report_premium_lock_period_title
import com.soundsleeper.app.ui.component.PremiumLockOverlay
import com.soundsleeper.app.resources.report_period_compare_month_title
import com.soundsleeper.app.resources.report_period_compare_no_prev
import com.soundsleeper.app.resources.report_period_compare_week_title
import com.soundsleeper.app.resources.report_period_current_month
import com.soundsleeper.app.resources.report_period_current_week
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
import com.soundsleeper.app.ui.theme.SleepTheme
import com.soundsleeper.app.ui.theme.bodyText
import com.soundsleeper.app.ui.theme.caption
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt

/** 기간 인사이트의 기간. 리포트 상단 탭(이번 주 / 이번 달)이 정한다. */
enum class InsightPeriod { WEEK, MONTH }

/**
 * 이번 주·이번 달 카드의 "수면 점수 추세" 영역. 예전 점수 막대그래프 자리에 들어간다.
 *
 * 꺾은선 추세 그래프는 모두에게 보여 준다. 프리미엄이면 그 아래에 지난 주/지난 달 대비 지표별
 * 비교 막대와 증감(그래프 기반 상세 분석)을 이어 보여 주고, 무료 사용자에게는 그래프만 보여 준다.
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
) {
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

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionTitle(
            stringResource(
                if (period == InsightPeriod.WEEK) Res.string.report_period_trend_week_title
                else Res.string.report_period_trend_month_title
            )
        )
        ScoreTrendChart(series = series, start = start)
        if (isUserPremium) {
            SectionTitle(
                stringResource(
                    if (period == InsightPeriod.WEEK) Res.string.report_period_compare_week_title
                    else Res.string.report_period_compare_month_title
                )
            )
            ComparisonBars(rows = rows, period = period)
        }
    }
}

/**
 * 무료 사용자(비회원 포함)에게 이번 주·이번 달 탭에서 보여 주는 프리미엄 잠금 카드.
 *
 * 프리미엄이면 이 자리에 "지난 기간과 비교" 막대와 [PeriodInterpretationCard] 가 나온다. 무료에게는
 * 무엇을 받는지 보이도록 예시 비교 막대를 흐리게 깔고, 누르면 [onUnlockClick](페이월)로 보낸다.
 * 예시 값은 실제 기록이 아니라 고정값이다 — 흐림 너머로 숫자가 비쳐도 사용자 기록으로 오해하지 않게.
 */
@Composable
fun PeriodPremiumLockCard(period: InsightPeriod, onUnlockClick: () -> Unit) {
    PremiumLockOverlay(
        isLocked = true,
        title = stringResource(Res.string.report_premium_lock_period_title),
        description = stringResource(Res.string.report_premium_lock_period_description),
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
                verticalArrangement = Arrangement.spacedBy(12.dp),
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
    PeriodComparison.Row(PeriodComparison.Metric.DEEP_MINUTES, current = 82.0, previous = 70.0),
    PeriodComparison.Row(PeriodComparison.Metric.WAKE_COUNT, current = 2.0, previous = 3.0),
)

@Composable
private fun SectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.bodyText,
        fontWeight = FontWeight.Bold,
        color = SleepTheme.onBackground,
        modifier = Modifier.fillMaxWidth(),
    )
}

private data class PeriodInput(
    val start: LocalDate,
    val days: Int,
    val current: ReportContract.ReportData?,
    val previous: ReportContract.ReportData?,
)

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
    // 위 막대 그래프(수면시간·잠들기까지)와 같은 20/80 배치: 왼쪽 20% 에 y축 라벨(0·50·100),
    // 오른쪽 80% 에 하루당 같은 칸을 주고 칸 가운데에 점을 찍어 막대와 세로선이 맞게 한다.
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.caption.copy(color = SleepTheme.textSecondary)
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
            drawLine(gridColor, Offset(axisEndX, y(g)), Offset(size.width, y(g)), strokeWidth = 1f)
            val measured = textMeasurer.measure(g.toString(), labelStyle)
            drawText(
                measured,
                topLeft = Offset(
                    axisEndX - measured.size.width - CHART_Y_LABEL_GAP.toPx(),
                    y(g) - measured.size.height / 2f,
                ),
            )
        }
        drawLine(
            color = avgColor,
            start = Offset(axisEndX, y(average)),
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
            val p = Offset(x(i), y(score))
            if (penDown) path.lineTo(p.x, p.y) else path.moveTo(p.x, p.y)
            penDown = true
        }
        drawPath(path, lineColor, style = Stroke(width = 5f, cap = StrokeCap.Round))
        series.forEachIndexed { i, score ->
            if (score != null) drawCircle(lineColor, radius = if (n > 10) 5f else 8f, center = Offset(x(i), y(score)))
        }
        // x축 날짜: 일주일이면 매일, 한 달이면 1·8·15·22·29번째 날(막대 그래프와 같은 자리).
        xLabelIndices.forEach { i ->
            val d = start.plus(i, DateTimeUnit.DAY)
            // 위 막대 그래프와 같은 표기(날짜 숫자만). "10/26" 처럼 쓰면 일주일 라벨이 서로 붙었다.
            val text = d.day.toString()
            val measured = textMeasurer.measure(text, labelStyle)
            drawText(measured, topLeft = Offset(x(i) - measured.size.width / 2f, chartHeight + 4.dp.toPx()))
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

/**
 * 프리미엄 "수면 풀이" 카드 — 이번 주/이번 달 그래프 세 개 아래 별도 카드로, 그래프가 말하는 바를 문장으로 풀어 준다.
 * 문장 규칙은 [PeriodInsightWriter]. 무료 사용자에게는 호출부에서 보여 주지 않는다.
 */
@Composable
fun PeriodInterpretationCard(
    period: InsightPeriod,
    selectedDate: LocalDate,
    weekStartDate: LocalDate,
    current: ReportContract.ReportData?,
    previous: ReportContract.ReportData?,
    goalMinutes: Int,
) {
    val (start, days) = when (period) {
        InsightPeriod.WEEK -> weekStartDate to 7
        InsightPeriod.MONTH -> {
            val monthStart = LocalDate(selectedDate.year, selectedDate.month, 1)
            monthStart to (monthStart.plus(1, DateTimeUnit.MONTH).toEpochDays() - monthStart.toEpochDays()).toInt()
        }
    }
    val lines = remember(current, previous, start, days, goalMinutes) {
        PeriodInsightWriter.write(current, previous, start, days, goalMinutes)
    }
    if (lines.isEmpty()) return
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = SleepTheme.surface,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(
                    if (period == InsightPeriod.WEEK) Res.string.report_interpret_week_title
                    else Res.string.report_interpret_month_title
                ),
                style = MaterialTheme.typography.bodyHighlight,
                fontWeight = FontWeight.Bold,
                color = SleepTheme.onBackground,
            )
            lines.forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = "·", style = MaterialTheme.typography.bodyText, color = SleepTheme.primary)
                    Text(
                        text = interpretText(line, period),
                        style = MaterialTheme.typography.bodyText,
                        color = SleepTheme.onBackground,
                    )
                }
            }
        }
    }
}

@Composable
private fun interpretText(line: PeriodInsightWriter.Line, period: InsightPeriod): String = when (line) {
    is PeriodInsightWriter.Line.SleepVsGoal -> {
        val avg = hoursMinutes(line.avgMinutes)
        val goal = hoursMinutes(line.goalMinutes)
        when {
            line.diffMinutes >= 0 ->
                stringResource(Res.string.report_interpret_sleep_enough, avg, goal)
            else -> stringResource(Res.string.report_interpret_sleep_short, avg, goal, hoursMinutes(-line.diffMinutes))
        }
    }
    is PeriodInsightWriter.Line.Latency -> stringResource(
        Res.string.report_interpret_latency,
        line.avgMinutes,
        line.worstDate.month.ordinal + 1,
        line.worstDate.day,
        line.worstMinutes,
    )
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
}

/** 450 → "7시간 30분", 40 → "40분". */
@Composable
private fun hoursMinutes(totalMinutes: Int): String {
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return when {
        h == 0 -> stringResource(Res.string.report_interpret_minutes, m)
        m == 0 -> stringResource(Res.string.report_interpret_hours, h)
        else -> stringResource(Res.string.report_interpret_hours_minutes, h, m)
    }
}
