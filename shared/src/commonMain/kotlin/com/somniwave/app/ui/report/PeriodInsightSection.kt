package com.somniwave.app.ui.report

import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.title
import androidx.compose.material3.Surface
import com.somniwave.app.resources.report_interpret_hours_minutes
import com.somniwave.app.resources.report_interpret_hours
import com.somniwave.app.resources.report_interpret_minutes
import com.somniwave.app.resources.report_interpret_vs_prev_same
import com.somniwave.app.resources.report_interpret_vs_prev_down
import com.somniwave.app.resources.report_interpret_vs_prev_up
import com.somniwave.app.resources.report_interpret_prev_month
import com.somniwave.app.resources.report_interpret_prev_week
import com.somniwave.app.resources.report_interpret_best_worst
import com.somniwave.app.resources.report_interpret_trend_flat
import com.somniwave.app.resources.report_interpret_trend_down
import com.somniwave.app.resources.report_interpret_trend_up
import com.somniwave.app.resources.report_interpret_latency
import com.somniwave.app.resources.report_interpret_sleep_short
import com.somniwave.app.resources.report_interpret_sleep_enough
import com.somniwave.app.resources.report_interpret_month_title
import com.somniwave.app.resources.report_interpret_week_title
import com.somniwave.app.resources.report_interpret_focus_intro
import com.somniwave.app.resources.report_interpret_topic_sleep
import com.somniwave.app.resources.report_interpret_topic_latency
import com.somniwave.app.resources.report_interpret_topic_wake
import com.somniwave.app.resources.report_interpret_topic_noise
import com.somniwave.app.resources.report_interpret_topic_deep
import com.somniwave.app.resources.report_interpret_topic_regularity
import com.somniwave.app.resources.report_interpret_wake
import com.somniwave.app.resources.report_interpret_noise
import com.somniwave.app.resources.report_interpret_noise_quiet
import com.somniwave.app.resources.report_interpret_deep
import com.somniwave.app.resources.report_interpret_deep_up
import com.somniwave.app.resources.report_interpret_deep_down
import com.somniwave.app.resources.report_interpret_regular
import com.somniwave.app.resources.report_interpret_irregular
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.report_interpret_next_week
import com.somniwave.app.resources.report_interpret_next_month
import com.somniwave.app.resources.report_interpret_goal_more_sleep
import com.somniwave.app.resources.report_interpret_goal_faster_onset
import com.somniwave.app.resources.report_interpret_goal_fewer_wakes
import com.somniwave.app.resources.report_interpret_goal_quieter
import com.somniwave.app.resources.report_interpret_goal_regular
import com.somniwave.app.resources.report_interpret_goal_keep
import com.somniwave.app.resources.report_interpret_next_goal
import com.somniwave.app.resources.report_premium_lock_period_title
import com.somniwave.app.ui.component.PremiumLockOverlay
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
import com.somniwave.app.resources.report_metric_sleep_score
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.caption
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import com.somniwave.app.ui.component.ChartStyle
import com.somniwave.app.ui.component.UnitText
import kotlin.math.roundToInt

/** 기간 인사이트의 기간. 리포트 상단 탭(이번 주 / 이번 달)이 정한다. */
enum class InsightPeriod { WEEK, MONTH }

/**
 * 이번 주·이번 달 카드의 "수면 점수 추세" 영역. 예전 점수 막대그래프 자리에 들어간다.
 *
 * 꺾은선 추세 그래프는 모두에게 보여 준다. 지난 주/지난 달 비교 막대는 [PeriodComparisonSection] 으로
 * 분리해 카드 맨 아래(잠들기까지 그래프 밑)에 둔다.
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
    val selectedScore = current?.dailyScores?.get(selectedDate)?.takeIf { it > 0 }
    val average = series.filterNotNull().takeIf { it.isNotEmpty() }?.average()
    val trendTitle = stringResource(
        if (period == InsightPeriod.WEEK) Res.string.report_metric_sleep_score
        else Res.string.report_metric_sleep_score
    )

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
                style = MaterialTheme.typography.body,
                color = SleepTheme.textPrimary,
            )
            selectedScore?.let {
                UnitText(text = stringResource(Res.string.report_period_trend_selected_score, it))
            }
        }
        ScoreTrendChart(series = series, start = start, average = average, selectedIndex = (selectedDate.toEpochDays() - start.toEpochDays()).toInt())
    }
}

/**
 * 프리미엄의 "지난 주/지난 달과 비교" 막대. 주간·월간 카드의 맨 아래(잠들기까지 그래프 밑)에 둔다.
 */
