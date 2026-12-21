package com.somniwave.app.ui.report

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.somniwave.app.domain.model.SeedMusic
import com.somniwave.app.util.ResourceMapper
import com.somniwave.app.resources.report_set_music_cta
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.somniwave.app.domain.insight.WakeCauseAnalyzer
import com.somniwave.app.enum_.EnvironmentCategory
import com.somniwave.app.enum_.ReportRangeTab
import com.somniwave.app.enum_.SleepStageType
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.common_cancel
import com.somniwave.app.resources.common_delete
import com.somniwave.app.resources.early_bird_report_desc
import com.somniwave.app.resources.early_bird_title
import com.somniwave.app.resources.ic_calendar
import com.somniwave.app.resources.ic_caret_left
import com.somniwave.app.resources.ic_caret_right
import com.somniwave.app.resources.ic_graph
import com.somniwave.app.resources.ic_trash
import com.somniwave.app.resources.insight_wake_title
import com.somniwave.app.resources.report_ai_advice_loading
import com.somniwave.app.resources.report_ai_advice_premium_only
import com.somniwave.app.resources.report_ai_advice_title
import com.somniwave.app.resources.report_calendar_collapse
import com.somniwave.app.resources.report_calendar_expand
import com.somniwave.app.resources.report_calendar_next_month
import com.somniwave.app.resources.report_calendar_next_week
import com.somniwave.app.resources.report_calendar_prev_month
import com.somniwave.app.resources.report_calendar_prev_week
import com.somniwave.app.resources.report_delete_confirm_message
import com.somniwave.app.resources.report_delete_report
import com.somniwave.app.resources.report_interpret_hours_minutes
import com.somniwave.app.resources.report_interpret_minutes
import com.somniwave.app.resources.report_medical_disclaimer
import com.somniwave.app.resources.report_metric_avg
import com.somniwave.app.resources.report_metric_avg_format
import com.somniwave.app.resources.report_metric_sleep_duration
import com.somniwave.app.resources.report_metric_sleep_latency
import com.somniwave.app.resources.report_metric_sleep_score
import com.somniwave.app.resources.report_no_audio_record_disclaimer
import com.somniwave.app.resources.report_no_record
import com.somniwave.app.resources.report_notice_description
import com.somniwave.app.resources.report_notice_title
import com.somniwave.app.resources.report_premium_lock_insight_title
import com.somniwave.app.resources.report_preparing_description
import com.somniwave.app.resources.report_preparing_title
import com.somniwave.app.resources.report_recommendation_feedback_better
import com.somniwave.app.resources.report_recommendation_feedback_worse
import com.somniwave.app.resources.report_score_excellent
import com.somniwave.app.resources.report_score_fair
import com.somniwave.app.resources.report_score_good
import com.somniwave.app.resources.report_score_poor
import com.somniwave.app.resources.report_section_noise
import com.somniwave.app.resources.report_section_sleep_stages
import com.somniwave.app.resources.report_select_record_hint
import com.somniwave.app.resources.report_selected_date_latency_label
import com.somniwave.app.resources.report_selected_date_noise_label
import com.somniwave.app.resources.report_selected_date_noise_value
import com.somniwave.app.resources.report_selected_date_score_title
import com.somniwave.app.resources.report_selected_date_sleep_label
import com.somniwave.app.resources.report_session_unavailable_description
import com.somniwave.app.resources.report_session_unavailable_title
import com.somniwave.app.resources.report_unit_hour
import com.somniwave.app.resources.report_unit_minute
import com.somniwave.app.resources.report_unit_point
import com.somniwave.app.resources.report_weekday_fri
import com.somniwave.app.resources.report_weekday_mon
import com.somniwave.app.resources.report_weekday_sat
import com.somniwave.app.resources.report_weekday_sun
import com.somniwave.app.resources.report_weekday_thu
import com.somniwave.app.resources.report_weekday_tue
import com.somniwave.app.resources.report_weekday_wed
import com.somniwave.app.resources.tracking_stage_awake
import com.somniwave.app.resources.tracking_stage_deep
import com.somniwave.app.resources.tracking_stage_light
import com.somniwave.app.resources.tracking_stage_rem
import com.somniwave.app.ui.component.ChartLegend
import com.somniwave.app.ui.component.ChartStyle
import com.somniwave.app.ui.component.CustomDialog
import com.somniwave.app.ui.component.DialogAction
import com.somniwave.app.ui.component.EarlyBirdBanner
import com.somniwave.app.ui.component.EnvironmentChart
import com.somniwave.app.ui.component.EnvironmentValues
import com.somniwave.app.ui.component.MonthCalendarDayCell
import com.somniwave.app.ui.component.MonthCalendarGrid
import com.somniwave.app.ui.component.PremiumLockOverlay
import com.somniwave.app.ui.component.SelectableTabGroup
import com.somniwave.app.ui.component.SleepScoreHalfDonut
import com.somniwave.app.ui.component.SleepStageDonut
import com.somniwave.app.ui.component.rememberStageBreakdown
import com.somniwave.app.ui.component.toStatus
import com.somniwave.app.ui.theme.IconSize
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.SleepTheme.primary
import com.somniwave.app.ui.theme.SleepTheme.secondary
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.caption
import com.somniwave.app.ui.theme.getColorForStage
import com.somniwave.app.ui.theme.title
import com.somniwave.app.ui.tracking.TrackingContract
import com.somniwave.app.util.ChartUtil
import com.somniwave.app.util.ChartUtil.scoreToY
import com.somniwave.app.util.ChartUtil.timeToY
import com.somniwave.app.util.DateTimeUtil.formatCalendarMonth
import com.somniwave.app.util.DateTimeUtil.formatCalendarWeek
import com.somniwave.app.util.DateTimeUtil.formatDate
import com.somniwave.app.util.DateTimeUtil.formatDateLabel
import com.somniwave.app.util.DateTimeUtil.formatSleepDurationFromMillis
import com.somniwave.app.util.DateTimeUtil.to24TimeString
import com.somniwave.app.util.NoiseAwakeningCorrelator
import com.somniwave.app.util.RecommendationFeedback
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlinx.datetime.todayIn

data class LegendItem(
    val label: String,
    val color: Color,
    val duration: Long,
    val percent: Int,
    val stage: SleepStageType? = null,
)

enum class ReportMetric(val labelRes: StringResource) {
    SLEEP_DURATION(Res.string.report_metric_sleep_duration),
    SLEEP_SCORE(Res.string.report_metric_sleep_score),
    SLEEP_LATENCY(Res.string.report_metric_sleep_latency),
    AVG_NOISE(Res.string.report_metric_avg),
}

data class ComparisonItem(
    val metric: ReportMetric,
    val value: Int? = null,
    val valueText: AnnotatedString,
    val isIncrease: Boolean? = null,
)

val BAR_WIDTH = 12.dp
val X_AXIS_PADDING = 16.dp
val Y_AXIS_PADDING = 16.dp
val LABEL_WIDTH = 96.dp
val CHART_TOP_PADDING = 24.dp
val AXIS_BOTTOM_INSET = 2.dp

val SleepStageType.stageNameRes: StringResource
    get() = when (this) {
        SleepStageType.AWAKE -> Res.string.tracking_stage_awake
        SleepStageType.LIGHT -> Res.string.tracking_stage_light
        SleepStageType.REM -> Res.string.tracking_stage_rem
        SleepStageType.DEEP -> Res.string.tracking_stage_deep
    }

interface ChartDataEntity {
    val date: LocalDate
    val labelText: String
}

data class ChartWeekDay(
    val isoDayNumber: Int,
    override val date: LocalDate,
    override val labelText: String
) : ChartDataEntity

@Composable
fun rememberSleepTimeStyles(): Triple<SpanStyle, SpanStyle, TextStyle> {
    val sectionStyle = MaterialTheme.typography.title.toSpanStyle().copy(
        SleepTheme.textPrimary,
    )
    val bodyStyle = MaterialTheme.typography.body.toSpanStyle().copy(
        SleepTheme.textSecondary
    )
    val labelStyle = MaterialTheme.typography.caption.copy(
        SleepTheme.textTertiary,
    )
    return Triple(sectionStyle, bodyStyle, labelStyle)
}

fun String.toAnnotatedString(
    baseSectionStyle: SpanStyle,
    baseBodyStyle: SpanStyle,
    unitLabels: List<String>
): AnnotatedString {
    val text = this
    return buildAnnotatedString {
        withStyle(style = baseSectionStyle) { append(text) }
        unitLabels.forEach { label ->
            if (label.isBlank()) return@forEach
            var index = text.indexOf(label)
            while (index != -1) {
                addStyle(style = baseBodyStyle, start = index, end = index + label.length)
                index = text.indexOf(label, index + 1)
            }
        }
    }
}

