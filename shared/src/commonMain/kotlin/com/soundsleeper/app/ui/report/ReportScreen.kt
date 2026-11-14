package com.soundsleeper.app.ui.report

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.soundsleeper.app.enum_.EnvironmentCategory
import com.soundsleeper.app.enum_.ReportRangeTab
import com.soundsleeper.app.enum_.SleepStageType
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.common_cancel
import com.soundsleeper.app.resources.common_delete
import com.soundsleeper.app.resources.ic_calendar
import com.soundsleeper.app.resources.ic_delete
import com.soundsleeper.app.resources.ic_lock
import com.soundsleeper.app.resources.report_ai_advice_disclaimer
import com.soundsleeper.app.resources.report_ai_advice_loading
import com.soundsleeper.app.resources.report_ai_advice_title
import com.soundsleeper.app.resources.report_calendar_collapse
import com.soundsleeper.app.resources.report_calendar_expand
import com.soundsleeper.app.resources.report_calendar_next_month
import com.soundsleeper.app.resources.report_calendar_next_week
import com.soundsleeper.app.resources.report_calendar_prev_month
import com.soundsleeper.app.resources.report_calendar_prev_week
import com.soundsleeper.app.resources.report_delete_confirm_message
import com.soundsleeper.app.resources.report_delete_report
import com.soundsleeper.app.resources.report_demo_description
import com.soundsleeper.app.resources.report_demo_title
import com.soundsleeper.app.resources.report_metric_avg
import com.soundsleeper.app.resources.report_metric_sleep_duration
import com.soundsleeper.app.resources.report_metric_sleep_latency
import com.soundsleeper.app.resources.report_metric_sleep_score
import com.soundsleeper.app.resources.report_monthly_summary_title
import com.soundsleeper.app.resources.report_no_record
import com.soundsleeper.app.resources.report_premium_lock_hint
import com.soundsleeper.app.resources.report_preparing_description
import com.soundsleeper.app.resources.report_preparing_title
import com.soundsleeper.app.resources.report_score_band_excellent
import com.soundsleeper.app.resources.report_score_band_fair
import com.soundsleeper.app.resources.report_score_band_good
import com.soundsleeper.app.resources.report_score_band_poor
import com.soundsleeper.app.resources.report_section_noise
import com.soundsleeper.app.resources.report_section_sleep_stages
import com.soundsleeper.app.resources.report_self_comparison_insufficient
import com.soundsleeper.app.resources.report_late_bedtime_deep_sleep_insight
import com.soundsleeper.app.resources.report_long_term_trend_title
import com.soundsleeper.app.resources.report_recommendation_feedback_better
import com.soundsleeper.app.resources.report_recommendation_feedback_worse
import com.soundsleeper.app.util.RecommendationFeedback
import com.soundsleeper.app.resources.report_self_comparison_title
import com.soundsleeper.app.resources.report_session_unavailable_description
import com.soundsleeper.app.resources.report_session_unavailable_title
import com.soundsleeper.app.resources.report_snoring_analysis_body
import com.soundsleeper.app.resources.report_snoring_analysis_title
import com.soundsleeper.app.resources.report_stage_awake
import com.soundsleeper.app.resources.report_stage_deep
import com.soundsleeper.app.resources.report_stage_light
import com.soundsleeper.app.resources.report_stage_rem
import com.soundsleeper.app.resources.report_unit_hour
import com.soundsleeper.app.resources.report_unit_minute
import com.soundsleeper.app.resources.report_unit_point
import com.soundsleeper.app.resources.report_wake_cause_brief
import com.soundsleeper.app.resources.report_wake_cause_noise_spike
import com.soundsleeper.app.resources.report_weekday_fri
import com.soundsleeper.app.resources.report_weekday_mon
import com.soundsleeper.app.resources.report_weekday_sat
import com.soundsleeper.app.resources.report_weekday_sun
import com.soundsleeper.app.resources.report_weekday_thu
import com.soundsleeper.app.resources.report_weekday_tue
import com.soundsleeper.app.resources.report_weekday_wed
import com.soundsleeper.app.ui.component.ChartLegend
import com.soundsleeper.app.ui.component.CustomDialog
import com.soundsleeper.app.ui.component.DialogAction
import com.soundsleeper.app.ui.component.EnvironmentChart
import com.soundsleeper.app.ui.component.EnvironmentValues
import com.soundsleeper.app.ui.component.MonthCalendarDayCell
import com.soundsleeper.app.ui.component.MonthCalendarGrid
import com.soundsleeper.app.ui.component.SelectableTabGroup
import com.soundsleeper.app.ui.component.SleepScoreHalfDonut
import com.soundsleeper.app.ui.component.SleepStageDonut
import com.soundsleeper.app.ui.component.rememberStageBreakdown
import com.soundsleeper.app.ui.component.toStatus
import com.soundsleeper.app.ui.theme.IconSize
import com.soundsleeper.app.ui.theme.SleepTheme
import com.soundsleeper.app.ui.theme.SleepTheme.primary
import com.soundsleeper.app.ui.theme.SleepTheme.secondary
import com.soundsleeper.app.ui.theme.bodyHighlight
import com.soundsleeper.app.ui.theme.bodyText
import com.soundsleeper.app.ui.theme.caption
import com.soundsleeper.app.ui.theme.getColorForStage
import com.soundsleeper.app.ui.theme.sectionTitle
import com.soundsleeper.app.ui.tracking.TrackingContract
import com.soundsleeper.app.util.ChartUtil
import com.soundsleeper.app.util.ChartUtil.scoreToY
import com.soundsleeper.app.util.ChartUtil.timeToY
import com.soundsleeper.app.util.DateTimeUtil.formatCalendarMonth
import com.soundsleeper.app.util.DateTimeUtil.formatCalendarWeek
import com.soundsleeper.app.util.DateTimeUtil.formatDateLabel
import com.soundsleeper.app.util.DateTimeUtil.formatSleepDurationFromMillis
import com.soundsleeper.app.util.DateTimeUtil.to24TimeString
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DateTimeUnit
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
import com.soundsleeper.app.ui.theme.SleepTheme.onBackground
import com.soundsleeper.app.util.DateTimeUtil.formatDate
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.number

data class LegendItem(
    val label: String,
    val color: Color,
    val duration: Long,
    val percent: Int,
    /** 범례 옆에 "일반 범위 n~m%"를 같이 보여줄 때 쓴다(SleepStageTypicalRange 참고). null이면 안 보여준다. */
    val stageType: SleepStageType? = null,
)

/**
 * 일간/주간 카드에 나열되는 지표의 정체성(key)과 화면에 보일 문구(labelRes)를 분리한다.
 * 예전에는 ComparisonItem.label 이 "수면시간" 같은 화면 문구 그 자체였고, 카드는 그 문구를
 * itemMap["수면시간"] 처럼 조회 키로도 재사용했다. 영어 로케일에서는 문구가 "Sleep Duration"이
 * 되어 조회가 통째로 깨진다.
 */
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

val BAR_WIDTH = 16.dp
val X_AXIS_PADDING = 16.dp
val Y_AXIS_PADDING = 16.dp
val LABEL_WIDTH = 48.dp
val CHART_TOP_PADDING = 24.dp

/**
 * 차트 맨 아래 눈금선·라벨이 캔버스 밖으로 반쯤 나가 잘리는 것을 막는 여백.
 * 선 굵기(1dp)의 절반보다 넉넉히 준다.
 */
val AXIS_BOTTOM_INSET = 2.dp


val SleepStageType.stageNameRes: StringResource
    get() = when (this) {
        SleepStageType.AWAKE -> Res.string.report_stage_awake
        SleepStageType.LIGHT -> Res.string.report_stage_light
        SleepStageType.REM -> Res.string.report_stage_rem
        SleepStageType.DEEP -> Res.string.report_stage_deep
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
    val sectionStyle = MaterialTheme.typography.sectionTitle.toSpanStyle().copy(
        onBackground,
        fontWeight = FontWeight.Bold
    )
    val bodyStyle = MaterialTheme.typography.bodyText.toSpanStyle().copy(
        onBackground
    )
    val labelStyle = MaterialTheme.typography.caption.copy(
        onBackground,
    )

    return Triple(sectionStyle, bodyStyle, labelStyle)
}

/**
 * [unitLabels] 는 번역된 단위 문구("시간"/"분"/"점" 또는 "h"/"m"/" pts")를 호출부가
 * composable 컨텍스트에서 미리 읽어 넘긴 것이다. 이 함수 자체는 @Composable 이 아니므로
 * stringResource 를 직접 부를 수 없다.
 */