@Composable
fun PeriodComparisonSection(
    period: InsightPeriod,
    current: ReportContract.ReportData?,
    previous: ReportContract.ReportData?,
) {
    val rows = remember(current, previous) { PeriodComparison.build(current, previous) }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionTitle(
            stringResource(
                if (period == InsightPeriod.WEEK) Res.string.report_period_compare_week_title
                else Res.string.report_period_compare_month_title
            )
        )
        ComparisonBars(rows = rows, period = period)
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

/**
 * 일별 점수 막대 + 평균 점선. 아래 "잠들기까지" 그래프와 같은 막대 모양(primary, 12dp, 둥근 끝)이고,
 * 평균선은 위 "수면시간" 그래프의 평균 취침선과 같은 모양이다. 기록 없는 날은 비워 둔다.
 */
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

    // 위 막대 그래프(수면시간·잠들기까지)와 같은 20/80 배치: 왼쪽 20% 에 y축 라벨(0·50·100),
    // 오른쪽 80% 에 하루당 같은 칸을 주고 칸 가운데에 점을 찍어 막대와 세로선이 맞게 한다.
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
            drawRoundRect(
                color = barColor,
                topLeft = Offset(x(i) - barWidthPx / 2f, top),
                size = Size(barWidthPx, (chartHeight - top).coerceAtLeast(1f)),
                cornerRadius = CornerRadius(16.dp.toPx()),
                alpha = if (i == selectedIndex) 1f else 0.85f,
            )
        }
        // 평균선은 막대 위에 그려야 가려지지 않는다.
        drawLine(
            color = avgColor,
            start = Offset(axisEndX, y(average)),
            end = Offset(size.width, y(average)),
            strokeWidth = ChartStyle.averageStroke.toPx(),
            pathEffect = ChartStyle.averageDash,
        )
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
        LegendDot(SleepTheme.textPrimary.copy(alpha = 0.3f), prevLabel)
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
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                style = MaterialTheme.typography.caption,
                color = SleepTheme.textSecondary,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = formatMetric(row.metric, row.current),
                style = MaterialTheme.typography.body,
                color = SleepTheme.textPrimary,
            )
            row.delta?.let { d ->
                Text(
                    text = formatDelta(row.metric, d),
                    style = MaterialTheme.typography.caption,
                    color = SleepTheme.textSecondary,
                    textAlign = TextAlign.End,
                    modifier = Modifier.padding(start = 8.dp).width(64.dp),
                )
            }
        }
        Bar(fraction = (row.current / maxValue).toFloat(), color = SleepTheme.primary)
        row.previous?.let { Bar(fraction = (it / maxValue).toFloat(), color = SleepTheme.textPrimary.copy(alpha = 0.3f)) }
    }
}