@Composable
fun ReportContent(
    trackingState: TrackingContract.State,
    reportState: ReportContract.State,
    isUserPremium: Boolean = false,
    isGuest: Boolean = false,
    onToggleCalendarExpanded: (Boolean) -> Unit,
    onDateSelected: (LocalDate) -> Unit,
    onPrevClicked: (DateTimeUnit.DateBased) -> Unit,
    onNextClicked: (DateTimeUnit.DateBased) -> Unit,
    onReportDeleteClicked: (String) -> Unit,
    onConfirmDelete: (String) -> Unit,
    onDismissDeleteDialog: () -> Unit,
    onUpgradeClicked: () -> Unit = {},
    onRequestAdvice: () -> Unit = {},
    recommendedMusic: SeedMusic? = null,
    onSetRecommendedMusic: (SeedMusic) -> Unit = {},
) {
    LaunchedEffect(reportState.reportData?.sessionId, reportState.isPreview, isUserPremium) {
        onRequestAdvice()
    }

    val (baseSectionStyle, baseBodyStyle, labelStyle) = rememberSleepTimeStyles()
    val hourUnit = stringResource(Res.string.report_unit_hour)
    val minuteUnit = stringResource(Res.string.report_unit_minute)
    val pointUnit = stringResource(Res.string.report_unit_point)
    val unitLabels = listOf(hourUnit, minuteUnit, pointUnit)

    val weekStartDate = remember(reportState.date) {
        reportState.date.minus(
            (reportState.date.dayOfWeek.isoDayNumber - 1).toLong(),
            DateTimeUnit.DAY
        )
    }
    val xLabels = remember(weekStartDate) {
        buildCalendarLabels(startDate = weekStartDate)
    }
    var rangeItem by remember { mutableStateOf(ReportRangeTab.TODAY) }
    var selectedWakeEvent by remember(reportState.reportData?.sessionId) {
        mutableStateOf<WakeCauseAnalyzer.WakeEvent?>(null)
    }
    val wakeHighlightFraction = remember(selectedWakeEvent, reportState.reportData) {
        val data = reportState.reportData
        val event = selectedWakeEvent
        if (data == null || event == null) null else NoiseAwakeningCorrelator.sessionFraction(
            data,
            event.start
        )
    }

    val values = reportState.reportData?.let { data ->
        val nList = data.environmentHistory.map { it.noise }.filter { it > 0 }
        val nObservedMax = nList.maxOrNull() ?: 0f
        val nObservedMin = nList.minOrNull() ?: 0f

        EnvironmentValues(
            noiseAvg = data.avgNoise,
            noiseMax = maxOf(nObservedMax, NOISE_CHART_MAX),
            noiseMin = minOf(nObservedMin, NOISE_CHART_MIN),
            isNoiseDanger = data.isNoiseDanger,
            history = data.environmentHistory
        )
    } ?: EnvironmentValues()

    val targetDate = reportState.date
    val prevTargetDate = targetDate.minus(1, DateTimeUnit.DAY)

    val bedTime = if (reportState.isPreview) reportState.reportData?.dailyBedTimes?.get(targetDate)
        ?: reportState.reportData?.bedTime ?: trackingState.trackingStartTime
    else reportState.reportData?.bedTime ?: trackingState.trackingStartTime
    val prevBedTime = reportState.prevDayReportData?.dailyBedTimes?.get(prevTargetDate)
        ?: reportState.prevDayReportData?.bedTime
        ?: reportState.reportData?.dailyBedTimes?.get(prevTargetDate)
        ?: bedTime

    val wakeTime =
        reportState.reportData?.dailyWakeTimes?.get(targetDate) ?: reportState.reportData?.wakeTime
        ?: trackingState.trackingEndTime
    val prevWakeTime = reportState.prevDayReportData?.dailyWakeTimes?.get(prevTargetDate)
        ?: reportState.prevDayReportData?.wakeTime
        ?: reportState.reportData?.dailyWakeTimes?.get(prevTargetDate)
        ?: wakeTime

    val sleepDurationMillis = remember(reportState.reportData) {
        (reportState.reportData?.sleepMinutes ?: 0.0).toLong() * 60 * 1000
    }
    val prevSleepDurationMillis = remember(prevBedTime, prevWakeTime) {
        (reportState.prevDayReportData?.sleepMinutes ?: 0).toLong() * 60 * 1000
    }

    val rawScore =
        reportState.reportData?.dailyScores?.get(targetDate) ?: reportState.reportData?.sleepScore
        ?: 0
    val prevScore = reportState.prevDayReportData?.dailyScores?.get(prevTargetDate)
        ?: reportState.prevDayReportData?.sleepScore
        ?: reportState.reportData?.dailyScores?.get(prevTargetDate)
        ?: 0

    val latencyMinutes = reportState.reportData?.dailySleepLatencyMinutes?.get(targetDate)
        ?: reportState.reportData?.sleepLatencyMinutes
        ?: 0.0
    val prevLatencyMinutes =
        reportState.prevDayReportData?.dailySleepLatencyMinutes?.get(prevTargetDate)
            ?: reportState.prevDayReportData?.sleepLatencyMinutes
            ?: 0.0
    val latencyMillis = (latencyMinutes * 60000).toLong()
    val prevLatencyMillis = (prevLatencyMinutes * 60000).toLong()

    val bedTimeText = bedTime.to24TimeString()
    val wakeTimeText = wakeTime.to24TimeString()
    val durationText = formatSleepDurationFromMillis(sleepDurationMillis, hourUnit, minuteUnit)
        .toAnnotatedString(baseSectionStyle, baseBodyStyle, unitLabels)
    val scoreText =
        "${rawScore}$pointUnit".toAnnotatedString(baseSectionStyle, baseBodyStyle, unitLabels)
    val latencyText = formatSleepDurationFromMillis(latencyMillis, hourUnit, minuteUnit)
        .toAnnotatedString(baseSectionStyle, baseBodyStyle, unitLabels)

    val weekDailySleeps =
        reportState.weeklyChartData?.dailySleepMinutes?.values?.filter { it > 0.0 }.orEmpty()
    val avgDurationMinutes = weekDailySleeps.takeIf { it.isNotEmpty() }?.average()
        ?: reportState.weeklyChartData?.averageSleepMinutes?.takeIf { it > 0 }?.toDouble()
        ?: 0.0
    val avgDurationMillis = remember(avgDurationMinutes) {
        (avgDurationMinutes * 60_000.0).toLong()
    }
    val prevAvgDurationMinutes = reportState.prevWeeklyChartData?.dailySleepMinutes
        ?.values?.filter { it > 0.0 }?.takeIf { it.isNotEmpty() }?.average()
        ?: reportState.prevWeeklyChartData?.averageSleepMinutes?.takeIf { it > 0 }?.toDouble()
        ?: 0.0
    val prevAvgDurationMillis = remember(prevAvgDurationMinutes) {
        (prevAvgDurationMinutes * 60_000.0).toLong()
    }

    val weekDailyScores =
        reportState.weeklyChartData?.dailyScores?.values?.filter { it > 0 }.orEmpty()
    val avgScore = weekDailyScores.takeIf { it.isNotEmpty() }?.average()
        ?: reportState.weeklyChartData?.averageScore?.takeIf { it > 0 }?.toDouble()
        ?: reportState.weeklyChartData?.sleepScore?.takeIf { it > 0 }?.toDouble()
        ?: 0.0
    val prevWeekDailyScores =
        reportState.prevWeeklyChartData?.dailyScores?.values?.filter { it > 0 }.orEmpty()
    val prevAvgScore = prevWeekDailyScores.takeIf { it.isNotEmpty() }?.average()
        ?: reportState.prevWeeklyChartData?.averageScore?.takeIf { it > 0 }?.toDouble()
        ?: reportState.prevWeeklyChartData?.sleepScore?.takeIf { it > 0 }?.toDouble()
        ?: 0.0

    val weekDailyLatencies =
        reportState.weeklyChartData?.dailySleepLatencyMinutes?.values?.filter { it > 0.0 }.orEmpty()
    val avgLatencyMinutes = reportState.weeklyChartData?.averageLatencyMinutes?.takeIf { it > 0.0 }
        ?: weekDailyLatencies.takeIf { it.isNotEmpty() }?.average()
        ?: reportState.weeklyChartData?.sleepLatencyMinutes?.takeIf { it > 0.0 }
        ?: 0.0
    val prevWeekDailyLatencies =
        reportState.prevWeeklyChartData?.dailySleepLatencyMinutes?.values?.filter { it > 0.0 }
            .orEmpty()
    val prevAvgLatencyMinutes =
        reportState.prevWeeklyChartData?.averageLatencyMinutes?.takeIf { it > 0.0 }
            ?: prevWeekDailyLatencies.takeIf { it.isNotEmpty() }?.average()
            ?: reportState.prevWeeklyChartData?.sleepLatencyMinutes?.takeIf { it > 0.0 }
            ?: 0.0
    val avgLatencyMillis = (avgLatencyMinutes * 60000).toLong()
    val prevAvgLatencyMillis = (prevAvgLatencyMinutes * 60000).toLong()

    val avgDurationText = formatAverageMinutes(avgDurationMinutes, hourUnit, minuteUnit)
        .toAnnotatedString(baseSectionStyle, baseBodyStyle, unitLabels)
    val avgScoreText =
        "${formatAverageNumber(avgScore)}$pointUnit".toAnnotatedString(baseSectionStyle, baseBodyStyle, unitLabels)
    val avgLatencyText = formatAverageMinutes(avgLatencyMinutes, hourUnit, minuteUnit)
        .toAnnotatedString(baseSectionStyle, baseBodyStyle, unitLabels)

    val noiseAvgText = buildAnnotatedString {
        withStyle(baseSectionStyle) { append(values.noiseAvg.roundToInt().toString()) }
        withStyle(baseBodyStyle) { append("dB") }
    }
    val dailyItems = listOf(
        ComparisonItem(
            metric = ReportMetric.SLEEP_DURATION,
            valueText = durationText,
            isIncrease = sleepDurationMillis > prevSleepDurationMillis
        ),
        ComparisonItem(
            metric = ReportMetric.SLEEP_SCORE,
            valueText = scoreText,
            isIncrease = rawScore > prevScore
        ),
        ComparisonItem(
            metric = ReportMetric.SLEEP_LATENCY,
            valueText = latencyText,
            isIncrease = latencyMillis > prevLatencyMillis
        ),
        ComparisonItem(
            metric = ReportMetric.AVG_NOISE,
            valueText = noiseAvgText,
        ),
    )
    val weeklyItems = listOf(
        ComparisonItem(
            metric = ReportMetric.SLEEP_DURATION,
            valueText = avgDurationText,
            isIncrease = avgDurationMillis > prevAvgDurationMillis
        ),
        ComparisonItem(
            metric = ReportMetric.SLEEP_SCORE,
            valueText = avgScoreText,
            isIncrease = avgScore > prevAvgScore
        ),
        ComparisonItem(
            metric = ReportMetric.SLEEP_LATENCY,
            valueText = avgLatencyText,
            isIncrease = avgLatencyMillis > prevAvgLatencyMillis
        ),
    )

    val monthData = reportState.previewDemo?.monthData?.takeIf { reportState.isPreview }
        ?: reportState.monthlyChartData
    val prevMonthData = reportState.previewDemo?.prevMonthData?.takeIf { reportState.isPreview }
        ?: reportState.prevMonthlyChartData

    val monthAvgMinutes = monthData?.dailySleepMinutes?.values?.filter { it > 0.0 }
        ?.takeIf { it.isNotEmpty() }?.average()
        ?: monthData?.averageSleepMinutes?.takeIf { it > 0 }?.toDouble()
        ?: 0.0
    val prevMonthAvgMinutes = prevMonthData?.dailySleepMinutes?.values?.filter { it > 0.0 }
        ?.takeIf { it.isNotEmpty() }?.average()
        ?: prevMonthData?.averageSleepMinutes?.takeIf { it > 0 }?.toDouble()
        ?: 0.0
    val monthAvgDurationMillis = (monthAvgMinutes * 60_000.0).toLong()
    val prevMonthAvgDurationMillis = (prevMonthAvgMinutes * 60_000.0).toLong()

    val monthAvgScore = monthData?.dailyScores?.values?.filter { it > 0 }
        ?.takeIf { it.isNotEmpty() }?.average()
        ?: monthData?.averageScore?.takeIf { it > 0 }?.toDouble()
        ?: 0.0
    val prevMonthAvgScore = prevMonthData?.dailyScores?.values?.filter { it > 0 }
        ?.takeIf { it.isNotEmpty() }?.average()
        ?: prevMonthData?.averageScore?.takeIf { it > 0 }?.toDouble()
        ?: 0.0

    val monthAvgLatency = monthData?.averageLatencyMinutes?.takeIf { it > 0.0 }
        ?: monthData?.dailySleepLatencyMinutes?.values?.filter { it > 0.0 }
            ?.takeIf { it.isNotEmpty() }?.average()
        ?: 0.0
    val prevMonthAvgLatency = prevMonthData?.averageLatencyMinutes?.takeIf { it > 0.0 }
        ?: prevMonthData?.dailySleepLatencyMinutes?.values?.filter { it > 0.0 }
            ?.takeIf { it.isNotEmpty() }?.average()
        ?: 0.0
    val monthAvgLatencyMillis = (monthAvgLatency * 60000).toLong()
    val prevMonthAvgLatencyMillis = (prevMonthAvgLatency * 60000).toLong()

    val monthlyItems = listOf(
        ComparisonItem(
            metric = ReportMetric.SLEEP_DURATION,
            valueText = formatAverageMinutes(monthAvgMinutes, hourUnit, minuteUnit)
                .toAnnotatedString(baseSectionStyle, baseBodyStyle, unitLabels),
            isIncrease = monthAvgDurationMillis > prevMonthAvgDurationMillis
        ),
        ComparisonItem(
            metric = ReportMetric.SLEEP_SCORE,
            valueText = "${formatAverageNumber(monthAvgScore)}$pointUnit".toAnnotatedString(
                baseSectionStyle,
                baseBodyStyle,
                unitLabels
            ),
            isIncrease = monthAvgScore > prevMonthAvgScore
        ),
        ComparisonItem(
            metric = ReportMetric.SLEEP_LATENCY,
            valueText = formatAverageMinutes(monthAvgLatency, hourUnit, minuteUnit)
                .toAnnotatedString(baseSectionStyle, baseBodyStyle, unitLabels),
            isIncrease = monthAvgLatencyMillis > prevMonthAvgLatencyMillis
        ),
    )

    val textMeasurer = rememberTextMeasurer()
    val showPreviewOverlay = !reportState.hasAnySession && !reportState.isAwaitingSession

    Column(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            Column(
                modifier = Modifier
                    .padding(8.dp)
                    .fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ReportHeader(
                    reportState = reportState,
                    rangeItem = rangeItem,
                    onSelectItem = { rangeItem = it },
                    onToggleCalendar = { onToggleCalendarExpanded(!reportState.isCalendarExpanded) },
                )
                Calendar(
                    reportState = reportState,
                    selectedDate = reportState.date,
                    onDateSelected = { onDateSelected(it) },
                    onPrevClicked = { onPrevClicked(it) },
                    onNextClicked = { onNextClicked(it) },
                )
                if (reportState.isCalendarExpanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val selectedData = reportState.reportData
                        SelectedDateScoreCard(
                            score = selectedData?.dailyScores?.get(reportState.date)
                                ?: selectedData?.sleepScore,
                            sleepMinutes = selectedData?.dailySleepMinutes?.get(reportState.date),
                            latencyMinutes = selectedData?.dailySleepLatencyMinutes?.get(reportState.date),
                            avgNoise = selectedData?.dailyAvgNoises?.get(reportState.date),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                when (rangeItem) {
                                    ReportRangeTab.TODAY -> DailyReportCard(
                                        reportState = reportState,
                                        sleepDurationMillis = sleepDurationMillis,
                                        targetDate = targetDate,
                                        reportData = reportState.reportData,
                                        score = rawScore,
                                        bedTimeText = bedTimeText,
                                        wakeTimeText = wakeTimeText,
                                        values = values,
                                        labelStyle = labelStyle,
                                        dailyItems = dailyItems,
                                        noiseHighlightFraction = wakeHighlightFraction,
                                    )

                                    ReportRangeTab.WEEK, ReportRangeTab.MONTH -> {
                                        val periodDemo =
                                            reportState.previewDemo.takeIf { reportState.isPreview }
                                        val period =
                                            if (rangeItem == ReportRangeTab.MONTH) InsightPeriod.MONTH else InsightPeriod.WEEK
                                        val scoreTrend: @Composable () -> Unit = {
                                            PeriodInsightSection(
                                                period = period,
                                                selectedDate = reportState.date,
                                                weekStartDate = weekStartDate,
                                                weekData = reportState.weeklyChartData,
                                                prevWeekData = periodDemo?.prevWeekData
                                                    ?: reportState.prevWeeklyChartData,
                                                monthData = periodDemo?.monthData
                                                    ?: reportState.monthlyChartData,
                                                prevMonthData = periodDemo?.prevMonthData
                                                    ?: reportState.prevMonthlyChartData,
                                            )
                                        }
                                        val periodComparison: @Composable () -> Unit = {
                                            if (isUserPremium && !isGuest) {
                                                val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
                                                val periodEnd = if (period == InsightPeriod.WEEK) {
                                                    weekStartDate.plus(6, DateTimeUnit.DAY)
                                                } else {
                                                    LocalDate(reportState.date.year, reportState.date.month, 1)
                                                        .plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY)
                                                }
                                                val periodStart = if (period == InsightPeriod.WEEK) weekStartDate
                                                else LocalDate(reportState.date.year, reportState.date.month, 1)
                                                val useReferenceRanges = today in periodStart..periodEnd
                                                PeriodComparisonSection(
                                                    period = period,
                                                    current = if (period == InsightPeriod.WEEK) reportState.weeklyChartData
                                                    else periodDemo?.monthData
                                                        ?: reportState.monthlyChartData,
                                                    previous = if (period == InsightPeriod.WEEK) periodDemo?.prevWeekData
                                                        ?: reportState.prevWeeklyChartData
                                                    else periodDemo?.prevMonthData
                                                        ?: reportState.prevMonthlyChartData,
                                                    useReferenceRanges = useReferenceRanges,
                                                    targetSleepMinutes = reportState.sleepGoalMinutes,
                                                )
                                            }
                                        }
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (rangeItem == ReportRangeTab.WEEK) {
                                                WeeklyReportCard(
                                                    reportState = reportState,
                                                    labelStyle = labelStyle,
                                                    xLabels = xLabels,
                                                    textMeasurer = textMeasurer,
                                                    items = weeklyItems,
                                                    scoreTrend = scoreTrend,
                                                    periodComparison = periodComparison,
                                                )
                                            } else {
                                                MonthlyReportCard(
                                                    items = monthlyItems,
                                                    reportState = reportState,
                                                    monthData = periodDemo?.monthData
                                                        ?: reportState.monthlyChartData,
                                                    labelStyle = labelStyle,
                                                    textMeasurer = textMeasurer,
                                                    scoreTrend = scoreTrend,
                                                    periodComparison = periodComparison,
                                                )
                                            }
                                            if (isUserPremium && !isGuest) {
                                                PeriodInterpretationCard(
                                                    period = period,
                                                    selectedDate = reportState.date,
                                                    weekStartDate = weekStartDate,
                                                    current = if (period == InsightPeriod.WEEK) reportState.weeklyChartData
                                                    else periodDemo?.monthData
                                                        ?: reportState.monthlyChartData,
                                                    previous = if (period == InsightPeriod.WEEK) periodDemo?.prevWeekData
                                                        ?: reportState.prevWeeklyChartData
                                                    else periodDemo?.prevMonthData
                                                        ?: reportState.prevMonthlyChartData,
                                                    goalMinutes = reportState.sleepGoalMinutes,
                                                    concernKeys = reportState.surveyConcerns,
                                                    desiredChangeKey = reportState.surveyDesiredChange,
                                                )
                                            } else {
                                                ReportEarlyBirdBanner(
                                                    reportState,
                                                    isUserPremium,
                                                    onUpgradeClicked
                                                )
                                                PeriodPremiumLockCard(
                                                    period = period,
                                                    onUnlockClick = onUpgradeClicked
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (rangeItem == ReportRangeTab.TODAY && !reportState.isPreview) {
                                reportState.reportData?.smartWake?.let { SmartWakeResultCard(it) }
                            }

                            if (rangeItem == ReportRangeTab.TODAY) {
                                val todayDemo =
                                    reportState.previewDemo.takeIf { reportState.isPreview }
                                val demoAdviceText by produceState<String?>(null, todayDemo) {
                                    value = todayDemo?.adviceFindings
                                        ?.map {
                                            it.localizedFallbackText(
                                                reportState.date.toEpochDays().toInt()
                                            )
                                        }
                                        ?.joinToString(separator = "\n\n")
                                }
                                ReportEarlyBirdBanner(reportState, isUserPremium, onUpgradeClicked)
                                PremiumReportSections(
                                    reportData = reportState.reportData
                                        ?: DemoReportFactory.createPreviewData(
                                            1L,
                                            reportState.date
                                        ),
                                    previousDay = reportState.prevDayReportData,
                                    recentAverage = reportState.recentAverage,
                                    adviceState = when {
                                        todayDemo == null -> reportState.sleepAdvice
                                        demoAdviceText == null -> ReportContract.SleepAdviceUiState.Loading
                                        else -> ReportContract.SleepAdviceUiState.Ready(
                                            demoAdviceText.orEmpty()
                                        )
                                    },
                                    isUserPremium = isUserPremium,
                                    isGuest = false,
                                    onUpgradeClicked = onUpgradeClicked,
                                    wakeTimeline = todayDemo?.wakeTimeline
                                        ?: reportState.wakeTimeline,
                                    selectedWakeEvent = selectedWakeEvent,
                                    onWakeEventClick = { event ->
                                        selectedWakeEvent =
                                            if (selectedWakeEvent == event) null else event
                                    },
                                    recommendedMusic = recommendedMusic,
                                    onSetRecommendedMusic = onSetRecommendedMusic,
                                )
                            }
                        }

                        if (!reportState.isPreview) {
                            IconButton(
                                modifier = Modifier.size(IconSize.Default),
                                onClick = {
                                    reportState.reportData?.let {
                                        onReportDeleteClicked(it.sessionId)
                                    }
                                }
                            ) {
                                Icon(
                                    modifier = Modifier.size(IconSize.Default),
                                    painter = painterResource(Res.drawable.ic_trash),
                                    contentDescription = stringResource(Res.string.report_delete_report),
                                    tint = SleepTheme.error
                                )
                            }
                        }
                    }
                }
            }
        }

        when {
            reportState.isAwaitingSession -> PreviewNoticeBar(
                title = stringResource(Res.string.report_preparing_title),
                description = stringResource(Res.string.report_preparing_description),
            )

            reportState.sessionUnavailable -> PreviewNoticeBar(
                title = stringResource(Res.string.report_session_unavailable_title),
                description = stringResource(Res.string.report_session_unavailable_description),
            )

            showPreviewOverlay -> PreviewNoticeBar(
                title = stringResource(Res.string.report_notice_title),
                description = stringResource(Res.string.report_notice_description),
            )
        }

        if (!showPreviewOverlay) {
            Text(
                text = stringResource(Res.string.report_medical_disclaimer) + "\n" + stringResource(
                    Res.string.report_no_audio_record_disclaimer
                ),
                style = MaterialTheme.typography.caption,
                color = SleepTheme.textTertiary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .padding(bottom = 8.dp),
            )
        }
        if (reportState.showDeleteDialog && reportState.pendingDeleteSessionId != null) {
            CustomDialog(
                onDismissRequest = onDismissDeleteDialog,
                title = stringResource(Res.string.report_delete_report),
                message = stringResource(Res.string.report_delete_confirm_message),
                confirm = DialogAction(
                    text = stringResource(Res.string.common_delete),
                    isDestructive = true,
                    onClick = { onConfirmDelete(reportState.pendingDeleteSessionId) },
                ),
                dismiss = DialogAction(
                    text = stringResource(Res.string.common_cancel),
                    onClick = onDismissDeleteDialog,
                ),
            )
        }
    }
}

@Composable
fun PreviewNoticeBar(
    modifier: Modifier = Modifier,
    title: String,
    description: String,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.title,
            color = SleepTheme.textPrimary,
            textAlign = TextAlign.Center
        )
        Text(
            text = description,
            style = MaterialTheme.typography.caption,
            textAlign = TextAlign.Center,
            color = SleepTheme.textTertiary,
        )
    }
}