fun String.toAnnotatedString(
    baseSectionStyle: SpanStyle, baseBodyStyle: SpanStyle, unitLabels: List<String>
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

/**
 * 수면 사이클의 마지막 화면 전체. [ReportViewModel.state]를 구독해 일별/주간 카드, 캘린더,
 * 소음/수면 그래프, AI 조언 등 리포트의 모든 섹션을 조립해 그린다.
 */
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
) {

    // 보고 있는 세션이 바뀔 때만 다시 부른다. 매 리컴포지션마다 부르면 캐시가 있어도
    // 불필요한 작업이 반복된다.
    LaunchedEffect(reportState.reportData?.sessionId, reportState.isPreview) {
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

    // 소음 정상 범위와 위험(비정상) 범위를 모두 포함하도록 y축 기준 범위를 넉넉히 잡습니다.
    // 기존에는 실측된 최소/최대값만 사용해서 축 범위가 지나치게 좁아졌고,
    // 그 결과 정상/위험 기준선이나 튀는 값이 그래프 밖으로 잘려 보이는 문제가 있었습니다.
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

    val bedTime = if (reportState.isPreview) reportState.reportData?.dailyBedTimes[targetDate]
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


    val bedTimeText = (bedTime.to24TimeString())
    val wakeTimeText = (wakeTime.to24TimeString())
    val durationText = formatSleepDurationFromMillis(sleepDurationMillis, hourUnit, minuteUnit)
        .toAnnotatedString(baseSectionStyle, baseBodyStyle, unitLabels)
    val scoreText =
        "${rawScore}$pointUnit".toAnnotatedString(baseSectionStyle, baseBodyStyle, unitLabels)
    val latencyText = formatSleepDurationFromMillis(latencyMillis, hourUnit, minuteUnit)
        .toAnnotatedString(baseSectionStyle, baseBodyStyle, unitLabels)
    val avgDurationMillis = remember(reportState.weeklyChartData) {
        (reportState.weeklyChartData?.averageSleepMinutes ?: 0).toLong() * 60 * 1000
    }
    val prevAvgDurationMillis = remember(reportState.weeklyChartData) {
        (reportState.prevWeeklyChartData?.averageSleepMinutes ?: 0).toLong() * 60 * 1000
    }
    val avgScore = reportState.weeklyChartData?.averageScore
        ?: reportState.weeklyChartData?.sleepScore
        ?: reportState.reportData?.sleepScore
        ?: 0
    val prevAvgScore = reportState.prevWeeklyChartData?.averageScore
        ?: reportState.prevWeeklyChartData?.sleepScore
        ?: reportState.prevDayReportData?.sleepScore
        ?: 0
    val avgLatencyMinutes = reportState.weeklyChartData?.averageLatencyMinutes
        ?: reportState.weeklyChartData?.sleepLatencyMinutes
        ?: reportState.reportData?.sleepLatencyMinutes
        ?: 0.0
    val prevAvgLatencyMinutes = reportState.prevWeeklyChartData?.averageLatencyMinutes
        ?: reportState.prevWeeklyChartData?.sleepLatencyMinutes
        ?: reportState.prevDayReportData?.sleepLatencyMinutes
        ?: 0.0
    val avgLatencyMillis = (avgLatencyMinutes * 60000).toLong()
    val prevAvgLatencyMillis = (prevAvgLatencyMinutes * 60000).toLong()

    val avgDurationText = formatSleepDurationFromMillis(avgDurationMillis, hourUnit, minuteUnit)
        .toAnnotatedString(baseSectionStyle, baseBodyStyle, unitLabels)
    val avgScoreText =
        "${avgScore}$pointUnit".toAnnotatedString(baseSectionStyle, baseBodyStyle, unitLabels)
    val avgLatencyText = formatSleepDurationFromMillis(avgLatencyMillis, hourUnit, minuteUnit)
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
    val textMeasurer = rememberTextMeasurer()
    val showPreviewOverlay = !reportState.hasAnySession && !reportState.isAwaitingSession
    Box(modifier = Modifier.fillMaxSize()) {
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
                onSelectItem = {
                    rangeItem = it
                },
            )
            // 🎨 UI/UX 개편: "탭/달력 항상 표시" — 예전에는 TODAY 탭에서만 달력이 보여서
            // 이번주 탭으로 넘어가면 날짜를 고를 방법이 사라졌다. 두 탭 모두에서 보여준다.
            Calendar(
                reportState = reportState,
                selectedDate = reportState.date,
                onDateSelected = { date ->
                    onDateSelected(date)
                },
                onPrevClicked = { onPrevClicked(it) },
                onNextClicked = { onNextClicked(it) },
                onToggleExpanded = onToggleCalendarExpanded,
            )
            // 🎨 UI/UX 개편: "달력 펼침/접힘에 따라 아래 콘텐츠를 통째로 바꾼다" — 전에는
            // 펼쳤을 때 범례·월간요약·비교카드가 기존 일/주간 리포트 카드 위에 덧붙기만
            // 했다. 이제 펼치면(월간 뷰) 그 달 단위 요약만, 접으면(주간 뷰) 기존 일/주간
            // 리포트를 보여주는 식으로 완전히 바뀐다 — 펼친 상태는 "이번 달 전체가 지난달
            // 대비 어땠는지"에 집중하고, 날짜별 디테일은 접은 상태에서 본다.
            if (reportState.isCalendarExpanded) {
                ScoreLegend(modifier = Modifier.fillMaxWidth())
                // 실측 데이터가 없는 미리보기 상태(isPreview)여도, 게스트가 아닌 비프리미엄
                // 유저에게는 더미 데이터로 월간요약/장기추세를 블러+잠금 미리보기로 보여준다 —
                // 기록이 쌓이기 전에도 프리미엄 영역의 존재를 알게 해 업그레이드를 유도한다.
                // 게스트는 계속 숨긴다.
                val showPreviewTeaser = reportState.isPreview && !isGuest && !isUserPremium
                // 전월 데이터가 없으면(신규 유저 등) 가짜 비교를 보여주지 않는다 — 미리보기
                // teaser 는 예외로, 더미 데이터를 채워 보여준다.
                if ((!reportState.isPreview && reportState.prevMonthlyChartData != null) || showPreviewTeaser) {
                    MonthlySummaryCard(
                        monthlyChartData = reportState.monthlyChartData ?: PREVIEW_MONTHLY_REPORT_DATA,
                        prevMonthlyChartData = reportState.prevMonthlyChartData ?: PREVIEW_MONTHLY_REPORT_DATA,
                        isUserPremium = isUserPremium,
                        onUpgradeClicked = onUpgradeClicked,
                    )
                }
                if (!reportState.isPreview || showPreviewTeaser) {
                    LongTermTrendSection(
                        trend = reportState.longTermTrend.ifEmpty { if (showPreviewTeaser) PREVIEW_MONTHLY_TREND else emptyList() },
                        isUserPremium = isUserPremium,
                        onUpgradeClicked = onUpgradeClicked,
                    )
                }
            } else {
                Box(
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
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
                                )

                                else -> WeeklyReportCard(
                                    reportState = reportState,
                                    labelStyle = labelStyle,
                                    xLabels = xLabels,
                                    textMeasurer = textMeasurer,
                                    items = weeklyItems,
                                )
                            }

                        }

                        // 코골이/AI 조언/과거 비교는 하루치 분석이라 "오늘" 탭에서만 의미가 있다.
                        // 데모 데이터 위에 분석을 얹으면 가짜 결론을 보여주는 셈이라 실제 기록일 때만 그린다.
                        // 프리미엄 미리보기는 로그인한 무료 유저만 보여준다.
                        if (rangeItem == ReportRangeTab.TODAY && !reportState.isPreview) {
                            PremiumReportSections(
                                reportData = reportState.reportData,
                                previousDay = reportState.prevDayReportData,
                                recentAverage = reportState.recentAverage,
                                recentSampleCount = reportState.recentSampleCount,
                                adviceState = reportState.sleepAdvice,
                                isUserPremium = isUserPremium,
                                isGuest = isGuest,
                                onUpgradeClicked = onUpgradeClicked,
                                onAdviceRetry = onRequestAdvice,
                            )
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
                                    painter = painterResource(Res.drawable.ic_delete),
                                    contentDescription = stringResource(Res.string.report_delete_report),
                                    tint = SleepTheme.warning.copy(alpha = 0.6f)
                                )
                            }
                        }
                    }
                    if (showPreviewOverlay) {
                        PreviewNoticeBar(modifier = Modifier
                            .padding(top = 16.dp)
                            .fillMaxWidth())
                    }
                }

            }
        }
        // 예전에는 이 안내가 위 Column 의 마지막 자식이었다. 그러면 16dp 패딩 안에 갇히고
        // weight(1f) 영역과 높이를 다퉜다. Box 에 직접 붙여 그 수직 공간을 돌려준다.
        //
        // 세 안내의 성격이 다르다. "준비 중"/"세션 없음"은 본문을 가리지 않으므로 하단에
        // 띄우고, 데모 데이터일 때만 본문 위에 스크림을 깔고 안내를 화면 중앙에 올린다.
        val bottomNoticeModifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(16.dp)
        when {
            reportState.isAwaitingSession -> PreviewNoticeBar(
                modifier = bottomNoticeModifier,
                title = stringResource(Res.string.report_preparing_title),
                description = stringResource(Res.string.report_preparing_description),
            )
            // 열려던 세션이 끝내 없었던 경우. 데모 데이터를 자기 기록으로 오해하지 않도록
            // 왜 비어 있는지를 먼저 알린다.
            reportState.sessionUnavailable -> PreviewNoticeBar(
                modifier = bottomNoticeModifier,
                title = stringResource(Res.string.report_session_unavailable_title),
                description = stringResource(Res.string.report_session_unavailable_description),
            )

            showPreviewOverlay -> {
                // 예전에는 본문 전체에 blur 를 걸었다. 그러면 수치와 차트까지 뭉개져서,
                // 둘러보러 온 사용자에게 정작 보여줄 것을 가렸다. 검은 반투명 레이어만 얹어
                // "내 기록이 아니다"만 전달하고 모양은 그대로 읽히게 둔다.
                //
                // 탭도 막지 않는다. 예전에는 여기에 pointerInput 으로 탭을 전부 먹여
                // "프리뷰는 조작할 의미가 없다"고 두었는데, 그러면 둘러보러 온 사용자가
                // 달력도 못 넘기고 주간/일간 탭도 못 눌러서 앱이 고장난 것처럼 보였다.
                // 포인터 입력 수정자가 없는 Composable 은 히트 테스트에서 건너뛰므로,
                // 이 Box 는 색만 얹고 터치는 아래 본문이 그대로 받는다.
                //
                // 안내 문구 자체는 더 이상 여기(화면 중앙 고정 오버레이)에 없다 — 헤더/달력과
                // 겹쳤었다. 위 스크롤 영역 맨 아래로 옮겼다(접힘/주간 뷰일 때).
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(Color.Black.copy(alpha = PREVIEW_SCRIM_ALPHA))
                )
            }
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