@Composable
private fun Bar(fraction: Float, color: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(50))
            .background(SleepTheme.textPrimary.copy(alpha = 0.06f))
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
    /** 온보딩 설문의 고민 보기 key 들과 바라는 변화 key. 이 답에 맞춰 풀이 순서가 바뀐다. */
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(
                    if (period == InsightPeriod.WEEK) Res.string.report_interpret_week_title
                    else Res.string.report_interpret_month_title
                ),
                style = MaterialTheme.typography.body,
                color = SleepTheme.textPrimary,
            )
            // 글머리표 목록 대신 이어지는 문단으로 읽히게 한다. 풀이는 한 문단, 다음 기간 목표는 따로 한 문단.
            val texts = lines.map { line -> line to interpretText(line, period) }
            val body = texts.filter { it.first !is PeriodInsightWriter.Line.NextGoal }.joinToString(" ") { it.second }
            val goal = texts.firstOrNull { it.first is PeriodInsightWriter.Line.NextGoal }?.second
            if (body.isNotEmpty()) {
                Text(text = body, style = MaterialTheme.typography.body, color = SleepTheme.textSecondary)
            }
            if (goal != null) {
                Text(text = goal, style = MaterialTheme.typography.body, color = SleepTheme.textSecondary)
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
    is PeriodInsightWriter.Line.FocusIntro -> stringResource(
        Res.string.report_interpret_focus_intro,
        stringResource(
            when (line.topic) {
                PeriodInsightWriter.Topic.SLEEP -> Res.string.report_interpret_topic_sleep
                PeriodInsightWriter.Topic.LATENCY -> Res.string.report_interpret_topic_latency
                PeriodInsightWriter.Topic.WAKE -> Res.string.report_interpret_topic_wake
                PeriodInsightWriter.Topic.NOISE -> Res.string.report_interpret_topic_noise
                PeriodInsightWriter.Topic.DEEP -> Res.string.report_interpret_topic_deep
                PeriodInsightWriter.Topic.REGULARITY -> Res.string.report_interpret_topic_regularity
            }
        ),
    )
    is PeriodInsightWriter.Line.WakeCount -> stringResource(
        Res.string.report_interpret_wake,
        "${line.avgTimesTenths / 10}.${line.avgTimesTenths % 10}",
        line.worstDate.month.ordinal + 1,
        line.worstDate.day,
        line.worstCount,
    )
    is PeriodInsightWriter.Line.Noise ->
        if (line.loudNights > 0) stringResource(Res.string.report_interpret_noise, line.avgDb, line.loudNights)
        else stringResource(Res.string.report_interpret_noise_quiet, line.avgDb)
    is PeriodInsightWriter.Line.Deep -> {
        val avg = hoursMinutes(line.avgMinutes)
        val delta = line.deltaVsPreviousMinutes
        val prev = stringResource(
            if (period == InsightPeriod.WEEK) Res.string.report_interpret_prev_week else Res.string.report_interpret_prev_month
        )
        when {
            delta == null || delta == 0 -> stringResource(Res.string.report_interpret_deep, avg)
            delta > 0 -> stringResource(Res.string.report_interpret_deep_up, avg, prev, hoursMinutes(delta))
            else -> stringResource(Res.string.report_interpret_deep_down, avg, prev, hoursMinutes(-delta))
        }
    }
    is PeriodInsightWriter.Line.Regularity ->
        if (line.spreadMinutes <= 30) stringResource(Res.string.report_interpret_regular, line.spreadMinutes)
        else stringResource(Res.string.report_interpret_irregular, line.spreadMinutes)
    is PeriodInsightWriter.Line.NextGoal -> {
        val next = stringResource(
            if (period == InsightPeriod.WEEK) Res.string.report_interpret_next_week else Res.string.report_interpret_next_month
        )
        val action = when (line.goal) {
            PeriodInsightWriter.Goal.MORE_SLEEP -> stringResource(Res.string.report_interpret_goal_more_sleep, line.value)
            PeriodInsightWriter.Goal.FASTER_ONSET -> stringResource(Res.string.report_interpret_goal_faster_onset, line.value)
            PeriodInsightWriter.Goal.FEWER_WAKES -> stringResource(Res.string.report_interpret_goal_fewer_wakes, line.value)
            PeriodInsightWriter.Goal.QUIETER -> stringResource(Res.string.report_interpret_goal_quieter, line.value)
            PeriodInsightWriter.Goal.REGULAR_BEDTIME -> stringResource(Res.string.report_interpret_goal_regular, line.value)
            PeriodInsightWriter.Goal.KEEP -> stringResource(Res.string.report_interpret_goal_keep)
        }
        stringResource(Res.string.report_interpret_next_goal, next, action)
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