const val CHART_Y_AXIS_FRACTION = 0.2f
val CHART_Y_LABEL_GAP = 8.dp

@Composable
fun Calendar(
    reportState: ReportContract.State,
    selectedDate: LocalDate,
    onDateSelected: (LocalDate) -> Unit,
    onPrevClicked: (DateTimeUnit.DateBased) -> Unit,
    onNextClicked: (DateTimeUnit.DateBased) -> Unit,
    modifier: Modifier = Modifier,
    isExpanded: Boolean = reportState.isCalendarExpanded,
) {
    val currentDayOfWeekNum = selectedDate.dayOfWeek.isoDayNumber
    val weekStartDate = selectedDate.minus((currentDayOfWeekNum - 1).toLong(), DateTimeUnit.DAY)
    val weekDates = (0 until 7).map { weekStartDate.plus(it.toLong(), DateTimeUnit.DAY) }

    val dailyScores = reportState.reportData?.dailyScores ?: emptyMap()

    val calendarTitleText =
        if (isExpanded) formatCalendarMonth(reportState.date) else formatCalendarWeek(
            reportState.date
        )

    val unit = if (isExpanded) DateTimeUnit.MONTH else DateTimeUnit.WEEK
    val prevDescription = if (isExpanded) stringResource(Res.string.report_calendar_prev_month)
    else stringResource(Res.string.report_calendar_prev_week)
    val nextDescription = if (isExpanded) stringResource(Res.string.report_calendar_next_month)
    else stringResource(Res.string.report_calendar_next_week)

    val prevTargetDate =
        if (isExpanded) reportState.date.minus(1, DateTimeUnit.MONTH)
        else reportState.date.minus(1, DateTimeUnit.WEEK)
    val nextTargetDate =
        if (isExpanded) reportState.date.plus(1, DateTimeUnit.MONTH)
        else reportState.date.plus(1, DateTimeUnit.WEEK)

    val hasSessionInPrev = remember(
        prevTargetDate,
        isExpanded,
        reportState.sessionDates,
        reportState.isPreview
    ) {
        if (reportState.isPreview) true
        else {
            val (start, end) = getTargetRange(prevTargetDate, isExpanded)
            reportState.sessionDates.any { it in start..end }
        }
    }
    val hasSessionInNext = remember(
        nextTargetDate,
        isExpanded,
        reportState.sessionDates,
        reportState.isPreview
    ) {
        if (reportState.isPreview) true
        else {
            val (start, end) = getTargetRange(nextTargetDate, isExpanded)
            reportState.sessionDates.any { it in start..end }
        }
    }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .clip(RoundedCornerShape(16.dp))
            .background(color = SleepTheme.surface)
            .animateContentSize(),
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    enabled = hasSessionInPrev,
                    onClick = { onPrevClicked(unit) },
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_caret_left),
                        contentDescription = prevDescription,
                        tint = if (hasSessionInPrev) SleepTheme.iconPrimary else SleepTheme.textTertiary,
                        modifier = Modifier.size(IconSize.Default)
                    )
                }
                Text(
                    text = calendarTitleText,
                    style = MaterialTheme.typography.title,
                    color = SleepTheme.textPrimary
                )
                IconButton(
                    enabled = hasSessionInNext,
                    onClick = { onNextClicked(unit) },
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_caret_right),
                        contentDescription = nextDescription,
                        tint = if (hasSessionInNext) SleepTheme.iconPrimary else SleepTheme.textTertiary,
                        modifier = Modifier.size(IconSize.Default)
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val weekdayLabels = listOf(
                    stringResource(Res.string.report_weekday_mon),
                    stringResource(Res.string.report_weekday_tue),
                    stringResource(Res.string.report_weekday_wed),
                    stringResource(Res.string.report_weekday_thu),
                    stringResource(Res.string.report_weekday_fri),
                    stringResource(Res.string.report_weekday_sat),
                    stringResource(Res.string.report_weekday_sun),
                )
                weekdayLabels.forEach { day ->
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(
                            text = day,
                            style = MaterialTheme.typography.body,
                            color = SleepTheme.textSecondary
                        )
                    }
                }
            }
            if (isExpanded) {
                MonthCalendarGrid(
                    modifier = Modifier.fillMaxWidth(),
                    displayMonth = selectedDate,
                    selectedDate = selectedDate,
                    markedDates = reportState.sessionDates,
                    dailyScores = dailyScores,
                    onDateSelected = onDateSelected,
                    showWeekdayHeader = false,
                    treatAllAsMarked = reportState.isPreview,
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    weekDates.forEach { date ->
                        val hasValidData =
                            reportState.isPreview || reportState.sessionDates.contains(date)
                        MonthCalendarDayCell(
                            modifier = Modifier
                                .height(44.dp)
                                .weight(1f),
                            date = date,
                            isSelected = date == selectedDate,
                            hasData = hasValidData,
                            score = if (hasValidData) dailyScores[date] ?: 0 else null,
                            onClick = { onDateSelected(date) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectedDateScoreCard(
    score: Int?,
    sleepMinutes: Double?,
    latencyMinutes: Double?,
    avgNoise: Float?,
    modifier: Modifier = Modifier,
) {
    val dateText = stringResource(Res.string.report_selected_date_score_title)
    val hasScore = score != null && score > 0
    Surface(
        modifier = modifier.clip(RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        color = SleepTheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = dateText,
                        style = MaterialTheme.typography.body,
                        color = SleepTheme.textSecondary,
                    )
                    Text(
                        text = stringResource(
                            when {
                                score == null || score <= 0 -> Res.string.report_select_record_hint
                                score >= 81 -> Res.string.report_score_excellent
                                score >= 61 -> Res.string.report_score_good
                                score >= 41 -> Res.string.report_score_fair
                                else -> Res.string.report_score_poor
                            }
                        ),
                        style = MaterialTheme.typography.body,
                        color = SleepTheme.textPrimary,
                    )
                }
                if (hasScore) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = score.toString(),
                            style = MaterialTheme.typography.title,
                            color = SleepTheme.textPrimary,
                        )
                        Text(
                            text = stringResource(Res.string.report_unit_point),
                            style = MaterialTheme.typography.body,
                            color = SleepTheme.textSecondary,
                            modifier = Modifier.padding(start = 2.dp, bottom = 2.dp),
                        )
                    }
                } else {
                    Text(
                        text = stringResource(Res.string.report_no_record),
                        style = MaterialTheme.typography.body,
                        color = SleepTheme.textSecondary,
                    )
                }
            }
            if (hasScore) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    SelectedDateStat(
                        label = stringResource(Res.string.report_selected_date_sleep_label),
                        value = sleepMinutes?.let { formatHoursMinutes(it.roundToInt()) } ?: "-",
                        modifier = Modifier.weight(1f),
                    )
                    SelectedDateStat(
                        label = stringResource(Res.string.report_selected_date_latency_label),
                        value = latencyMinutes?.let { formatHoursMinutes(it.roundToInt()) } ?: "-",
                        modifier = Modifier.weight(1f),
                    )
                    SelectedDateStat(
                        label = stringResource(Res.string.report_selected_date_noise_label),
                        value = avgNoise?.let {
                            stringResource(
                                Res.string.report_selected_date_noise_value,
                                it.roundToInt()
                            )
                        } ?: "-",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun formatHoursMinutes(totalMinutes: Int): String {
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return if (h > 0) {
        stringResource(Res.string.report_interpret_hours_minutes, h, m)
    } else {
        stringResource(Res.string.report_interpret_minutes, m)
    }
}

@Composable
private fun SelectedDateStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.body,
            color = SleepTheme.textSecondary
        )
        val numberMatches = Regex("\\d+").findAll(value).toList()
        val styledValue = buildAnnotatedString {
            var cursor = 0
            numberMatches.forEach { match ->
                if (match.range.first > cursor) {
                    pushStyle(
                        SpanStyle(
                            fontSize = MaterialTheme.typography.body.fontSize,
                            fontWeight = MaterialTheme.typography.body.fontWeight,
                            color = SleepTheme.textPrimary,
                        )
                    )
                    append(value.substring(cursor, match.range.first))
                    pop()
                }
                pushStyle(
                    SpanStyle(
                        fontSize = MaterialTheme.typography.title.fontSize,
                        fontWeight = MaterialTheme.typography.title.fontWeight,
                        color = SleepTheme.textPrimary,
                    )
                )
                append(match.value)
                pop()
                cursor = match.range.last + 1
            }
            if (cursor < value.length) {
                pushStyle(
                    SpanStyle(
                        fontSize = MaterialTheme.typography.body.fontSize,
                        fontWeight = MaterialTheme.typography.body.fontWeight,
                        color = SleepTheme.textPrimary,
                    )
                )
                append(value.substring(cursor))
                pop()
            }
        }
        Text(
            text = styledValue,
            style = MaterialTheme.typography.title,
            color = SleepTheme.textPrimary
        )
    }
}