/**
 * 데모 데이터임을 알리는 하단 안내 배너.
 *
 * 예전에는 이 배너와 별개로 화면 전체에 어두운 스크림(PreviewOverlay)을 깔아 "실제 데이터가
 * 아님"을 표현했다. 그런데 스크림은 차트와 숫자까지 같이 흐리게 만들어 앱을 둘러보러 온
 * 사용자에게 보여줄 것을 오히려 가렸다. 지금은 이 배너 하나로만 알린다.
 */
/** 실제 측정 기록이 없어 데모 데이터를 보여주고 있음을 알리는 상단 안내 바. */
@Composable
fun PreviewNoticeBar(
    modifier: Modifier = Modifier,
    title: String = stringResource(Res.string.report_demo_title),
    description: String = stringResource(Res.string.report_demo_description),
) {
    // modifier 를 받아 놓고 쓰지 않았다. 호출부가 넘기는 align(Center) / align(BottomCenter)
    // 이 통째로 버려져서, 세 안내가 모두 Box 기본 정렬인 좌측 상단에 그려졌다 - 프리뷰
    // 안내는 날짜·탭 줄과 겹쳤고, 하단에 띄우려던 "준비 중" 안내도 위에 붙었다.
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyHighlight,
            color = onBackground,
            textAlign = TextAlign.Center
        )
        Text(
            text = description,
            style = MaterialTheme.typography.caption,
            textAlign = TextAlign.Center,
            color = onBackground,
        )
    }
}
/** 프리뷰(측정 이력 없음) 상태에서 본문 위에 까는 검은 레이어의 농도. */
private const val PREVIEW_SCRIM_ALPHA = 0.55f

/**
 * 달력을 좌우로 끌어 이전/다음으로 이동한다.
 *
 * 세로 드래그(월간↔주간 전환)와 같은 임계값(40dp)·래치 구조를 쓴다. 두 제스처는 각각 자기 축의
 * 터치 슬롭을 먼저 넘긴 쪽이 이벤트를 소비하기 때문에 서로 가로채지 않는다.
 * 이동할 기록이 없는 방향(canPrev/canNext=false)은 예전 화살표 버튼의 비활성 상태와 똑같이 무시한다.
 */
@Composable
private fun Modifier.calendarMonthSwipe(
    canPrev: Boolean,
    canNext: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
): Modifier {
    val thresholdPx = with(LocalDensity.current) { 40.dp.toPx() }
    var accumulated by remember { mutableFloatStateOf(0f) }
    var handled by remember { mutableStateOf(false) }

    return this.pointerInput(canPrev, canNext) {
        detectHorizontalDragGestures(
            onDragStart = {
                accumulated = 0f
                handled = false
            },
            onDragEnd = { accumulated = 0f },
            onDragCancel = { accumulated = 0f },
            onHorizontalDrag = { change, dragAmount ->
                change.consume()
                accumulated += dragAmount
                // 한 번의 드래그로 두 칸을 건너뛰지 않도록 래치를 건다.
                if (!handled) {
                    if (accumulated <= -thresholdPx && canNext) {
                        handled = true
                        onNext()
                    } else if (accumulated >= thresholdPx && canPrev) {
                        handled = true
                        onPrev()
                    }
                }
            }
        )
    }
}

/** 날짜 선택용 캘린더. 접힌 상태(주간)와 펼친 상태(월간)를 드래그/스와이프로 전환할 수 있다. */
@Composable
fun Calendar(
    reportState: ReportContract.State,
    selectedDate: LocalDate,
    onDateSelected: (LocalDate) -> Unit,
    onPrevClicked: (DateTimeUnit.DateBased) -> Unit,
    onNextClicked: (DateTimeUnit.DateBased) -> Unit,
    modifier: Modifier = Modifier,
    // 홈 화면은 항상 월간으로 보여주기 위해 true 를 고정으로 넘긴다.
    // 홈과 리포트가 ReportViewModel 을 공유하기 때문에, 공용 플래그(isCalendarExpanded)를
    // 홈에서 켜버리면 리포트 탭 달력까지 같이 펼쳐진다. 그래서 표시 여부만 따로 받는다.
    isExpanded: Boolean = reportState.isCalendarExpanded,
    // 손잡이를 없앤 뒤 스크린리더로 월간/주간을 바꿀 방법이 사라지지 않도록,
    // 접근성 커스텀 액션으로 토글을 남긴다.
    onToggleExpanded: ((Boolean) -> Unit)? = null,
) {
    val currentDayOfWeekNum = selectedDate.dayOfWeek.isoDayNumber
    val weekStartDate = selectedDate.minus((currentDayOfWeekNum - 1).toLong(), DateTimeUnit.DAY)
    val weekDates = (0 until 7).map { weekStartDate.plus(it.toLong(), DateTimeUnit.DAY) }

    // 날짜 칸 렌더링은 공용 MonthCalendarGrid/MonthCalendarDayCell(ui/component)로
    // 옮겼다 — 계정 화면의 연속 기록 카드처럼 ReportContract.State가 없는 곳에서도
    // 같은 달력을 쓸 수 있게 하기 위함. 월 격자 계산도 그쪽으로 옮겨졌다.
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
    val collapseDescription = stringResource(Res.string.report_calendar_collapse)
    val expandDescription = stringResource(Res.string.report_calendar_expand)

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
            .animateContentSize()
            .calendarMonthSwipe(
                canPrev = hasSessionInPrev,
                canNext = hasSessionInNext,
                onPrev = { onPrevClicked(unit) },
                onNext = { onNextClicked(unit) }
            )
            // 화살표 버튼이 없어지면 스크린리더로 달을 바꿀 방법이 사라진다.
            // 스와이프를 대신할 커스텀 액션을 달아 둔다.
            .semantics {
                customActions = listOfNotNull(
                    if (hasSessionInPrev) {
                        CustomAccessibilityAction(prevDescription) { onPrevClicked(unit); true }
                    } else null,
                    if (hasSessionInNext) {
                        CustomAccessibilityAction(nextDescription) { onNextClicked(unit); true }
                    } else null,
                    onToggleExpanded?.let { toggle ->
                        CustomAccessibilityAction(
                            if (isExpanded) collapseDescription else expandDescription
                        ) { toggle(!isExpanded); true }
                    }
                )
            }
            // 🎨 UI/UX 개편: 달력도 아래 리포트 카드(DailyReportCard)와 같은 배경색을 쓴다 —
            // 전엔 primary 그라디언트라 화면에서 혼자 튀었다.
            .background(
                color = SleepTheme.surface,
                shape = RoundedCornerShape(16.dp)
            ),
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 월 이동은 화살표 버튼 대신 달력 좌우 스와이프로 한다(위 calendarMonthSwipe).
            // 제목 + 펼침/접힘 아이콘을 한 덩어리로 묶어 가운데 정렬한다(아이콘은 예전엔
            // ReportHeader 오른쪽 끝에 따로 있었다 — 달력과 무관해 보이는 위치였다).
            Box(
                modifier = Modifier
                    .fillMaxWidth(),
                contentAlignment = if (isExpanded) Alignment.TopCenter else Alignment.Center,
            ) {
                Text(
                    text = calendarTitleText,
                    style = MaterialTheme.typography.bodyText,
                    fontWeight = FontWeight.Bold,
                    color = onBackground
                )
                if (onToggleExpanded != null) {
                    IconButton(
                        modifier = Modifier
                            .padding(8.dp)
                            .align(Alignment.TopEnd)
                            .size(IconSize.Default),
                        onClick = { onToggleExpanded(!isExpanded) }
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_calendar),
                            contentDescription = if (isExpanded) collapseDescription else expandDescription,
                            tint = onBackground,
                            modifier = Modifier.size(IconSize.Default)
                        )
                    }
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
                            style = MaterialTheme.typography.bodyText,
                            fontWeight = FontWeight.Medium,
                            color = onBackground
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
                        val hasValidData = reportState.isPreview || reportState.sessionDates.contains(date)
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

/** 점수 구간별 색. 예전의 Color.Red/Color.Magenta 하드코딩 대신 기존 팔레트를 쓴다. */
@Composable
private fun ScoreLegend(modifier: Modifier = Modifier) {
    val scoreColor = SleepTheme.score
    val bands = listOf(
        stringResource(Res.string.report_score_band_excellent) to scoreColor.excellent,
        stringResource(Res.string.report_score_band_good) to scoreColor.good,
        stringResource(Res.string.report_score_band_fair) to scoreColor.fair,
        stringResource(Res.string.report_score_band_poor) to scoreColor.poor,
    )
    Row(
        modifier = modifier.padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        bands.forEach { (label, color) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(color)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.caption,
                    color = onBackground,
                )
            }
        }
    }
}

/** 리포트 상단의 날짜/캘린더 토글 헤더. 캘린더 접기/펼칠 때 높이가 튀지 않도록 고정 높이를 쓴다. */
@Composable
private fun ReportHeader(
    reportState: ReportContract.State,
    rangeItem: ReportRangeTab,
    onSelectItem: (ReportRangeTab) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = formatDate(reportState.date),
            style = MaterialTheme.typography.bodyText,
            fontWeight = FontWeight.Bold,
            color = onBackground
        )
        if(!reportState.isCalendarExpanded) {
            SelectableTabGroup(
                items = ReportRangeTab.entries,
                selectedItem = rangeItem,
                onSelectItem = onSelectItem,
            ) {
                stringResource(it.resId)
            }
        }
    }
}

/**
 * 선택한 하루의 수면 요약. 카드 둘로 나뉜다.
 *
 * 🎨 UI/UX 개편: "카드 재구성" — 예전에는 시간 요약·점수·단계·소음이 카드 하나에 다 들어 있어
 * 스크롤이 길고, 점수는 다른 숫자들과 똑같은 텍스트 한 줄이라 가장 중요한 지표인데도 눈에
 * 띄지 않았다. 카드1(시간 요약 + 점수 게이지)로 "오늘 밤 어땠는지"에 바로 눈이 가게 하고,
 * 카드2(단계 + 소음)로 자세한 내역을 분리한다.
 */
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
) {
    val stageTypes = remember {
        listOf(
            SleepStageType.AWAKE,
            SleepStageType.LIGHT,
            SleepStageType.DEEP,
            SleepStageType.REM
        )
    }
    if (reportData == null) return
    val stageBreakdown = rememberStageBreakdown(stageTypes, reportData)
    val itemMap = dailyItems.associateBy { it.metric }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 카드1 — 시간 요약 + 점수 게이지.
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
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    SummaryItem(itemMap[ReportMetric.SLEEP_DURATION])
                    SummaryItem(itemMap[ReportMetric.SLEEP_LATENCY])
                }
                // 수면 점수는 다른 항목과 같은 텍스트 줄 대신, 가장 눈에 띄는 반원 게이지로 뺀다.
                SleepScoreHalfDonut(score = score)
            }
        }

        // 카드2 — 수면 단계 + 소음.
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
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                GraphHeader(
                    title = stringResource(Res.string.report_section_sleep_stages),
                )
                // 범례는 도넛 옆에 둔다. 예전에는 타임라인과 가로를 반씩 나눠 가졌는데, 그러면
                // 타임라인의 플롯 영역이 소음 그래프의 절반도 안 돼 밤 전체가 뭉개져 보였다.
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SleepStageDonut(
                        breakdown = stageBreakdown,
                        centerMillis = sleepDurationMillis
                    )
                    ChartLegend(
                        modifier = Modifier.weight(1f),
                        items = stageBreakdown,
                        showTypicalRange = true,
                    )
                }
                SleepTimeLineChart(
                    modifier = Modifier.fillMaxWidth(),
                    reportState = reportState,
                    stageTypes = stageTypes,
                    targetDate = targetDate,
                )
                GraphHeader(
                    title = stringResource(Res.string.report_section_noise),
                    unit = "dB",
                    // 요약 그리드에 따로 두는 대신 그래프 바로 위 오른쪽 끝에 붙인다.
                    trailingContent = {
                        itemMap[ReportMetric.AVG_NOISE]?.let { item ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(item.metric.labelRes),
                                    style = MaterialTheme.typography.caption,
                                    color = onBackground
                                )
                                Text(text = item.valueText)
                            }
                        }
                    }
                )
                Box(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    EnvironmentChart(
                        category = EnvironmentCategory.NOISE,
                        values = values,
                        color = EnvironmentCategory.NOISE.toStatus(values).primaryColor,
                        labelStyle = labelStyle
                    )
                }
                // EnvironmentChart의 실제 플롯 영역(왼쪽 LABEL_WIDTH+Y_AXIS_PADDING, 오른쪽 Y_AXIS_PADDING
                // 만큼 여백)과 가로 길이를 맞춰, 취침/기상 시각 텍스트가 그래프의 시작/끝 x좌표와 정렬되게 한다.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = LABEL_WIDTH + Y_AXIS_PADDING, end = Y_AXIS_PADDING),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = bedTimeText,
                        style = labelStyle,
                        color = onBackground
                    )
                    Text(
                        text = wakeTimeText,
                        style = labelStyle,
                        color = onBackground
                    )
                }
            }
        }
    }
}

/** 이번 주 평균을 지난 주와 비교해 보여주는 주간 요약 카드. */
@Composable
fun WeeklyReportCard(
    reportState: ReportContract.State,
    labelStyle: TextStyle,
    xLabels: List<ChartDataEntity>,
    textMeasurer: TextMeasurer,
    items: List<ComparisonItem> = emptyList(),
) {
    val itemMap = items.associateBy { it.metric }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
            // 예전에는 페이지 배경과 같은 색이어서 카드로 보이지 않았고 둥근 모서리도
            // 드러나지 않았다. surface 로 올려 캘린더 아래 영역이 카드로 읽히게 한다.
            .background(
                color = SleepTheme.surface,
                shape = RoundedCornerShape(16.dp)
            ),
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier
                // 마지막 그래프 아래가 8dp 뿐이라 x축 라벨이 카드 테두리에 붙어 있었다.
                .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 24.dp),
            // SpaceBetween 은 verticalScroll 안에서는 나눌 여백이 없어 Top 과 같다.
            // 그래프 세 개가 서로 붙어 있던 것도 이 때문이다.
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 주간 평균 요약. "오늘" 탭과 같은 SummaryItem 을 써서 두 탭의 숫자 배치를 맞춘다.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                SummaryItem(itemMap[ReportMetric.SLEEP_DURATION])
                SummaryItem(itemMap[ReportMetric.SLEEP_SCORE])
                SummaryItem(itemMap[ReportMetric.SLEEP_LATENCY])
            }

            // 🎨 UI/UX 개편: "주간 x축 라벨 중복 제거" — 세 차트가 같은 날짜 라벨을 각자
            // 그리던 것을 맨 아래(SLEEP_LATENCY) 차트에서만 그리도록 통일한다.
            TimeChart(
                reportState = reportState,
                selectedMetric = ReportMetric.SLEEP_DURATION,
                xLabels = xLabels,
                textMeasurer = textMeasurer,
                labelStyle = labelStyle,
                showLabels = false,
            )

            TimeChart(
                reportState = reportState,
                selectedMetric = ReportMetric.SLEEP_SCORE,
                xLabels = xLabels,
                textMeasurer = textMeasurer,
                labelStyle = labelStyle,
                showLabels = false,
            )
            TimeChart(
                reportState = reportState,
                selectedMetric = ReportMetric.SLEEP_LATENCY,
                xLabels = xLabels,
                textMeasurer = textMeasurer,
                labelStyle = labelStyle,
            )
        }
    }
}

/** 그래프 영역의 제목/범례 헤더. */
@Composable
private fun GraphHeader(
    title: String,
    unit: String? = null,
    // 그래프 오른쪽 끝에 붙는 값(예: 평균 소음).
    trailingContent: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyHighlight,
                fontWeight = FontWeight.Bold,
                color = onBackground
            )
            unit?.let {
                Text(
                    text = "($it)",
                    style = MaterialTheme.typography.bodyHighlight,
                    color = onBackground
                )
            }
        }
        trailingContent?.invoke()
    }
}

/** 비교 카드에 쓰이는 지표 하나(값 + 증감 표시)를 그리는 작은 타일. */
@Composable
private fun SummaryItem(item: ComparisonItem?) {
    if (item == null) return
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = stringResource(item.metric.labelRes),
            style = MaterialTheme.typography.caption,
            color = onBackground
        )
        Text(
            text = item.valueText,
        )
    }
}

// 소음 y축에 항상 표시할 정상+비정상(위험) 참고 범위입니다.
// 실측값이 이 범위보다 좁으면 이 범위로, 이 범위보다 넓으면 실측값 기준으로 넓어집니다.
private const val NOISE_CHART_MIN = 0f
private const val NOISE_CHART_MAX = 90f