@Composable
private fun ReportHeader(
    reportState: ReportContract.State,
    rangeItem: ReportRangeTab,
    onSelectItem: (ReportRangeTab) -> Unit,
    onToggleCalendar: () -> Unit,
) {
    val isExpanded = reportState.isCalendarExpanded
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(REPORT_HEADER_DATE_ROW_HEIGHT),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formatDate(reportState.date),
                style = MaterialTheme.typography.title,
                color = SleepTheme.textPrimary,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onToggleCalendar) {
                Icon(
                    painter = painterResource(if (isExpanded) Res.drawable.ic_graph else Res.drawable.ic_calendar),
                    contentDescription = stringResource(
                        if (isExpanded) Res.string.report_calendar_collapse else Res.string.report_calendar_expand
                    ),
                    tint = SleepTheme.iconPrimary,
                    modifier = Modifier.size(IconSize.Default)
                )
            }
        }
        AnimatedVisibility(visible = !isExpanded) {
            SelectableTabGroup(
                items = ReportRangeTab.entries,
                selectedItem = rangeItem,
                onSelectItem = onSelectItem,
                modifier = Modifier.fillMaxWidth(),
            ) {
                stringResource(it.resId)
            }
        }
    }
}

private val REPORT_HEADER_DATE_ROW_HEIGHT = 32.dp