private const val NOISE_SPIKE_RATIO = 1.5f

// 💡 소음측정 정확도 개선: environmentHistory의 한 원소는 30초 버킷 하나에 해당합니다.
// 단발성 스파이크(알림음, 한 번의 뒤척임 등) 하나만으로 "소음 상승"이라 단정하지 않도록,
// 깨어난 구간에 30초 버킷이 2개 이상 있을 때는 임계값을 넘는 버킷이 연속으로 이어질 때만
// 원인으로 인정합니다. 구간이 버킷 1개뿐이라면(짧은 각성) 더 잘게 쪼갤 해상도가 없으므로
// 해당 버킷 단독 값으로 판단합니다.
private const val MIN_SUSTAINED_SPIKE_BUCKETS = 2
private fun <T> resolveWakeCause(
    environmentHistory: List<T>,
    startRatio: Float,
    endRatio: Float,
    avgNoise: Float,
    noiseOf: (T) -> Float,
    briefLabel: String,
    noiseSpikeLabel: String,
): String {
    if (environmentHistory.isEmpty()) return briefLabel

    val size = environmentHistory.size
    val startIdx = (startRatio * size).toInt().coerceIn(0, size - 1)
    val endIdx = (endRatio * size).toInt().coerceIn(startIdx, size - 1)
    val window = environmentHistory.subList(startIdx, endIdx + 1)
    if (window.isEmpty()) return briefLabel

    val spikeThreshold = if (avgNoise > 0f) avgNoise * NOISE_SPIKE_RATIO else null

    spikeThreshold?.let {
        val noiseSpike = if (window.size == 1) {
            noiseOf(window[0]) >= spikeThreshold
        } else {
            var currentRun = 0
            var maxRun = 0
            for (item in window) {
                if (noiseOf(item) >= spikeThreshold) {
                    currentRun++
                    maxRun = maxOf(maxRun, currentRun)
                } else {
                    currentRun = 0
                }
            }
            maxRun >= MIN_SUSTAINED_SPIKE_BUCKETS
        }
        return if (noiseSpike) noiseSpikeLabel else briefLabel
    }
    return briefLabel

}

// 🎨 UI/UX 개편(불확실성을 디자인으로): 타임라인 막대 양 끝을 흐리게 만드는 정도.
// SEGMENT_EDGE_FADE: 페이드 폭의 절대 상한(짧은 구간에서도 과하게 흐려지지 않도록).
// SEGMENT_EDGE_ALPHA: 가장자리에서의 최소 불투명도 — 0으로 두면 배경과 완전히 섞여
// 구간이 끊어진 것처럼 보이므로, 바탕 레인 알파(0.10f)보다는 확실히 높게 둔다.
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
    // 거터를 공유해서 플롯 영역을 맞추고 있고, 그 거터가 지금까지 비어 있었다.
    val textMeasurer = rememberTextMeasurer()
    val stageLabelStyle = MaterialTheme.typography.caption.copy(
        color = onBackground
    )
    val stageNames = stageTypes.associateWith { stringResource(it.stageNameRes) }
    val wakeCauseBrief = stringResource(Res.string.report_wake_cause_brief)
    val wakeCauseNoiseSpike = stringResource(Res.string.report_wake_cause_noise_spike)
    val minuteUnit = stringResource(Res.string.report_unit_minute)

    val environmentHistory = reportState.reportData?.environmentHistory ?: emptyList()
    val avgNoise = reportState.reportData?.avgNoise ?: 0f

    val stageTimeLine = if (reportState.isPreview) {
        val bedTime = reportState.reportData?.dailyBedTimes?.get(targetDate)
        val wakeTime = reportState.reportData?.dailyWakeTimes?.get(targetDate)
        if (bedTime != null && wakeTime != null) {
            var currentInstant = bedTime.toInstant(TimeZone.currentSystemDefault())
            reportState.reportData.stageTimeline.map { stage ->
                val start = currentInstant.toLocalDateTime(TimeZone.currentSystemDefault())
                currentInstant = currentInstant.plus(stage.duration)
                stage.copy(startTime = start)
            }
        } else reportState.reportData?.stageTimeline ?: emptyList()
    } else reportState.reportData?.stageTimeline ?: emptyList()

    val mergedTimeline = remember(stageTimeLine) {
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
                        // 아래 그래프(심박수/소음)와 가로 축을 맞추기 위해 사용한
                        // LABEL_WIDTH + Y_AXIS_PADDING 만큼의 왼쪽 여백을 탭 좌표 계산에도 반영합니다.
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
                                if (stage.type == SleepStageType.AWAKE) {
                                    val durationMin = stage.durationMillis / 60000
                                    val startRatio = accumulatedTime.toFloat() / totalDurationMillis
                                    val endRatio =
                                        (accumulatedTime + stage.durationMillis).toFloat() / totalDurationMillis
                                    val cause = resolveWakeCause(
                                        environmentHistory = environmentHistory,
                                        startRatio = startRatio,
                                        endRatio = endRatio,
                                        avgNoise = avgNoise,
                                        noiseOf = { it.noise },
                                        briefLabel = wakeCauseBrief,
                                        noiseSpikeLabel = wakeCauseNoiseSpike,
                                    )
                                    tooltipInfo = offset to "$cause (${durationMin}$minuteUnit)"
                                } else {
                                    tooltipInfo = null
                                }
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

            // 1. 레인마다 이름과 옅은 바탕을 깔아 두는 영역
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

            // 2. 실제 타임라인 데이터를 기반으로 수면 단계 바(Bar)를 그리는 영역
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

                        // 🎨 UI/UX 개편: 구간 경계를 딱딱한 선 대신 부드러운 그라데이션으로.
                        // 모델이 "몇 시 몇 분에 단계가 바뀌었는지"를 그 정밀도로 안다고
                        // 주장할 근거가 없다(에포크 경계 자체가 근사치) — 경계를 흐리게
                        // 그리면 과신하지 않으면서도 전문적으로 보인다. 페이드 폭은 막대
                        // 폭의 15%와 6dp 중 작은 쪽으로 제한해 짧은 구간에서 가운데까지
                        // 흐려지지 않게 한다.
                        val fadeWidth = minOf(barWidth * 0.15f, SEGMENT_EDGE_FADE.toPx(), barWidth / 2f)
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
                            Brush.horizontalGradient(listOf(color, color), startX = xStart, endX = xEnd)
                        }

                        drawRoundRect(
                            brush = brush,
                            topLeft = Offset(xStart, yOffset),
                            size = Size(barWidth, rowHeightPx),
                            cornerRadius = CornerRadius(barCornerRadius, barCornerRadius)
                        )

                        // 탭해야만 보이던 "소음 때문일 수 있음" 판정을, 탭 없이도 바로 눈에
                        // 들어오게 표시한다 — 같은 resolveWakeCause 판정을 그대로 재사용해
                        // 탭 툴팁과 항상 같은 결과를 보장한다.
                        if (stage.type == SleepStageType.AWAKE) {
                            val startRatio = accumulatedTime.toFloat() / totalDurationMillis
                            val endRatio =
                                (accumulatedTime + stage.durationMillis).toFloat() / totalDurationMillis
                            val cause = resolveWakeCause(
                                environmentHistory = environmentHistory,
                                startRatio = startRatio,
                                endRatio = endRatio,
                                avgNoise = avgNoise,
                                noiseOf = { it.noise },
                                briefLabel = wakeCauseBrief,
                                noiseSpikeLabel = wakeCauseNoiseSpike,
                            )
                            if (cause == wakeCauseNoiseSpike) {
                                val markerCenter = Offset((xStart + xEnd) / 2f, yOffset + rowHeightPx / 2f)
                                drawCircle(
                                    color = Color.White,
                                    radius = 2.5.dp.toPx(),
                                    center = markerCenter,
                                )
                                drawCircle(
                                    color = Color.Black.copy(alpha = 0.5f),
                                    radius = 2.5.dp.toPx(),
                                    center = markerCenter,
                                    style = Stroke(width = 1.dp.toPx()),
                                )
                            }
                        }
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

/** 요일별 취침/기상 시각을 비교해 보여주는 차트. */
@Composable
fun TimeChart(
    reportState: ReportContract.State,
    selectedMetric: ReportMetric,
    xLabels: List<ChartDataEntity>,
    textMeasurer: TextMeasurer,
    labelStyle: TextStyle,
    // 🎨 UI/UX 개편: "주간 x축 라벨 중복 제거" — WeeklyReportCard 가 이 컴포저블을 3번
    // 쌓아 그리는데 각자 날짜 라벨을 그리면 같은 줄이 3번 반복된다. 기본값은 true(기존
    // 동작 유지)이고, 맨 아래 차트가 아닌 나머지만 호출부에서 false 로 끈다.
    showLabels: Boolean = true,
) {
    val finalReportData = reportState.weeklyChartData ?: return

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
    var selectedDate by remember(xLabels) { mutableStateOf(reportState.date) }

    val selectedBedTime = finalReportData.dailyBedTimes[selectedDate]
    val selectedWakeTime = finalReportData.dailyWakeTimes[selectedDate]
    val selectedScore = finalReportData.dailyScores[selectedDate]
    val selectedLatency = finalReportData.dailySleepLatencyMinutes[selectedDate]
    val noRecordText = stringResource(Res.string.report_no_record)
    val pointUnit = stringResource(Res.string.report_unit_point)

    Column(modifier = Modifier.fillMaxWidth()) {
        // 예전에는 그래프 위에 고른 날짜의 값만 가운데 떠 있어서, 세 그래프가 각각 무엇을
        // 그린 것인지 알 수 없었다("오늘" 탭에는 GraphHeader 로 제목이 붙어 있다).
        // 같은 헤더를 재사용해 왼쪽은 제목, 오른쪽은 값으로 둔다.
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
        // 맨 위 y축 라벨이 Canvas 꼭대기에 중심을 두고 그려져서, 제목 바로 아래에 붙는다.
        // 캔버스 안에서 띄우면 모든 눈금 간격이 달라지므로 바깥에서 한 칸 띄운다.
        GraphHeader(
            title = stringResource(selectedMetric.labelRes),
            trailingContent = {
                Text(
                    text = valueText,
                    style = labelStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.Black),
                    color = primary
                )
            }
        )
        Spacer(Modifier.height(10.dp))

        WeeklyBarChart(
            xLabels = xLabels,
            yLabels = yLabels,
            selectedDate = selectedDate,
            onDateSelected = { date -> selectedDate = date },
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

/** 요일별 수면 시간/점수를 막대 그래프로 비교해 보여준다. */
@Composable
private fun WeeklyBarChart(
    xLabels: List<ChartDataEntity>,
    yLabels: List<String>,
    selectedDate: LocalDate,
    onDateSelected: (LocalDate) -> Unit,
    textMeasurer: TextMeasurer,
    labelStyle: TextStyle,
    calculateY: ((chartHeight: Float, date: LocalDate, isBedTime: Boolean?) -> Float?)? = null,
    showLabels: Boolean = true,
) {
    val primaryColor = primary
    val secondaryColor = secondary
    val highlightColor = MaterialTheme.colorScheme.tertiary
    val onBackgroundColor = onBackground

    var stepXState by remember { mutableFloatStateOf(0f) }
    var chartStartXState by remember { mutableFloatStateOf(0f) }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (showLabels) 100.dp + X_AXIS_PADDING else 100.dp)
            .pointerInput(xLabels, stepXState, chartStartXState) {
                detectTapGestures { offset ->
                    if (stepXState <= 0f || xLabels.isEmpty()) return@detectTapGestures
                    // 탭 위치에서 가장 가까운 날짜의 인덱스를 계산
                    val rawIndex = ((offset.x - chartStartXState) / stepXState).roundToInt()
                    val clampedIndex = rawIndex.coerceIn(0, xLabels.lastIndex)
                    onDateSelected(xLabels[clampedIndex].date)
                }
            }
    ) {
        val chartHeight = if (showLabels) size.height - X_AXIS_PADDING.toPx() else size.height
        val stepY = chartHeight / (yLabels.size - 1).coerceAtLeast(1)

        val chartStartX = LABEL_WIDTH.toPx() + Y_AXIS_PADDING.toPx()
        val chartEndX = size.width - Y_AXIS_PADDING.toPx()
        val gridLineWidth = chartEndX - chartStartX
        val denominator = (xLabels.size - 1).coerceAtLeast(1)
        val stepX = gridLineWidth / denominator

        // 제스처 핸들러가 참조할 값 갱신
        stepXState = stepX
        chartStartXState = chartStartX

        yLabels.forEachIndexed { i, label ->
            val y = chartHeight - i * stepY
            val measured = textMeasurer.measure(label, labelStyle)
            drawText(
                measured,
                topLeft = Offset(
                    x = chartStartX - measured.size.width - Y_AXIS_PADDING.toPx(),
                    y = y - measured.size.height / 2f
                )
            )
            drawLine(
                color = onBackgroundColor.copy(alpha = 0.15f),
                start = Offset(chartStartX, y),
                end = Offset(chartEndX, y),
                strokeWidth = 1.dp.toPx()
            )
        }

        var totalBedTimeY = 0f
        var bedTimeCount = 0
        var totalWakeTimeY = 0f
        var wakeTimeCount = 0

        xLabels.forEachIndexed { i, entity ->
            val x = chartStartX + (i * stepX)
            val isSelected = entity.date == selectedDate

            if (showLabels) {
                val labelMeasured = textMeasurer.measure(
                    entity.labelText,
                    if (isSelected) labelStyle.copy(fontWeight = FontWeight.Bold) else labelStyle
                )
                drawText(
                    labelMeasured,
                    topLeft = Offset(
                        x = x - labelMeasured.size.width / 2f,
                        chartHeight + 4.dp.toPx()
                    )
                )
            }

            // 선택된 날짜 컬럼에 은은한 배경 하이라이트 (터치 피드백 — 캔버스 말풍선 아님)
            if (isSelected) {
                drawRect(
                    color = highlightColor.copy(alpha = 0.12f),
                    topLeft = Offset(x - stepX / 2f, 0f),
                    size = Size(stepX, chartHeight)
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
                        topLeft = Offset(x - BAR_WIDTH.toPx() / 2f, topY),
                        size = Size(BAR_WIDTH.toPx(), barHeight),
                        cornerRadius = CornerRadius(16.dp.toPx()),
                        alpha = if (isSelected) 1f else 0.85f
                    )
                    totalBedTimeY += bedTimeY
                    bedTimeCount++
                    totalWakeTimeY += wakeTimeY
                    wakeTimeCount++
                }

                val scoreY = getY(chartHeight, entity.date, null)
                if (scoreY != null) {
                    drawRoundRect(
                        color = primaryColor,
                        topLeft = Offset(x - BAR_WIDTH.toPx() / 2f, scoreY),
                        size = Size(BAR_WIDTH.toPx(), chartHeight - scoreY),
                        cornerRadius = CornerRadius(16.dp.toPx()),
                        alpha = if (isSelected) 1f else 0.85f
                    )
                }
            }
        }

        if (bedTimeCount > 0 && wakeTimeCount > 0) {
            val finalAverageBedY = totalBedTimeY / bedTimeCount
            val finalAverageWakeY = totalWakeTimeY / wakeTimeCount
            drawLine(
                color = primaryColor,
                start = Offset(chartStartX, finalAverageBedY),
                end = Offset(chartEndX, finalAverageBedY),
                strokeWidth = 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            )
            drawLine(
                color = secondaryColor,
                start = Offset(chartStartX, finalAverageWakeY),
                end = Offset(chartEndX, finalAverageWakeY),
                strokeWidth = 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            )
        }
    }
}

/** startDate가 속한 주의 7일치 요일 라벨(차트 x축 등에 쓰임)을 만든다. */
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

/**
 * 캘린더가 펼쳐져 있으면(월간) 그 달의 1일~말일을, 접혀 있으면(주간) targetDate가 속한
 * 월요일~일요일 범위를 반환한다. 캘린더에 표시할 날짜 범위를 결정하는 함수.
 */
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

// ── 소음 그래프 아래 프리미엄 섹션 ──────────────────────────────

/**
 * 코골이 분석.
 *
 * ⚠ 현재 코골이를 판정할 데이터가 앱 어디에도 없다. 소음은 크기(dB) 하나뿐이고 타임스탬프도
 * 주파수 정보도 없어서, 지금 있는 것만으로 "코골이 몇 회"를 만들어내면 근거 없는 숫자가 된다.
 * ml 파이프라인에 코골이 신호가 추가되기 전까지는 준비 중임을 알리는 데서 멈춘다.
 */
/** 코골이 분석 섹션(현재 플레이스홀더/안내 영역). */
@Composable
private fun SnoringAnalysisSection() {
    ReportInfoCard(title = stringResource(Res.string.report_snoring_analysis_title)) {
        Text(
            text = stringResource(Res.string.report_snoring_analysis_body),
            style = MaterialTheme.typography.caption,
            color = onBackground
        )
    }
}

/**
 * AI 수면 개선 조언.
 *
 * 지금은 규칙 엔진 결과를 그대로 보여준다. 백엔드 LLM 연동(문장 다듬기)이 붙으면 그 결과로
 * 교체하되, 호출이 실패하면 지금과 같은 이 문구로 되돌아온다. 조언 영역이 통째로 사라지는
 * 일은 없어야 한다.
 */