@Composable
fun DailyReportCard(
    reportState: ReportContract.State,
    sleepDurationMillis: Long,
    targetDate: LocalDate?,
    reportData: ReportContract.ReportData?,
    score: Int,
    bedTimeText: String,
    wakeTimeText: String,
    values: EnvironmentValues,
    labelStyle: TextStyle,
    dailyItems: List<ComparisonItem>,
    noiseHighlightFraction: Float? = null,
) {
    val noiseChartRequester = remember { BringIntoViewRequester() }
    LaunchedEffect(noiseHighlightFraction) {
        if (noiseHighlightFraction != null) noiseChartRequester.bringIntoView()
    }
    val stageTypes = remember {
        listOf(SleepStageType.AWAKE, SleepStageType.LIGHT, SleepStageType.DEEP, SleepStageType.REM)
    }
    if (reportData == null) return
    val stageBreakdown = rememberStageBreakdown(stageTypes, reportData)
    var selectedStage by remember(reportData.sessionId) { mutableStateOf(SleepStageType.AWAKE) }
    val selectedStageDuration = stageBreakdown.firstOrNull { it.stage == selectedStage }?.duration ?: 0L
    val itemMap = dailyItems.associateBy { it.metric }
    val latencyText = itemMap[ReportMetric.SLEEP_LATENCY]?.valueText
        ?: stringResource(Res.string.report_no_record)

    Surface(
        modifier = Modifier.fillMaxWidth().wrapContentHeight(),
        shape = RoundedCornerShape(16.dp),
        color = SleepTheme.surface,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(Res.string.report_metric_sleep_score),
                style = MaterialTheme.typography.title,
                color = SleepTheme.textPrimary,
                modifier = Modifier.fillMaxWidth(),
            )
            SleepScoreHalfDonut(score = score)

            GraphHeader(title = stringResource(Res.string.report_section_sleep_stages))
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SleepStageDonut(
                    breakdown = stageBreakdown,
                    centerMillis = sleepDurationMillis,
                    selectedStage = selectedStage,
                    selectedStageDurationMillis = selectedStageDuration,
                )
                ChartLegend(
                    modifier = Modifier.weight(1f),
                    items = stageBreakdown,
                    selectedStage = selectedStage,
                    onStageSelected = { selectedStage = it },
                )
            }
            val hourUnit = stringResource(Res.string.report_unit_hour)
            val minuteUnit = stringResource(Res.string.report_unit_minute)
            val selectedStageName = stringResource(
                when (selectedStage) {
                    SleepStageType.AWAKE -> Res.string.tracking_stage_awake
                    SleepStageType.LIGHT -> Res.string.tracking_stage_light
                    SleepStageType.DEEP -> Res.string.tracking_stage_deep
                    SleepStageType.REM -> Res.string.tracking_stage_rem
                }
            )
            val selectedStageTime = formatSleepDurationFromMillis(
                selectedStageDuration, hourUnit, minuteUnit
            )
            val selectedStagePercent = stageBreakdown.firstOrNull { it.stage == selectedStage }?.percent ?: 0
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "${bedTimeText} 취침 · ${wakeTimeText} 기상",
                    style = MaterialTheme.typography.body,
                    color = SleepTheme.textSecondary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "잠들기까지 $latencyText",
                        style = MaterialTheme.typography.body,
                        color = SleepTheme.textSecondary,
                    )
                    Text(
                        text = "$selectedStageName $selectedStageTime · $selectedStagePercent%",
                        style = MaterialTheme.typography.body,
                        color = SleepTheme.primary,
                        textAlign = TextAlign.End,
                    )
                }
            }
            SleepTimeLineChart(
                modifier = Modifier.fillMaxWidth(),
                reportState = reportState,
                stageTypes = stageTypes,
                targetDate = targetDate,
            )
            GraphHeader(
                title = stringResource(Res.string.report_section_noise),
                trailingContent = {
                    itemMap[ReportMetric.AVG_NOISE]?.let { item ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(item.metric.labelRes),
                                style = MaterialTheme.typography.caption,
                                color = SleepTheme.textSecondary,
                            )
                            Text(
                                text = item.valueText,
                                style = MaterialTheme.typography.body,
                                color = SleepTheme.textPrimary,
                            )
                        }
                    }
                },
            )
            Box(
                modifier = Modifier.fillMaxWidth().bringIntoViewRequester(noiseChartRequester),
            ) {
                EnvironmentChart(
                    category = EnvironmentCategory.NOISE,
                    values = values,
                    color = if (values.noiseAvg == 0f) EnvironmentCategory.NOISE.toStatus(values).primaryColor else primary,
                    riskColor = if (values.noiseAvg == 0f) null else SleepTheme.error,
                    labelStyle = labelStyle,
                    highlightSessionFraction = noiseHighlightFraction,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = LABEL_WIDTH + Y_AXIS_PADDING, end = Y_AXIS_PADDING),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = bedTimeText, style = labelStyle, color = SleepTheme.textTertiary)
                Text(text = wakeTimeText, style = labelStyle, color = SleepTheme.textTertiary)
            }
        }
    }
}

@Composable
fun WeeklyReportCard(
    reportState: ReportContract.State,
    labelStyle: TextStyle,
    xLabels: List<ChartDataEntity>,
    textMeasurer: TextMeasurer,
    items: List<ComparisonItem> = emptyList(),
    scoreTrend: @Composable () -> Unit = {},
    periodComparison: @Composable () -> Unit = {},
) {
    val itemMap = items.associateBy { it.metric }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .background(
                color = SleepTheme.surface,
                shape = RoundedCornerShape(16.dp)
            ),
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    SummaryItem(itemMap[ReportMetric.SLEEP_DURATION], isAverage = true)
                }
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    SummaryItem(itemMap[ReportMetric.SLEEP_SCORE], isAverage = true)
                }
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    SummaryItem(itemMap[ReportMetric.SLEEP_LATENCY], isAverage = true)
                }
            }

            TimeChart(
                reportState = reportState,
                selectedMetric = ReportMetric.SLEEP_DURATION,
                xLabels = xLabels,
                textMeasurer = textMeasurer,
                labelStyle = labelStyle,
            )
            scoreTrend()
            TimeChart(
                reportState = reportState,
                selectedMetric = ReportMetric.SLEEP_LATENCY,
                xLabels = xLabels,
                textMeasurer = textMeasurer,
                labelStyle = labelStyle,
            )
            periodComparison()
        }
    }
}

@Composable
fun MonthlyReportCard(
    items: List<ComparisonItem>,
    reportState: ReportContract.State? = null,
    monthData: ReportContract.ReportData? = null,
    labelStyle: TextStyle? = null,
    textMeasurer: TextMeasurer? = null,
    scoreTrend: @Composable () -> Unit = {},
    periodComparison: @Composable () -> Unit = {},
) {
    val itemMap = items.associateBy { it.metric }
    val monthLabels = remember(reportState?.date) { reportState?.date?.let(::buildMonthLabels) }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .background(color = SleepTheme.surface, shape = RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    SummaryItem(itemMap[ReportMetric.SLEEP_DURATION], isAverage = true)
                }
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    SummaryItem(itemMap[ReportMetric.SLEEP_SCORE], isAverage = true)
                }
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    SummaryItem(itemMap[ReportMetric.SLEEP_LATENCY], isAverage = true)
                }
            }
            if (reportState != null && labelStyle != null && textMeasurer != null && monthLabels != null) {
                TimeChart(
                    reportState = reportState,
                    selectedMetric = ReportMetric.SLEEP_DURATION,
                    xLabels = monthLabels,
                    textMeasurer = textMeasurer,
                    labelStyle = labelStyle,
                    chartData = monthData,
                )
            }
            scoreTrend()
            if (reportState != null && labelStyle != null && textMeasurer != null && monthLabels != null) {
                TimeChart(
                    reportState = reportState,
                    selectedMetric = ReportMetric.SLEEP_LATENCY,
                    xLabels = monthLabels,
                    textMeasurer = textMeasurer,
                    labelStyle = labelStyle,
                    chartData = monthData,
                )
            }
            periodComparison()
        }
    }
}

fun buildMonthLabels(date: LocalDate): List<ChartDataEntity> {
    val start = LocalDate(date.year, date.month, 1)
    val days = start.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY).day
    return (0 until days).map { i ->
        val d = start.plus(DatePeriod(days = i))
        ChartWeekDay(
            d.dayOfWeek.isoDayNumber,
            d,
            if ((d.day - 1) % 7 == 0) d.day.toString() else "",
        )
    }
}

@Composable
private fun GraphHeader(
    title: String,
    unit: String? = null,
    titleStyle: TextStyle = MaterialTheme.typography.title,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f, fill = false),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = titleStyle,
                color = SleepTheme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            unit?.let { unitText ->
                Text(
                    text = "($unitText)",
                    style = titleStyle,
                    color = SleepTheme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailingContent?.invoke()
    }
}