/** AI 수면 조언 섹션. [ReportViewModel.loadSleepAdvice]가 갱신하는 Idle/Loading/Fallback/Loaded 상태를 각각 다르게 그린다. */
@Composable
private fun SleepAdviceSection(
    adviceState: ReportContract.SleepAdviceUiState,
    onRetry: () -> Unit = {},
) {
    ReportInfoCard(title = stringResource(Res.string.report_ai_advice_title)) {
        when (adviceState) {
            is ReportContract.SleepAdviceUiState.Loaded -> {
                Text(
                    text = adviceState.text,
                    style = MaterialTheme.typography.bodyText,
                    color = onBackground,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "✨ AI 기반 조언",
                        style = MaterialTheme.typography.caption,
                        color = primary
                    )
                }
            }
            is ReportContract.SleepAdviceUiState.Fallback -> {
                Text(
                    text = adviceState.text,
                    style = MaterialTheme.typography.bodyText,
                    color = onBackground,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "기본 안내",
                        style = MaterialTheme.typography.caption,
                        color = onBackground.copy(alpha = 0.5f)
                    )
                    Text(
                        text = "다시 시도",
                        style = MaterialTheme.typography.caption,
                        color = primary,
                        modifier = Modifier.clickable { onRetry() }
                    )
                }
            }
            ReportContract.SleepAdviceUiState.Loading -> {
                Text(
                    text = stringResource(Res.string.report_ai_advice_loading),
                    style = MaterialTheme.typography.bodyText,
                    color = onBackground.copy(alpha = 0.5f)
                )
            }
            ReportContract.SleepAdviceUiState.Idle -> {
                Text(
                    text = "조언은 프리미엄 회원에게 제공됩니다.",
                    style = MaterialTheme.typography.bodyText,
                    color = onBackground.copy(alpha = 0.5f)
                )
            }
        }
    }
}

/** 비교에 의미가 생기려면 최소 이만큼은 쌓여 있어야 한다. */
private const val MIN_COMPARISON_SESSIONS = 3

/**
 * 나의 최근 평균과 오늘을 비교한다.
 *
 * 항목 이름은 "평균 사용자와 비교"였지만 실제로는 본인의 과거 평균과 견준다(결정 사항).
 * 화면 문구도 그에 맞춰 "나의 최근 수면과 비교"로 적어 사용자를 오해시키지 않는다.
 */
/** "나의 최근 수면과 비교" 섹션 — 오늘 수치를 최근 N일 평균과 나란히 보여준다. */
@Composable
private fun SelfComparisonSection(
    today: ReportContract.ReportData,
    previousDay: ReportContract.ReportData? = null,
    recentAverage: ReportContract.ReportData?,
    sampleCount: Int,
) {
    ReportInfoCard(title = stringResource(Res.string.report_self_comparison_title)) {
        if (recentAverage == null || sampleCount < MIN_COMPARISON_SESSIONS) {
            Text(
                text = stringResource(
                    Res.string.report_self_comparison_insufficient,
                    MIN_COMPARISON_SESSIONS
                ),
                style = MaterialTheme.typography.caption,
                color = onBackground
            )
            return@ReportInfoCard
        }

        val hourUnit = stringResource(Res.string.report_unit_hour)
        val minuteUnit = stringResource(Res.string.report_unit_minute)
        val pointUnit = stringResource(Res.string.report_unit_point)

        // 평균 계산에 쓸 기록이 없으면 각 값은 null 이다. 그런 항목은 아예 그리지 않는다.
        ComparisonRow(
            label = stringResource(Res.string.report_metric_sleep_duration),
            todayValue = today.sleepMinutes,
            averageValue = recentAverage.averageSleepMinutes?.toDouble(),
            format = { "${(it / 60).toInt()}$hourUnit ${(it % 60).toInt()}$minuteUnit" }
        )
        ComparisonRow(
            label = stringResource(Res.string.report_metric_sleep_score),
            todayValue = today.sleepScore.toDouble(),
            averageValue = recentAverage.averageScore?.toDouble(),
            format = { "${it.toInt()}$pointUnit" }
        )
        ComparisonRow(
            label = stringResource(Res.string.report_metric_sleep_latency),
            todayValue = today.sleepLatencyMinutes,
            averageValue = recentAverage.averageLatencyMinutes,
            format = { "${it.toInt()}$minuteUnit" }
        )

        // 취침시각과 수면단계를 각각의 숫자로만 두지 않고, 늦게 잔 날이 실제로 깊은 잠에
        // 영향을 줬는지까지 엮어서 보여준다 — 추세가 뚜렷할 때만(미미한 차이는 노이즈로 본다).
        recentAverage.lateBedtimeDeepSleepRatioDeltaPp
            ?.takeIf { it >= MIN_MEANINGFUL_CORRELATION_PP }
            ?.let { deltaPp ->
                Text(
                    text = stringResource(
                        Res.string.report_late_bedtime_deep_sleep_insight,
                        deltaPp.toInt()
                    ),
                    style = MaterialTheme.typography.caption,
                    color = onBackground,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

        // 어제 판정에서 추천한 트랙을 오늘 밤 실제로 들었다면, 그게 도움이 됐는지까지 닫아
        // 보여준다 — 다른 사용자 평점이 아니라 "내 추천이 내게 어땠는가"라는 1인용 피드백.
        RecommendationFeedback.evaluate(today, previousDay, recentAverage)?.let { feedback ->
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
                color = onBackground,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/** 이 이상(%p) 차이가 나야 "늦게 자면 깊은 잠이 준다"를 노이즈가 아니라 추세로 본다. */
private const val MIN_MEANINGFUL_CORRELATION_PP = 3.0

/** 비교 섹션에서 지표 한 줄(오늘 값 vs 평균 값)을 그린다. */
@Composable
private fun ComparisonRow(
    label: String,
    todayValue: Double,
    averageValue: Double?,
    format: (Double) -> String,
) {
    if (averageValue == null) return
    val diff = todayValue - averageValue
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.caption,
            color = onBackground
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = format(todayValue),
                style = MaterialTheme.typography.bodyHighlight,
                color = onBackground
            )
            Text(
                text = if (diff >= 0) "▲ ${format(diff)}" else "▼ ${format(-diff)}",
                style = MaterialTheme.typography.caption,
                color = onBackground
            )
        }
    }
}

/**
 * 실측 데이터가 없는 미리보기(preview) 상태에서, 게스트가 아닌 비프리미엄 유저에게
 * 월간요약/장기추세 카드를 블러+잠금 미리보기로 보여줄 때 쓰는 더미 데이터.
 *
 * 블러 처리된 뒤 잠금 아이콘으로 가려지므로 정확한 값은 의미가 없다 — 그래도 업그레이드를
 * 유도하는 미리보기이니 "그럭저럭 괜찮은 수면"처럼 보이는 값을 쓴다.
 */
private val PREVIEW_MONTHLY_REPORT_DATA = ReportContract.ReportData(
    sessionId = "preview",
    environmentHistory = emptyList(),
    bedTime = LocalDateTime(2024, 1, 1, 23, 30),
    wakeTime = LocalDateTime(2024, 1, 2, 7, 0),
    sleepLatencyMinutes = 12.0,
    sleepScore = 78,
    awakeMinutes = 10.0,
    lightMinutes = 180.0,
    deepMinutes = 90.0,
    remMinutes = 90.0,
    sleepMinutes = 360.0,
    targetMinutes = 420.0,
    stageTimeline = emptyList(),
    wakeCount = 1,
    avgNoise = 0f,
    isNoiseDanger = false,
    dailyBedTimes = mapOf(LocalDate(2024, 1, 1) to LocalDateTime(2024, 1, 1, 23, 30)),
    dailyWakeTimes = mapOf(LocalDate(2024, 1, 1) to LocalDateTime(2024, 1, 2, 7, 0)),
    dailySleepMinutes = mapOf(LocalDate(2024, 1, 1) to 440.0),
    dailyScores = mapOf(LocalDate(2024, 1, 1) to 78),
    dailySleepLatencyMinutes = mapOf(LocalDate(2024, 1, 1) to 12.0),
    dailyWakeCounts = mapOf(LocalDate(2024, 1, 1) to 1),
    totalWakeCount = 1,
    dailyAvgNoises = mapOf(LocalDate(2024, 1, 1) to 0f),
)

/** [PREVIEW_MONTHLY_REPORT_DATA]와 같은 목적의 장기 추세 미리보기 — 개선되는 추세처럼 보이게 구성. */
private val PREVIEW_MONTHLY_TREND = listOf(
    ReportContract.MonthlyTrendPoint(
        month = LocalDate(2023, 11, 1),
        averageScore = 65,
        averageDeepRatioPercent = 18.0,
        sessionCount = 10,
    ),
    ReportContract.MonthlyTrendPoint(
        month = LocalDate(2023, 12, 1),
        averageScore = 72,
        averageDeepRatioPercent = 21.0,
        sessionCount = 14,
    ),
    ReportContract.MonthlyTrendPoint(
        month = LocalDate(2024, 1, 1),
        averageScore = 80,
        averageDeepRatioPercent = 24.0,
        sessionCount = 16,
    ),
)

/**
 * 캘린더를 펼쳤을 때 보여주는 "선택한 달 요약 + 전월 비교" 카드(프리미엄 전용).
 *
 * [CalendarComparisonCard]/[PremiumReportSections]와 같은 블러+잠금 패턴을 재사용한다.
 * 지표별 비교 줄은 [SelfComparisonSection]이 쓰는 [ComparisonRow]를 그대로 재사용한다 —
 * "오늘 vs 평균"과 "이번 달 vs 전달"은 값+▲▼라는 같은 모양이면 충분하다.
 */
@Composable
private fun MonthlySummaryCard(
    monthlyChartData: ReportContract.ReportData?,
    prevMonthlyChartData: ReportContract.ReportData?,
    isUserPremium: Boolean,
    onUpgradeClicked: () -> Unit,
) {
    if (monthlyChartData == null) return
    val hourUnit = stringResource(Res.string.report_unit_hour)
    val minuteUnit = stringResource(Res.string.report_unit_minute)
    val pointUnit = stringResource(Res.string.report_unit_point)

    val cardContent: @Composable () -> Unit = {
        ReportInfoCard(title = stringResource(Res.string.report_monthly_summary_title)) {
            ComparisonRow(
                label = stringResource(Res.string.report_metric_sleep_duration),
                todayValue = (monthlyChartData.averageSleepMinutes ?: 0).toDouble(),
                averageValue = prevMonthlyChartData?.averageSleepMinutes?.toDouble(),
                format = { "${(it / 60).toInt()}$hourUnit ${(it % 60).toInt()}$minuteUnit" }
            )
            ComparisonRow(
                label = stringResource(Res.string.report_metric_sleep_score),
                todayValue = (monthlyChartData.averageScore ?: 0).toDouble(),
                averageValue = prevMonthlyChartData?.averageScore?.toDouble(),
                format = { "${it.toInt()}$pointUnit" }
            )
            ComparisonRow(
                label = stringResource(Res.string.report_metric_sleep_latency),
                todayValue = monthlyChartData.averageLatencyMinutes ?: 0.0,
                averageValue = prevMonthlyChartData?.averageLatencyMinutes,
                format = { formatSleepDurationFromMillis((it * 60000).toLong(), hourUnit, minuteUnit) }
            )
        }
    }

    if (isUserPremium) {
        cardContent()
    } else {
        Box {
            Box(modifier = Modifier.blur(12.dp)) { cardContent() }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable { onUpgradeClicked() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_lock),
                    contentDescription = null,
                    tint = onBackground,
                    modifier = Modifier.size(IconSize.Default)
                )
            }
        }
    }
}

/**
 * 최근 N개월의 월별 평균 점수를 막대로 늘어놓는다(프리미엄 전용).
 *
 * [MonthlySummaryCard]가 "이번 달 vs 저번 달" 1회 비교라면, 이 섹션은 "이 앱을 쓰기 시작한
 * 뒤로 실제로 나아지고 있는지"를 더 긴 창에서 보여준다. 추세라고 부를 게 없는 1개월 이하면
 * 그리지 않는다. [MonthlySummaryCard]와 같은 블러+잠금 패턴을 재사용한다.
 */
@Composable
private fun LongTermTrendSection(
    trend: List<ReportContract.MonthlyTrendPoint>,
    isUserPremium: Boolean,
    onUpgradeClicked: () -> Unit,
) {
    if (trend.size < 2) return
    val pointUnit = stringResource(Res.string.report_unit_point)
    val maxScore = trend.maxOf { it.averageScore }.coerceAtLeast(1)

    val cardContent: @Composable () -> Unit = {
        ReportInfoCard(title = stringResource(Res.string.report_long_term_trend_title)) {
            Row(
                modifier = Modifier.fillMaxWidth().height(72.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                trend.forEach { point ->
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        Text(
                            text = "${point.averageScore}$pointUnit",
                            style = MaterialTheme.typography.caption,
                            color = onBackground,
                        )
                        Spacer(Modifier.height(2.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.5f)
                                .fillMaxHeight(point.averageScore.toFloat() / maxScore)
                                .background(primary, RoundedCornerShape(4.dp))
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${point.month.month.number}월",
                            style = MaterialTheme.typography.caption,
                            color = onBackground.copy(alpha = 0.7f),
                        )
                    }
                }
            }
        }
    }

    if (isUserPremium) {
        cardContent()
    } else {
        Box {
            Box(modifier = Modifier.blur(12.dp)) { cardContent() }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable { onUpgradeClicked() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_lock),
                    contentDescription = null,
                    tint = onBackground,
                    modifier = Modifier.size(IconSize.Default)
                )
            }
        }
    }
}

/**
 * 캘린더를 펼쳤을 때 보여주는 비교 요약 카드(프리미엄 전용).
 *
 * [PremiumReportSections]의 블러+잠금 패턴을 그대로 재사용한다 — 같은 화면에 두 가지
 * 잠금 표현이 섞이면 "이건 왜 다르게 잠겨 있지"로 읽힌다.
 */
@Composable
private fun CalendarComparisonCard(
    items: List<ComparisonItem>,
    title: String,
    isUserPremium: Boolean,
    onUpgradeClicked: () -> Unit,
) {
    if (items.isEmpty()) return

    val cardContent: @Composable () -> Unit = {
        ReportInfoCard(title = title) {
            items.forEach { item -> ComparisonSummaryRow(item) }
        }
    }

    if (isUserPremium) {
        cardContent()
    } else {
        Box {
            Box(modifier = Modifier.blur(12.dp)) { cardContent() }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable { onUpgradeClicked() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_lock),
                    contentDescription = null,
                    tint = onBackground,
                    modifier = Modifier.size(IconSize.Default)
                )
            }
        }
    }
}

/** [CalendarComparisonCard] 안에서 지표 한 줄(값 + 증감 방향)을 그린다. */
@Composable
private fun ComparisonSummaryRow(item: ComparisonItem) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(item.metric.labelRes),
            style = MaterialTheme.typography.caption,
            color = onBackground
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = item.valueText,
                style = MaterialTheme.typography.bodyHighlight,
                color = onBackground
            )
            item.isIncrease?.let { increase ->
                Text(
                    text = if (increase) "▲" else "▼",
                    style = MaterialTheme.typography.caption,
                    color = onBackground.copy(alpha = 0.6f)
                )
            }
        }
    }
}

/** 프리미엄 섹션들이 공유하는 카드 껍데기. */
/** 리포트 수치가 어떻게 계산되는지 설명하는 안내 카드. */
@Composable
private fun ReportInfoCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            // 예전에는 페이지 배경과 같은 색이어서 카드로 보이지 않았고 둥근 모서리도
            // 드러나지 않았다. surface 로 올려 캘린더 아래 영역이 카드로 읽히게 한다.
            .background(
                color = SleepTheme.surface,
                shape = RoundedCornerShape(16.dp)
            ),
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyHighlight,
                color = onBackground
            )
            content()
        }
    }
}

/**
 * 소음 그래프 아래 프리미엄 영역 묶음.
 *
 * 프리미엄이 아니면 각 영역을 [GatedReportSection] 잠금 카드로 대체한다. 잠금 카드는
 * 예전부터 정의만 되어 있고 아무 데서도 쓰이지 않던 컴포저블인데, 정확히 이 용도로
 * 만들어 둔 것으로 보여 그대로 살려 쓴다.
 */
@Composable
internal fun PremiumReportSections(
    reportData: ReportContract.ReportData?,
    previousDay: ReportContract.ReportData? = null,
    recentAverage: ReportContract.ReportData?,
    recentSampleCount: Int,
    adviceState: ReportContract.SleepAdviceUiState,
    isUserPremium: Boolean,
    isGuest: Boolean = true,
    onUpgradeClicked: () -> Unit,
    onAdviceRetry: () -> Unit = {},
) {
    if (reportData == null) return

    // 게스트는 프리미엄 섹션 자체를 숨긴다.
    if (isGuest) return

    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (isUserPremium) {
            // 🎨 UI/UX 개편: 자기비교(트렌드)를 맨 앞으로 — 모델의 절대 수치(macro F1 ~0.4)는
            // 불확실해도, 매일 비슷한 방향으로 편향된다면 "지난주 대비" 같은 상대 비교는
            // 여전히 유효할 가능성이 높다. 절대값보다 상대 비교를 먼저 보여준다.
            SelfComparisonSection(reportData, previousDay, recentAverage, recentSampleCount)
            SnoringAnalysisSection()
            SleepAdviceSection(adviceState, onAdviceRetry)
        } else {
            // 🎨 UI/UX 개편: "무료 유저 게이팅" — 예전에는 프리미엄이 아니면 실제 섹션 대신
            // 업그레이드 안내 카드 하나만 보여줬다(어떤 기능인지 짐작할 수 없었다). 이제는
            // 프리미엄과 똑같은 실제 섹션을 그려 블러 처리하고, 그 위에 잠금 오버레이를
            // 얹는다 — 무엇을 잠그는지 미리 보여줘야 업그레이드 설득력이 생긴다.
            Box {
                Column(
                    modifier = Modifier.blur(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SelfComparisonSection(reportData, previousDay, recentAverage, recentSampleCount)
                    SnoringAnalysisSection()
                    SleepAdviceSection(adviceState)
                }
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black.copy(alpha = 0.45f))
                        .clickable { onUpgradeClicked() },
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_lock),
                            contentDescription = null,
                            tint = onBackground,
                            modifier = Modifier.size(IconSize.Default)
                        )
                        Text(
                            text = stringResource(Res.string.report_premium_lock_hint),
                            style = MaterialTheme.typography.bodyText,
                            fontWeight = FontWeight.Bold,
                            color = onBackground
                        )
                    }
                }
            }
        }
    }
}