@Composable
private fun SummaryItem(item: ComparisonItem?, isAverage: Boolean = false) {
    if (item == null) return
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = if (isAverage) {
                stringResource(
                    Res.string.report_metric_avg_format,
                    stringResource(item.metric.labelRes)
                )
            } else {
                stringResource(item.metric.labelRes)
            },
            style = MaterialTheme.typography.body,
            color = SleepTheme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        ReportMetricValueText(
            text = item.valueText.toString(),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun ReportMetricValueText(
    text: String,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.Start,
    maxLines: Int = 1,
) {
    val bodyStyle = MaterialTheme.typography.body
    val annotated = remember(text, bodyStyle) {
        buildAnnotatedString {
            val unitPattern = Regex("(%|dB|℃|°C|kcal|시간|분|초|점|회|일|주|개월|년|배)")
            var cursor = 0
            unitPattern.findAll(text).forEach { match ->
                append(text.substring(cursor, match.range.first))
                withStyle(bodyStyle.toSpanStyle()) { append(match.value) }
                cursor = match.range.last + 1
            }
            append(text.substring(cursor))
        }
    }
    Text(
        text = annotated,
        style = MaterialTheme.typography.title,
        color = SleepTheme.textPrimary,
        textAlign = textAlign,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

private fun formatAverageNumber(value: Double): String {
    val rounded = (value * 10.0).roundToInt() / 10.0
    return if (rounded % 1.0 == 0.0) rounded.toInt().toString() else rounded.toString()
}

private fun formatAverageMinutes(value: Double, hourUnit: String, minuteUnit: String): String {
    // 평균 분은 요청에 따라 소수점 없이 가장 가까운 정수 분으로 반올림한다.
    val totalMinutes = value.coerceAtLeast(0.0).roundToInt()
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0) "${hours}$hourUnit ${minutes}$minuteUnit" else "${minutes}$minuteUnit"
}

private const val NOISE_CHART_MIN = 0f
private const val NOISE_CHART_MAX = 90f
private val SEGMENT_EDGE_FADE = 6.dp
private const val SEGMENT_EDGE_ALPHA = 0.45f

@Composable
fun SleepTimeLineChart(
    modifier: Modifier = Modifier,
    reportState: ReportContract.State,
    stageTypes: List<SleepStageType>,
    targetDate: LocalDate?,
) {
    val stageColors = SleepTheme.stage
    var tooltipInfo by remember { mutableStateOf<Pair<Offset, String>?>(null) }
    val textMeasurer = rememberTextMeasurer()
    val stageLabelStyle = MaterialTheme.typography.caption.copy(
        color = SleepTheme.textTertiary
    )
    val stageNames = stageTypes.associateWith { stringResource(it.stageNameRes) }

    val stageTimeLine = if (reportState.isPreview) {
        val bedTime = reportState.reportData?.dailyBedTimes?.get(targetDate)
        val wakeTime = reportState.reportData?.dailyWakeTimes?.get(
            targetDate
        )
        if (bedTime != null && wakeTime != null) {
            var currentInstant = bedTime.toInstant(TimeZone.currentSystemDefault())
            reportState.reportData.stageTimeline.map { stage ->
                val start = currentInstant.toLocalDateTime(TimeZone.currentSystemDefault())
                currentInstant = currentInstant.plus(stage.duration)
                stage.copy(startTime = start)
            }
        } else reportState.reportData?.stageTimeline ?: emptyList()
    } else reportState.reportData?.stageTimeline ?: emptyList()
    val mergedTimeline: List<MergedStage<SleepStageType>> = remember(stageTimeLine) {
        if (stageTimeLine.isEmpty()) emptyList()
        else {
            val mergedList = mutableListOf<MergedStage<SleepStageType>>()
            var currentType = stageTimeLine.first().type
            var accumulatedDuration = stageTimeLine.first().duration.inWholeMilliseconds

            for (i in 1 until stageTimeLine.size) {
                val item = stageTimeLine[i]
                if (item.type == currentType) {
                    accumulatedDuration += item.duration.inWholeMilliseconds
                } else {
                    mergedList.add(MergedStage(currentType, accumulatedDuration))
                    currentType = item.type
                    accumulatedDuration = item.duration.inWholeMilliseconds
                }
            }
            mergedList.add(MergedStage(currentType, accumulatedDuration))
            mergedList
        }
    }

    val totalDurationMillis =
        mergedTimeline.sumOf { it.durationMillis }.coerceAtLeast(1L)
    val timelineHeight = 16.dp * stageTypes.size
    Box(modifier = modifier.height(timelineHeight)) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(mergedTimeline) {
                    detectTapGestures { offset ->
                        val chartStartX = LABEL_WIDTH.toPx() + Y_AXIS_PADDING.toPx()
                        val chartEndX = size.width - Y_AXIS_PADDING.toPx()
                        val chartWidth = (chartEndX - chartStartX).coerceAtLeast(1f)
                        var accumulatedTime = 0L
                        mergedTimeline.forEach { stage ->
                            val xStart =
                                chartStartX + (accumulatedTime.toFloat() / totalDurationMillis) * chartWidth
                            val xEnd =
                                chartStartX + ((accumulatedTime + stage.durationMillis).toFloat() / totalDurationMillis) * chartWidth
                            if (offset.x in xStart..xEnd) {
                                tooltipInfo = null
                                return@detectTapGestures
                            }
                            accumulatedTime += stage.durationMillis
                        }
                        tooltipInfo = null
                    }
                }
        ) {
            val chartStartX = LABEL_WIDTH.toPx() + Y_AXIS_PADDING.toPx()
            val chartEndX = size.width - Y_AXIS_PADDING.toPx()
            val chartWidth = (chartEndX - chartStartX).coerceAtLeast(1f)

            val rowHeightPx = 16.dp.toPx()
            val barCornerRadius = 4.dp.toPx()

            stageTypes.forEachIndexed { index, type ->
                val yOffset = rowHeightPx * index
                val baseStageColor = stageColors.getColorForStage(type)

                drawRoundRect(
                    color = baseStageColor.copy(alpha = 0.10f),
                    topLeft = Offset(chartStartX, yOffset),
                    size = Size(chartWidth, rowHeightPx),
                    cornerRadius = CornerRadius(barCornerRadius, barCornerRadius)
                )

                val measured = textMeasurer.measure(stageNames.getValue(type), stageLabelStyle)
                drawText(
                    measured,
                    topLeft = Offset(
                        x = (chartStartX - measured.size.width - Y_AXIS_PADDING.toPx()).coerceAtLeast(
                            0f
                        ),
                        y = yOffset + (rowHeightPx - measured.size.height) / 2f
                    )
                )
            }

            if (mergedTimeline.isNotEmpty()) {
                var accumulatedTime = 0L

                mergedTimeline.forEach { stage ->
                    val xStart =
                        chartStartX + (accumulatedTime.toFloat() / totalDurationMillis) * chartWidth
                    val xEnd =
                        chartStartX + ((accumulatedTime + stage.durationMillis).toFloat() / totalDurationMillis) * chartWidth
                    val barWidth = (xEnd - xStart).coerceAtLeast(1f)

                    if (barWidth > 0f) {
                        val color = stageColors.getColorForStage(stage.type)
                        val stageIdx = stageTypes.indexOf(stage.type).coerceAtLeast(0)
                        val yOffset = rowHeightPx * stageIdx

                        val fadeWidth =
                            minOf(barWidth * 0.15f, SEGMENT_EDGE_FADE.toPx(), barWidth / 2f)
                        val brush = if (fadeWidth > 0f) {
                            val f = (fadeWidth / barWidth).coerceIn(0f, 0.5f)
                            Brush.horizontalGradient(
                                colorStops = arrayOf(
                                    0f to color.copy(alpha = SEGMENT_EDGE_ALPHA),
                                    f to color,
                                    (1f - f) to color,
                                    1f to color.copy(alpha = SEGMENT_EDGE_ALPHA),
                                ),
                                startX = xStart,
                                endX = xEnd,
                            )
                        } else {
                            Brush.horizontalGradient(
                                listOf(color, color),
                                startX = xStart,
                                endX = xEnd
                            )
                        }

                        drawRoundRect(
                            brush = brush,
                            topLeft = Offset(xStart, yOffset),
                            size = Size(barWidth, rowHeightPx),
                            cornerRadius = CornerRadius(barCornerRadius, barCornerRadius)
                        )
                    }
                    accumulatedTime += stage.durationMillis
                }
            }
        }
    }
}

data class MergedStage<T>(
    val type: T,
    var durationMillis: Long
)


@Composable
fun TimeChart(
    reportState: ReportContract.State,
    selectedMetric: ReportMetric,
    xLabels: List<ChartDataEntity>,
    textMeasurer: TextMeasurer,
    labelStyle: TextStyle,
    showLabels: Boolean = true,
    chartData: ReportContract.ReportData? = reportState.weeklyChartData,
) {
    val finalReportData = chartData ?: return

    val currentBedTimes = remember(xLabels, finalReportData) {
        xLabels.mapNotNull { finalReportData.dailyBedTimes[it.date] }
    }
    val currentWakeTimes = remember(xLabels, finalReportData) {
        xLabels.mapNotNull { finalReportData.dailyWakeTimes[it.date] }
    }
    val currentLatencyMinutes = remember(xLabels, finalReportData) {
        xLabels.mapNotNull { finalReportData.dailySleepLatencyMinutes[it.date] }
    }

    val minuteUnit = stringResource(Res.string.report_unit_minute)
    val hourUnit = stringResource(Res.string.report_unit_hour)

    val yLabels =
        remember(selectedMetric, currentBedTimes, currentWakeTimes, currentLatencyMinutes) {
            when (selectedMetric) {
                ReportMetric.SLEEP_DURATION -> ChartUtil.generateYLabels(inputTimes = currentBedTimes + currentWakeTimes)
                ReportMetric.SLEEP_SCORE -> listOf("0", "25", "50", "75", "100")
                ReportMetric.SLEEP_LATENCY -> ChartUtil.generateYLabels(
                    inputLatencyMinutes = currentLatencyMinutes,
                    hourUnit = hourUnit,
                    minuteUnit = minuteUnit,
                )

                else -> listOf("0", "25", "50", "75", "100")
            }
        }
    val selectedDate = reportState.date

    val selectedBedTime = finalReportData.dailyBedTimes[selectedDate]
    val selectedWakeTime = finalReportData.dailyWakeTimes[selectedDate]
    val selectedScore = finalReportData.dailyScores[selectedDate]
    val selectedLatency = finalReportData.dailySleepLatencyMinutes[selectedDate]
    val noRecordText = stringResource(Res.string.report_no_record)
    val pointUnit = stringResource(Res.string.report_unit_point)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val valueText = when (selectedMetric) {
            ReportMetric.SLEEP_DURATION -> {
                if (selectedBedTime != null && selectedWakeTime != null) {
                    "${selectedBedTime.to24TimeString()} ~ ${selectedWakeTime.to24TimeString()}"
                } else noRecordText
            }

            ReportMetric.SLEEP_SCORE -> selectedScore?.let { "${it}$pointUnit" } ?: noRecordText
            ReportMetric.SLEEP_LATENCY -> selectedLatency?.let {
                formatSleepDurationFromMillis((it * 60000).toLong(), hourUnit, minuteUnit)
            } ?: noRecordText

            else -> noRecordText
        }
        GraphHeader(
            title = stringResource(selectedMetric.labelRes),
            titleStyle = MaterialTheme.typography.title,
            trailingContent = {
                ReportMetricValueText(text = valueText)
            }
        )
        WeeklyBarChart(
            xLabels = xLabels,
            yLabels = yLabels,
            selectedDate = selectedDate,
            textMeasurer = textMeasurer,
            labelStyle = labelStyle,
            showLabels = showLabels,
            calculateY = { chartHeight, date, isBedTime ->
                when (selectedMetric) {
                    ReportMetric.SLEEP_DURATION -> {
                        if (isBedTime != null) {
                            val targetTime = if (isBedTime) finalReportData.dailyBedTimes[date]
                            else finalReportData.dailyWakeTimes[date]
                            targetTime?.let {
                                timeToY(
                                    chartHeight,
                                    it,
                                    currentBedTimes + currentWakeTimes
                                )
                            }
                        } else null
                    }

                    ReportMetric.SLEEP_SCORE -> {
                        if (isBedTime == null) {
                            finalReportData.dailyScores[date]?.let { scoreToY(chartHeight, it) }
                        } else null
                    }

                    ReportMetric.SLEEP_LATENCY -> {
                        if (isBedTime == null) {
                            finalReportData.dailySleepLatencyMinutes[date]?.let { latency ->
                                val rangePair =
                                    ChartUtil.calculateLatencyMinutesRange(currentLatencyMinutes)
                                val minB = rangePair.first
                                val maxB = rangePair.second
                                val range = (maxB - minB).coerceAtLeast(1)
                                val ratio = (latency.toInt() - minB).toFloat() / range.toFloat()
                                chartHeight * (1f - ratio)
                            }
                        } else null
                    }

                    else -> null
                }
            }
        )
    }
}


@Composable
private fun WeeklyBarChart(
    xLabels: List<ChartDataEntity>,
    yLabels: List<String>,
    selectedDate: LocalDate,
    textMeasurer: TextMeasurer,
    labelStyle: TextStyle,
    calculateY: ((chartHeight: Float, date: LocalDate, isBedTime: Boolean?) -> Float?)? = null,
    showLabels: Boolean = true,
) {

    val primaryColor = primary
    val secondaryColor = secondary
    val gridLineColor = ChartStyle.gridColor
    val selectedTextColor = SleepTheme.onPrimary
    val regularTextColor = SleepTheme.textSecondary
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (showLabels) 100.dp + X_AXIS_PADDING else 100.dp)
    ) {
        val chartHeight = if (showLabels) size.height - X_AXIS_PADDING.toPx() else size.height
        val stepY = chartHeight / (yLabels.size - 1).coerceAtLeast(1)
        val axisEndX = size.width * CHART_Y_AXIS_FRACTION
        val slotCount = xLabels.size.coerceAtLeast(1)
        val slotWidth = (size.width - axisEndX) / slotCount
        val barWidthPx = minOf(BAR_WIDTH.toPx(), slotWidth * 0.6f)
        val chartStartX = axisEndX + slotWidth / 2f
        val stepX = slotWidth

        yLabels.forEachIndexed { i, label ->
            val y = chartHeight - i * stepY
            val measured = textMeasurer.measure(label, labelStyle)
            drawText(
                measured,
                topLeft = Offset(
                    x = axisEndX - measured.size.width - CHART_Y_LABEL_GAP.toPx(),
                    y = y - measured.size.height / 2f
                )
            )
            drawLine(
                color = gridLineColor,
                start = Offset(axisEndX, y),
                end = Offset(size.width, y),
                strokeWidth = ChartStyle.gridStroke.toPx()
            )
        }

        var totalBedTimeY = 0f
        var bedTimeCount = 0
        var totalWakeTimeY = 0f
        var wakeTimeCount = 0

        xLabels.forEachIndexed { i, entity ->
            val x = chartStartX + (i * stepX)
            val isSelected = entity.date == selectedDate

            if (showLabels && entity.labelText.isNotEmpty()) {
                val labelMeasured = textMeasurer.measure(entity.labelText, labelStyle)
                drawText(
                    labelMeasured,
                    topLeft = Offset(
                        x = x - labelMeasured.size.width / 2f,
                        y = chartHeight + 4.dp.toPx(),
                    ),
                    color = regularTextColor,
                )
            }

            calculateY?.let { getY ->
                val bedTimeY = getY(chartHeight, entity.date, true)
                val wakeTimeY = getY(chartHeight, entity.date, false)
                if (bedTimeY != null && wakeTimeY != null) {
                    val topY = minOf(bedTimeY, wakeTimeY)
                    val bottomY = maxOf(bedTimeY, wakeTimeY)
                    val barHeight = (bottomY - topY).coerceAtLeast(1f)
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(secondaryColor, primaryColor),
                            startY = wakeTimeY,
                            endY = bedTimeY
                        ),
                        topLeft = Offset(x - barWidthPx / 2f, topY),
                        size = Size(barWidthPx, barHeight),
                        cornerRadius = CornerRadius(16.dp.toPx()),
                        alpha = if (isSelected) 1f else 0.85f
                    )
                    if (isSelected) drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(x - barWidthPx / 2f, topY),
                        size = Size(barWidthPx, barHeight),
                        cornerRadius = CornerRadius(16.dp.toPx()),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                    totalBedTimeY += bedTimeY
                    bedTimeCount++
                    totalWakeTimeY += wakeTimeY
                    wakeTimeCount++
                }

                val valueY = getY(chartHeight, entity.date, null)
                if (valueY != null) {
                    drawRoundRect(
                        color = primaryColor,
                        topLeft = Offset(x - barWidthPx / 2f, valueY),
                        size = Size(barWidthPx, (chartHeight - valueY).coerceAtLeast(1f)),
                        cornerRadius = CornerRadius(16.dp.toPx()),
                        alpha = if (isSelected) 1f else 0.85f
                    )
                    if (isSelected) drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(x - barWidthPx / 2f, valueY),
                        size = Size(barWidthPx, (chartHeight - valueY).coerceAtLeast(1f)),
                        cornerRadius = CornerRadius(16.dp.toPx()),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
            }
        }

        if (bedTimeCount > 0 && wakeTimeCount > 0) {
            val finalAverageBedY = totalBedTimeY / bedTimeCount
            val finalAverageWakeY = totalWakeTimeY / wakeTimeCount
            drawLine(
                color = primaryColor,
                start = Offset(axisEndX, finalAverageBedY),
                end = Offset(size.width, finalAverageBedY),
                strokeWidth = ChartStyle.averageStroke.toPx(),
                pathEffect = ChartStyle.averageDash
            )
            drawLine(
                color = secondaryColor,
                start = Offset(axisEndX, finalAverageWakeY),
                end = Offset(size.width, finalAverageWakeY),
                strokeWidth = ChartStyle.averageStroke.toPx(),
                pathEffect = ChartStyle.averageDash
            )
        }
    }
}

fun buildCalendarLabels(
    startDate: LocalDate
): List<ChartDataEntity> {
    return (0 until 7).map { i ->
        val date = startDate.plus(DatePeriod(days = i))
        ChartWeekDay(
            date.dayOfWeek.isoDayNumber,
            date,
            formatDateLabel(date)
        )
    }
}


private fun getTargetRange(targetDate: LocalDate, isExpanded: Boolean): Pair<LocalDate, LocalDate> {
    return if (isExpanded) {
        val start = LocalDate(targetDate.year, targetDate.month, 1)
        val end = start.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY)
        Pair(start, end)
    } else {
        val dayOfWeekNum = targetDate.dayOfWeek.isoDayNumber
        val start = targetDate.minus((dayOfWeekNum - 1).toLong(), DateTimeUnit.DAY)
        val end = start.plus(6, DateTimeUnit.DAY)
        Pair(start, end)
    }
}

@Composable
private fun SleepAdviceContent(
    adviceState: ReportContract.SleepAdviceUiState,
    recommendedMusic: SeedMusic? = null,
    onSetRecommendedMusic: (SeedMusic) -> Unit = {},
) {
    when (adviceState) {
        is ReportContract.SleepAdviceUiState.Ready -> {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = adviceState.text,
                    style = MaterialTheme.typography.body,
                    color = SleepTheme.textSecondary,
                )
                recommendedMusic?.let { music ->
                    val musicTitle = stringResource(ResourceMapper.getMusicTitleRes(music.musicName))
                    TextButton(onClick = { onSetRecommendedMusic(music) }) {
                        Text(
                            text = stringResource(Res.string.report_set_music_cta, musicTitle),
                            style = MaterialTheme.typography.body,
                            color = SleepTheme.primary,
                        )
                    }
                }
            }
        }

        ReportContract.SleepAdviceUiState.Loading -> {
            Text(
                text = stringResource(Res.string.report_ai_advice_loading),
                style = MaterialTheme.typography.body,
                color = SleepTheme.textSecondary
            )
        }

        ReportContract.SleepAdviceUiState.Idle -> {
            Text(
                text = stringResource(Res.string.report_ai_advice_premium_only),
                style = MaterialTheme.typography.body,
                color = SleepTheme.textSecondary
            )
        }
    }
}

@Composable
private fun RecommendationFeedbackCaption(
    today: ReportContract.ReportData,
    previousDay: ReportContract.ReportData?,
    recentAverage: ReportContract.ReportData?,
) {
    val feedback = RecommendationFeedback.evaluate(today, previousDay, recentAverage) ?: return
    val deltaText = if (feedback.scoreDeltaVsRecentAverage >= 0) {
        stringResource(
            Res.string.report_recommendation_feedback_better,
            feedback.musicName,
            feedback.scoreDeltaVsRecentAverage
        )
    } else {
        stringResource(
            Res.string.report_recommendation_feedback_worse,
            feedback.musicName,
            -feedback.scoreDeltaVsRecentAverage
        )
    }
    Text(
        text = deltaText,
        style = MaterialTheme.typography.caption,
        color = SleepTheme.textTertiary,
        modifier = Modifier.padding(horizontal = 8.dp),
    )
}

@Composable
private fun ReportInfoCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = SleepTheme.surface,
                shape = RoundedCornerShape(16.dp)
            ),
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.title,
                color = SleepTheme.textPrimary
            )
            content()
        }
    }
}

@Composable
private fun WakeCauseCard(
    wakeTimeline: WakeCauseAnalyzer.Timeline?,
    selectedWakeEvent: WakeCauseAnalyzer.WakeEvent?,
    onWakeEventClick: ((WakeCauseAnalyzer.WakeEvent) -> Unit)?,
) {
    if (wakeTimeline == null) return
    ReportInfoCard(title = stringResource(Res.string.insight_wake_title)) {
        WakeCauseTimelineContent(
            timeline = wakeTimeline,
            selectedEvent = selectedWakeEvent,
            onEventClick = onWakeEventClick,
        )
    }
}

@Composable
private fun SleepAdviceCard(
    adviceState: ReportContract.SleepAdviceUiState,
    recommendedMusic: SeedMusic? = null,
    onSetRecommendedMusic: (SeedMusic) -> Unit = {},
) {
    ReportInfoCard(title = stringResource(Res.string.report_ai_advice_title)) {
        SleepAdviceContent(adviceState, recommendedMusic, onSetRecommendedMusic)
    }
}

@Composable
private fun PremiumWakeInsightCards(
    wakeTimeline: WakeCauseAnalyzer.Timeline?,
    selectedWakeEvent: WakeCauseAnalyzer.WakeEvent?,
    onWakeEventClick: ((WakeCauseAnalyzer.WakeEvent) -> Unit)?,
    adviceState: ReportContract.SleepAdviceUiState,
    recommendedMusic: SeedMusic? = null,
    onSetRecommendedMusic: (SeedMusic) -> Unit = {},
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        WakeCauseCard(wakeTimeline, selectedWakeEvent, onWakeEventClick)
        SleepAdviceCard(adviceState, recommendedMusic, onSetRecommendedMusic)
    }
}

@Composable
private fun ReportEarlyBirdBanner(
    reportState: ReportContract.State,
    isUserPremium: Boolean,
    onUpgradeClicked: () -> Unit,
) {
    if (reportState.earlyBird == null) return
    if (isUserPremium || reportState.isPreview) return
    EarlyBirdBanner(
        title = stringResource(Res.string.early_bird_title),
        description = stringResource(Res.string.early_bird_report_desc),
        onClick = onUpgradeClicked,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
internal fun PremiumReportSections(
    reportData: ReportContract.ReportData?,
    previousDay: ReportContract.ReportData? = null,
    recentAverage: ReportContract.ReportData? = null,
    adviceState: ReportContract.SleepAdviceUiState,
    isUserPremium: Boolean,
    isGuest: Boolean = true,
    onUpgradeClicked: () -> Unit,
    wakeTimeline: WakeCauseAnalyzer.Timeline? = null,
    selectedWakeEvent: WakeCauseAnalyzer.WakeEvent? = null,
    onWakeEventClick: (WakeCauseAnalyzer.WakeEvent) -> Unit = {},
    recommendedMusic: SeedMusic? = null,
    onSetRecommendedMusic: (SeedMusic) -> Unit = {},
) {
    if (reportData == null) return
    if (isGuest) return
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (isUserPremium) {
            PremiumWakeInsightCards(
                wakeTimeline = wakeTimeline,
                selectedWakeEvent = selectedWakeEvent,
                onWakeEventClick = onWakeEventClick,
                adviceState = adviceState,
                recommendedMusic = recommendedMusic,
                onSetRecommendedMusic = onSetRecommendedMusic,
            )
            RecommendationFeedbackCaption(reportData, previousDay, recentAverage)
        } else {
            PremiumLockOverlay(
                isLocked = true,
                title = stringResource(Res.string.report_premium_lock_insight_title),
                onUnlockClick = onUpgradeClicked,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PremiumWakeInsightCards(
                        wakeTimeline = wakeTimeline,
                        selectedWakeEvent = null,
                        onWakeEventClick = null,
                        adviceState = adviceState,
                        recommendedMusic = recommendedMusic,
                        onSetRecommendedMusic = onSetRecommendedMusic,
                    )
                    RecommendationFeedbackCaption(reportData, previousDay, recentAverage)
                }
            }
        }
    }
}

