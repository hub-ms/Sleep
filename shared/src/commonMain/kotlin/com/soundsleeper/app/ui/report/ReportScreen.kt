package com.soundsleeper.app.ui.report

import com.soundsleeper.app.resources.report_concern_format
import com.soundsleeper.app.resources.report_concern_tired_value
import com.soundsleeper.app.resources.report_concern_tired
import com.soundsleeper.app.resources.report_concern_noise_value
import com.soundsleeper.app.resources.report_concern_noise
import com.soundsleeper.app.resources.report_concern_waking_value
import com.soundsleeper.app.resources.report_concern_waking
import com.soundsleeper.app.resources.report_concern_latency_value
import com.soundsleeper.app.resources.report_concern_latency
import androidx.compose.runtime.mutableIntStateOf
import com.soundsleeper.app.util.NoiseAwakeningCorrelator
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import com.soundsleeper.app.resources.report_month_summary_caption
import com.soundsleeper.app.ui.component.PremiumLockOverlay
import androidx.compose.runtime.produceState
import com.soundsleeper.app.domain.insight.WakeCauseAnalyzer
import com.soundsleeper.app.util.SleepStatusSummarizer
import com.soundsleeper.app.resources.report_status_point_latency
import com.soundsleeper.app.resources.report_status_point_rarely_woke
import com.soundsleeper.app.resources.report_status_point_high_efficiency
import com.soundsleeper.app.resources.report_status_point_good_deep
import com.soundsleeper.app.resources.report_status_point_enough_sleep
import com.soundsleeper.app.resources.report_status_point_quick_onset
import com.soundsleeper.app.resources.report_status_point_waking
import com.soundsleeper.app.resources.report_status_point_deep
import com.soundsleeper.app.resources.report_status_point_noise
import com.soundsleeper.app.resources.report_status_point_short
import com.soundsleeper.app.resources.report_status_point_efficiency
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.style.TextDecoration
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import com.soundsleeper.app.resources.ic_caret_left
import com.soundsleeper.app.resources.ic_caret_right
import com.soundsleeper.app.resources.report_metric_avg_format
import androidx.compose.animation.AnimatedVisibility
import com.soundsleeper.app.resources.ic_delete
import com.soundsleeper.app.resources.report_ai_advice_loading
import com.soundsleeper.app.resources.report_ai_advice_title
import com.soundsleeper.app.resources.report_ai_advice_disclaimer
import com.soundsleeper.app.resources.report_medical_disclaimer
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
import com.soundsleeper.app.resources.report_no_record
import com.soundsleeper.app.resources.report_premium_lock_insight_title
import com.soundsleeper.app.resources.report_premium_lock_insight_description
import com.soundsleeper.app.resources.report_preparing_description
import com.soundsleeper.app.resources.report_preparing_title
import com.soundsleeper.app.resources.report_score_band_excellent
import com.soundsleeper.app.resources.report_score_band_fair
import com.soundsleeper.app.resources.report_score_band_good
import com.soundsleeper.app.resources.report_score_band_poor
import com.soundsleeper.app.resources.report_section_noise
import com.soundsleeper.app.resources.report_section_sleep_stages
import com.soundsleeper.app.resources.report_recommendation_feedback_better
import com.soundsleeper.app.resources.report_recommendation_feedback_worse
import com.soundsleeper.app.util.RecommendationFeedback
import com.soundsleeper.app.resources.report_session_unavailable_description
import com.soundsleeper.app.resources.report_session_unavailable_title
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
import kotlinx.datetime.number
import org.jetbrains.compose.resources.stringResource
import kotlin.String

/** 그래프 범례 한 항목(라벨과 색). */
data class LegendItem(
    val label: String,
    val color: Color,
    val duration: Long,
    val percent: Int,
    /** 수면 단계 범례일 때 그 단계(타임라인 탭 → 도넛 조각 바운스에 쓴다). */
    val stage: SleepStageType? = null,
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

/** 비교 요약의 지표 한 줄(지표 종류, 값 텍스트, 이전보다 늘었는지). */
data class ComparisonItem(
    val metric: ReportMetric,
    val value: Int? = null,
    val valueText: AnnotatedString,
    val isIncrease: Boolean? = null,
)

// 🎨 UI/UX 개편: "1시간 30분" 처럼 긴 잠들기까지 걸린 시간 라벨이 막대 사이에서
// 잘리지 않도록 막대 폭을 줄여 막대 사이 여백을 늘린다.
val BAR_WIDTH = 12.dp
val X_AXIS_PADDING = 16.dp
val Y_AXIS_PADDING = 16.dp
val LABEL_WIDTH = 96.dp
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


/** 주간 그래프의 막대 하나가 가져야 할 값. */
interface ChartDataEntity {
    val date: LocalDate
    val labelText: String
}

/** 주간 그래프의 하루치 막대. */
data class ChartWeekDay(
    val isoDayNumber: Int,
    override val date: LocalDate,
    override val labelText: String
) : ChartDataEntity

/** 수면 시간 숫자/단위/라벨에 쓰는 글자 스타일 세 가지. */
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
    // 🐛 버그 수정: 프리미엄 여부가 확정되기 전에 한 번만 불러 "조언은 프리미엄 회원에게 제공됩니다"로
    // 굳어 버렸다. 프리미엄으로 확정되면 다시 요청한다.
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
    // "밤사이 깬 순간"에서 고른 순간. 다른 밤으로 바뀌면 지운다. 같은 순간을 다시 누르면 해제.
    var selectedWakeEvent by remember(reportState.reportData?.sessionId) {
        mutableStateOf<WakeCauseAnalyzer.WakeEvent?>(null)
    }
    val wakeHighlightFraction = remember(selectedWakeEvent, reportState.reportData) {
        val data = reportState.reportData
        val event = selectedWakeEvent
        if (data == null || event == null) null else NoiseAwakeningCorrelator.sessionFraction(data, event.start)
    }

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
    // 이번 달 탭 요약: 이번 달 평균을 지난달과 비교한다(예시 리포트는 데모 월 데이터).
    val monthData = reportState.previewDemo?.monthData?.takeIf { reportState.isPreview } ?: reportState.monthlyChartData
    val prevMonthData = reportState.previewDemo?.prevMonthData?.takeIf { reportState.isPreview } ?: reportState.prevMonthlyChartData
    val monthAvgDurationMillis = ((monthData?.averageSleepMinutes ?: 0).toLong()) * 60 * 1000
    val prevMonthAvgDurationMillis = ((prevMonthData?.averageSleepMinutes ?: 0).toLong()) * 60 * 1000
    val monthAvgScore = monthData?.averageScore ?: 0
    val prevMonthAvgScore = prevMonthData?.averageScore ?: 0
    val monthAvgLatencyMillis = ((monthData?.averageLatencyMinutes ?: 0.0) * 60000).toLong()
    val prevMonthAvgLatencyMillis = ((prevMonthData?.averageLatencyMinutes ?: 0.0) * 60000).toLong()
    val monthlyItems = listOf(
        ComparisonItem(
            metric = ReportMetric.SLEEP_DURATION,
            valueText = formatSleepDurationFromMillis(monthAvgDurationMillis, hourUnit, minuteUnit)
                .toAnnotatedString(baseSectionStyle, baseBodyStyle, unitLabels),
            isIncrease = monthAvgDurationMillis > prevMonthAvgDurationMillis
        ),
        ComparisonItem(
            metric = ReportMetric.SLEEP_SCORE,
            valueText = "${monthAvgScore}$pointUnit".toAnnotatedString(baseSectionStyle, baseBodyStyle, unitLabels),
            isIncrease = monthAvgScore > prevMonthAvgScore
        ),
        ComparisonItem(
            metric = ReportMetric.SLEEP_LATENCY,
            valueText = formatSleepDurationFromMillis(monthAvgLatencyMillis, hourUnit, minuteUnit)
                .toAnnotatedString(baseSectionStyle, baseBodyStyle, unitLabels),
            isIncrease = monthAvgLatencyMillis > prevMonthAvgLatencyMillis
        ),
    )
    val textMeasurer = rememberTextMeasurer()
    val showPreviewOverlay = !reportState.hasAnySession && !reportState.isAwaitingSession
    // 안내 문구(예시 리포트/준비 중/세션 없음)는 본문 위에 겹치지 않고 본문 **아래**에 따로 놓는다.
    // 예전에는 본문 위 하단에 떠 있어서 마지막 문구(의료 면책)를 가렸다.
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
                onSelectItem = {
                    rangeItem = it
                },
                onToggleCalendar = { onToggleCalendarExpanded(!reportState.isCalendarExpanded) },
            )
            // 🎨 UI/UX 개편: "탭/달력 항상 표시" — 예전에는 TODAY 탭에서만 달력이 보여서
            // 이번주 탭으로 넘어가면 날짜를 고를 방법이 사라졌다. 두 탭 모두에서 보여준다.
            Box {
            Calendar(
                reportState = reportState,
                selectedDate = reportState.date,
                onDateSelected = { date ->
                    onDateSelected(date)
                },
                onPrevClicked = { onPrevClicked(it) },
                onNextClicked = { onNextClicked(it) },
            )
            }
            // 🎨 UI/UX 개편: "달력 펼침/접힘에 따라 아래 콘텐츠를 통째로 바꾼다" — 전에는
            // 펼쳤을 때 범례·월간요약·비교카드가 기존 일/주간 리포트 카드 위에 덧붙기만
            // 했다. 이제 펼치면(월간 뷰) 그 달 단위 요약만, 접으면(주간 뷰) 기존 일/주간
            // 리포트를 보여주는 식으로 완전히 바뀐다 — 펼친 상태는 "이번 달 전체가 지난달
            // 대비 어땠는지"에 집중하고, 날짜별 디테일은 접은 상태에서 본다.
            if (reportState.isCalendarExpanded) {
                // 월간 요약·장기 추세·비교 카드가 화면 높이를 넘을 수 있어 스크롤로 감싼다.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ScoreLegend(modifier = Modifier.fillMaxWidth())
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
                                // 이번 주·이번 달: 예전 점수 막대그래프 자리에 꺾은선 점수 추세를 두고,
                                // 프리미엄이면 그 아래에 지난 기간 대비 상세 분석을 붙인다(무료는 그래프만).
                                val periodDemo = reportState.previewDemo.takeIf { reportState.isPreview }
                                val period = if (rangeItem == ReportRangeTab.MONTH) InsightPeriod.MONTH else InsightPeriod.WEEK
                                val scoreTrend: @Composable () -> Unit = {
                                    PeriodInsightSection(
                                        period = period,
                                        selectedDate = reportState.date,
                                        weekStartDate = weekStartDate,
                                        weekData = reportState.weeklyChartData,
                                        prevWeekData = periodDemo?.prevWeekData ?: reportState.prevWeeklyChartData,
                                        monthData = periodDemo?.monthData ?: reportState.monthlyChartData,
                                        prevMonthData = periodDemo?.prevMonthData ?: reportState.prevMonthlyChartData,
                                        isUserPremium = isUserPremium && !isGuest,
                                    )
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
                                    )
                                } else {
                                    MonthlyReportCard(
                                        items = monthlyItems,
                                        reportState = reportState,
                                        monthData = periodDemo?.monthData ?: reportState.monthlyChartData,
                                        labelStyle = labelStyle,
                                        textMeasurer = textMeasurer,
                                        scoreTrend = scoreTrend,
                                    )
                                }
                                // 프리미엄: 그래프 세 개를 문장으로 풀어 주는 별도 카드.
                                // 무료(비회원 포함): 같은 자리에 흐린 예시 + 잠금 카드, 누르면 페이월.
                                if (isUserPremium && !isGuest) {
                                    PeriodInterpretationCard(
                                        period = period,
                                        selectedDate = reportState.date,
                                        weekStartDate = weekStartDate,
                                        current = if (period == InsightPeriod.WEEK) reportState.weeklyChartData
                                        else periodDemo?.monthData ?: reportState.monthlyChartData,
                                        previous = if (period == InsightPeriod.WEEK) periodDemo?.prevWeekData ?: reportState.prevWeeklyChartData
                                        else periodDemo?.prevMonthData ?: reportState.prevMonthlyChartData,
                                        goalMinutes = reportState.sleepGoalMinutes,
                                    )
                                } else {
                                    PeriodPremiumLockCard(period = period, onUnlockClick = onUpgradeClicked)
                                }
                                }
                            }
                        }

                    }

                    // AI 조언/깬 원인 분석은 하루치 분석이라 "오늘" 탭에서만 의미가 있다.
                    // 예시 리포트에서는 데모 밤을 실제 분석기로 돌린 결과(previewDemo)를 쓴다 — 화면
                    // 전체에 "예시 데이터" 안내가 깔려 있어 내 기록으로 오해할 일은 없다. 조언은 기기
                    // 규칙 문구라 서버(LLM)를 부르지 않는다.
                    if (rangeItem == ReportRangeTab.TODAY) {
                        val todayDemo = reportState.previewDemo.takeIf { reportState.isPreview }
                        // 판정을 문구로 바꾸는 일은 리소스 조회(suspend)라 화면에서 한다.
                        val demoAdviceText by produceState<String?>(null, todayDemo) {
                            value = todayDemo?.adviceFindings
                                ?.map { it.localizedFallbackText() }
                                ?.joinToString(separator = "\n\n")
                        }
                        PremiumReportSections(
                            reportData = reportState.reportData ?: DemoReportFactory.createPreviewData(1L, reportState.date),
                            previousDay = reportState.prevDayReportData,
                            recentAverage = reportState.recentAverage,
                            adviceState = when {
                                todayDemo == null -> reportState.sleepAdvice
                                demoAdviceText == null -> ReportContract.SleepAdviceUiState.Loading
                                else -> ReportContract.SleepAdviceUiState.Ready(demoAdviceText.orEmpty())
                            },
                            isUserPremium = isUserPremium,
                            isGuest = false,
                            onUpgradeClicked = onUpgradeClicked,
                            wakeTimeline = todayDemo?.wakeTimeline ?: reportState.wakeTimeline,
                            selectedWakeEvent = selectedWakeEvent,
                            onWakeEventClick = { event ->
                                selectedWakeEvent = if (selectedWakeEvent == event) null else event
                            },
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
                                painter = painterResource(Res.drawable.ic_delete),
                                contentDescription = stringResource(Res.string.report_delete_report),
                                tint = SleepTheme.warning.copy(alpha = 0.6f)
                            )
                        }
                    }

                }

            }
        }
    }
        // 세 안내 모두 본문 아래 자기 자리를 갖는다 — 스크롤 본문의 어떤 글자도 가리지 않는다.
        when {
            reportState.isAwaitingSession -> PreviewNoticeBar(
                title = stringResource(Res.string.report_preparing_title),
                description = stringResource(Res.string.report_preparing_description),
            )
            // 열려던 세션이 끝내 없었던 경우. 데모 데이터를 자기 기록으로 오해하지 않도록
            // 왜 비어 있는지를 먼저 알린다.
            reportState.sessionUnavailable -> PreviewNoticeBar(
                title = stringResource(Res.string.report_session_unavailable_title),
                description = stringResource(Res.string.report_session_unavailable_description),
            )
            showPreviewOverlay -> PreviewNoticeBar(
                title = stringResource(Res.string.report_demo_title),
                description = stringResource(Res.string.report_demo_description),
            )
        }
        // 의료기기 아님 고지(Play 건강 앱 정책). 예전엔 스크롤 맨 끝에 있어 끝까지 내려야 보였다.
        // 이제 안내 바 바로 아래(안내 바가 없으면 탭바 바로 위)에 고정해 스크롤 없이 늘 보인다.
        Text(
            text = stringResource(Res.string.report_medical_disclaimer),
            style = MaterialTheme.typography.caption,
            color = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 8.dp),
        )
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
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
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
/** 이번 주·이번 달 그래프에서 y축 라벨이 차지하는 카드 폭 비율(나머지 80% 가 그래프). */
const val CHART_Y_AXIS_FRACTION = 0.2f

/** y축 라벨 끝과 그래프 시작 사이 간격. */
val CHART_Y_LABEL_GAP = 8.dp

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
            // 🐛 둥근 모서리 자르기와 배경을 animateContentSize 보다 **먼저** 둔다. 순서가 반대면 배경이
            // 애니메이션 중인 바깥 크기가 아니라 목표 크기로 그려져서, 달을 옮길 때 줄어드는 동안엔 아래로
            // 검은 바탕이 비치고 늘어나는 동안엔 모서리가 사각형으로 잘려 보였다.
            .clip(RoundedCornerShape(16.dp))
            // 🎨 UI/UX 개편: 달력도 아래 리포트 카드(DailyReportCard)와 같은 배경색을 쓴다 —
            // 전엔 primary 그라디언트라 화면에서 혼자 튀었다.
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
            // 이전/다음 이동은 제목 양옆의 꺾쇠 버튼으로 한다(좌우 스와이프는 없앴다).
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
                        tint = onBackground.copy(alpha = if (hasSessionInPrev) 1f else 0.3f),
                        modifier = Modifier.size(IconSize.Default)
                    )
                }
                Text(
                    text = calendarTitleText,
                    style = MaterialTheme.typography.bodyText,
                    fontWeight = FontWeight.Bold,
                    color = onBackground
                )
                IconButton(
                    enabled = hasSessionInNext,
                    onClick = { onNextClicked(unit) },
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_caret_right),
                        contentDescription = nextDescription,
                        tint = onBackground.copy(alpha = if (hasSessionInNext) 1f else 0.3f),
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
                        val isCurrentMonth = date.month == selectedDate.month
                        MonthCalendarDayCell(
                            modifier = Modifier
                                .height(44.dp)
                                .weight(1f),
                            date = date,
                            isSelected = date == selectedDate,
                            hasData = hasValidData,
                            isCurrentMonth = isCurrentMonth,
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

/**
 * 리포트 상단 헤더: 왼쪽 위 날짜, 그 아래 오늘/이번 주/이번 달 탭.
 *
 * 예전에는 날짜와 탭이 한 줄에 있어서 탭이 날짜 오른쪽의 남는 폭만 받았다. 좁은 폰이나
 * 큰 글꼴에서 "이번 주" 같은 글자가 줄바꿈되거나 잘렸다. 탭을 날짜 아래로 내려 전체 폭을 쓰게 한다.
 * 캘린더를 접고 펼칠 때 헤더가 튀지 않도록 날짜 줄 높이는 고정한다(탭 줄은 원래 고정 높이다).
 */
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
        // 날짜(왼쪽) + 달력 펼침/접힘 아이콘(오른쪽 끝)을 한 줄에 둔다.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(REPORT_HEADER_DATE_ROW_HEIGHT),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formatDate(reportState.date),
                style = MaterialTheme.typography.bodyText,
                fontWeight = FontWeight.Bold,
                color = onBackground,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onToggleCalendar) {
                Icon(
                    painter = painterResource(Res.drawable.ic_calendar),
                    contentDescription = stringResource(
                        if (isExpanded) Res.string.report_calendar_collapse else Res.string.report_calendar_expand
                    ),
                    tint = if (isExpanded) primary else onBackground,
                    modifier = Modifier.size(IconSize.Default)
                )
            }
        }
        // 달력을 펼친(월간) 동안에는 오늘/이번 주/이번 달 탭을 숨긴다.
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

/** 리포트 헤더 날짜 줄 높이. */
private val REPORT_HEADER_DATE_ROW_HEIGHT = 32.dp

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
    /** 소음 그래프에 강조할 시각(측정 구간 내 0~1). 바뀌면 그래프가 보이게 스크롤한다. */
    noiseHighlightFraction: Float? = null,
) {
    val noiseChartRequester = remember { BringIntoViewRequester() }
    LaunchedEffect(noiseHighlightFraction) {
        if (noiseHighlightFraction != null) noiseChartRequester.bringIntoView()
    }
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
                // 점수 바로 아래 — 모든 사용자에게 보여 주는 규칙 기반 "오늘의 수면 상태".
                SleepStatusSummaryRow(reportData, score = score, goalMinutes = reportState.sleepGoalMinutes)
                // 온보딩에서 고른 고민과 오늘 밤 값을 잇는다(설문을 건너뛰었으면 보이지 않음).
                SurveyConcernLine(reportData = reportData, concerns = reportState.surveyConcerns)
            }
        }

        // 카드2 — 수면 단계 + 소음.
        var bouncingStage by remember(reportState.reportData?.sessionId) { mutableStateOf<SleepStageType?>(null) }
        var bounceKey by remember { mutableIntStateOf(0) }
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
                        centerMillis = sleepDurationMillis,
                        bouncingStage = bouncingStage,
                        bounceKey = bounceKey,
                    )
                    ChartLegend(
                        modifier = Modifier.weight(1f),
                        items = stageBreakdown,
                    )
                }
                SleepTimeLineChart(
                    modifier = Modifier.fillMaxWidth(),
                    reportState = reportState,
                    stageTypes = stageTypes,
                    targetDate = targetDate,
                    // 타임라인에서 단계를 누르면 도넛의 같은 단계 조각이 통통 튄다(누를 때마다 다시).
                    onStageTap = { stage ->
                        bouncingStage = stage
                        bounceKey++
                    },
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewRequester(noiseChartRequester)
                ) {
                    EnvironmentChart(
                        category = EnvironmentCategory.NOISE,
                        values = values,
                        color = EnvironmentCategory.NOISE.toStatus(values).primaryColor,
                        labelStyle = labelStyle,
                        highlightSessionFraction = noiseHighlightFraction,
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
    /** 수면 점수 자리에 들어가는 꺾은선 추세(+프리미엄 상세 분석). */
    scoreTrend: @Composable () -> Unit = {},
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
                SummaryItem(itemMap[ReportMetric.SLEEP_DURATION], isAverage = true)
                SummaryItem(itemMap[ReportMetric.SLEEP_SCORE], isAverage = true)
                SummaryItem(itemMap[ReportMetric.SLEEP_LATENCY], isAverage = true)
            }

            // 순서: 수면시간 → 잠들기까지 → 수면 점수 추세(+프리미엄 비교). 막대 그래프 둘은 날짜 라벨을 각자 단다.
            TimeChart(
                reportState = reportState,
                selectedMetric = ReportMetric.SLEEP_DURATION,
                xLabels = xLabels,
                textMeasurer = textMeasurer,
                labelStyle = labelStyle,
            )
            TimeChart(
                reportState = reportState,
                selectedMetric = ReportMetric.SLEEP_LATENCY,
                xLabels = xLabels,
                textMeasurer = textMeasurer,
                labelStyle = labelStyle,
            )
            scoreTrend()
        }
    }
}

/**
 * 이번 달 평균을 지난달과 비교해 보여주는 월간 요약 카드.
 * 이번 주 카드와 같은 순서(수면시간 → 잠들기까지 → 점수 추세)로 한 달치 막대를 그린다.
 * 날짜 라벨은 31개를 다 쓰면 겹쳐서 1·8·15·22·29일에만 단다.
 */
@Composable
fun MonthlyReportCard(
    items: List<ComparisonItem>,
    reportState: ReportContract.State? = null,
    monthData: ReportContract.ReportData? = null,
    labelStyle: TextStyle? = null,
    textMeasurer: TextMeasurer? = null,
    scoreTrend: @Composable () -> Unit = {},
) {
    val itemMap = items.associateBy { it.metric }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .background(color = SleepTheme.surface, shape = RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(Res.string.report_month_summary_caption),
                style = MaterialTheme.typography.caption,
                color = SleepTheme.textSecondary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                SummaryItem(itemMap[ReportMetric.SLEEP_DURATION], isAverage = true)
                SummaryItem(itemMap[ReportMetric.SLEEP_SCORE], isAverage = true)
                SummaryItem(itemMap[ReportMetric.SLEEP_LATENCY], isAverage = true)
            }
            if (reportState != null && labelStyle != null && textMeasurer != null) {
                val monthLabels = remember(reportState.date) { buildMonthLabels(reportState.date) }
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    TimeChart(
                        reportState = reportState,
                        selectedMetric = ReportMetric.SLEEP_DURATION,
                        xLabels = monthLabels,
                        textMeasurer = textMeasurer,
                        labelStyle = labelStyle,
                        chartData = monthData,
                    )
                    TimeChart(
                        reportState = reportState,
                        selectedMetric = ReportMetric.SLEEP_LATENCY,
                        xLabels = monthLabels,
                        textMeasurer = textMeasurer,
                        labelStyle = labelStyle,
                        chartData = monthData,
                    )
                }
            }
            scoreTrend()
        }
    }
}

/** [date] 가 속한 달의 1일~말일 막대 자리. 라벨은 1·8·15·22·29일에만 단다(나머지는 빈 문자열). */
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
            modifier = Modifier.weight(1f, fill = false),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyHighlight,
                fontWeight = FontWeight.Bold,
                color = onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            unit?.let {
                Text(
                    text = "($it)",
                    style = MaterialTheme.typography.bodyHighlight,
                    color = onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailingContent?.invoke()
    }
}

/** 비교 카드에 쓰이는 지표 하나(값 + 증감 표시)를 그리는 작은 타일. */
@Composable
private fun SummaryItem(item: ComparisonItem?, isAverage: Boolean = false) {
    if (item == null) return
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = if (isAverage) {
                stringResource(Res.string.report_metric_avg_format, stringResource(item.metric.labelRes))
            } else {
                stringResource(item.metric.labelRes)
            },
            style = MaterialTheme.typography.caption,
            color = onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        // 🐛 버그 수정: "1시간 30분" 처럼 긴 값이 SpaceEvenly 형제들 사이에서 잘리지 않도록
        // 한 줄로 고정하고 넘치면 말줄임한다.
        Text(
            text = item.valueText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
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
/** 각성 구간마다 그 직전 소음 스파이크가 있었는지 찾아 원인 표시를 붙인다. */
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

/** 수면 단계 타임라인(히프노그램) 그래프. */
@Composable
fun SleepTimeLineChart(
    modifier: Modifier = Modifier,
    reportState: ReportContract.State,
    stageTypes: List<SleepStageType>,
    targetDate: LocalDate?,
    onStageTap: (SleepStageType) -> Unit = {},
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
                        // 아래 그래프(소음)와 가로 축을 맞추기 위해 사용한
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
                                onStageTap(stage.type)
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

/** 연속된 같은 단계를 하나로 합친 그래프 구간. */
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
    showLabels: Boolean = true,
    /** 그릴 기간의 데이터. 이번 주는 weeklyChartData, 이번 달은 그 달 데이터. */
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
    // 🐛 버그 수정: 막대를 탭해 고르는 로컬 선택 상태였다. 위쪽 "이번주" 탭의 날짜 선택과
    // 분리되어 있어 날짜를 눌러도 이 값(→ 우측 수치)이 바뀌지 않았다. 날짜 선택의 유일한
    // 출처를 reportState.date로 통일한다.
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

/** 요일별 수면 시간/점수를 막대 그래프로 비교해 보여준다. */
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
    val onBackgroundColor = onBackground

    // 🐛 버그 수정: 막대를 탭하면 그 자리에서 선택 날짜가 바뀌고 강조 사각형이 그려지던
    // 인터랙션을 제거한다. 날짜 선택은 이제 위쪽 "이번주" 탭(날짜 선택기)에서만 일어나고,
    // 여기서는 그 결과(selectedDate)를 그대로 강조해 보여주기만 한다.
    // 카드 폭의 20% 는 y축 라벨, 80% 는 그래프. 예전에는 라벨 칸이 96dp 고정에 캔버스도 90% 폭이라
    // 화면 폭에 따라 그래프가 좁아지고, 아래 점수 추세 그래프와 시작선이 맞지 않았다.
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (showLabels) 100.dp + X_AXIS_PADDING else 100.dp)
    ) {
        val chartHeight = if (showLabels) size.height - X_AXIS_PADDING.toPx() else size.height
        val stepY = chartHeight / (yLabels.size - 1).coerceAtLeast(1)

        val axisEndX = size.width * CHART_Y_AXIS_FRACTION
        // 막대마다 같은 칸을 주고 칸 가운데에 그린다. 첫·마지막 막대가 그래프 영역 밖으로 나가지 않는다.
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
                color = onBackgroundColor.copy(alpha = 0.15f),
                start = Offset(axisEndX, y),
                end = Offset(size.width, y),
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

            if (showLabels && entity.labelText.isNotEmpty()) {
                val labelMeasured = textMeasurer.measure(entity.labelText,labelStyle)
                drawText(
                    labelMeasured,
                    topLeft = Offset(
                        x = x - labelMeasured.size.width / 2f,
                        chartHeight + 4.dp.toPx()
                    )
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
                    totalBedTimeY += bedTimeY
                    bedTimeCount++
                    totalWakeTimeY += wakeTimeY
                    wakeTimeCount++
                }

                // 점수·잠들기까지처럼 값이 하나뿐인 지표는 바닥에서 올라오는 막대로 그린다.
                val valueY = getY(chartHeight, entity.date, null)
                if (valueY != null) {
                    drawRoundRect(
                        color = primaryColor,
                        topLeft = Offset(x - barWidthPx / 2f, valueY),
                        size = Size(barWidthPx, (chartHeight - valueY).coerceAtLeast(1f)),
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
                start = Offset(axisEndX, finalAverageBedY),
                end = Offset(size.width, finalAverageBedY),
                strokeWidth = 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            )
            drawLine(
                color = secondaryColor,
                start = Offset(axisEndX, finalAverageWakeY),
                end = Offset(size.width, finalAverageWakeY),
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
 * AI 수면 개선 조언.
 *
 * 지금은 규칙 엔진 결과를 그대로 보여준다. 백엔드 LLM 연동(문장 다듬기)이 붙으면 그 결과로
 * 교체하되, 호출이 실패하면 지금과 같은 이 문구로 되돌아온다. 조언 영역이 통째로 사라지는
 * 일은 없어야 한다.
 */
/** 조언 카드 아래 웰니스 참고 정보 고지. 문자열은 있었지만 화면 어디에도 그려지지 않았다. */
@Composable
private fun AdviceDisclaimer() {
    Text(
        text = stringResource(Res.string.report_ai_advice_disclaimer),
        style = MaterialTheme.typography.caption,
        color = onBackground.copy(alpha = 0.5f),
        modifier = Modifier.padding(top = 4.dp),
    )
}

/** 수면 개선 조언 섹션. [ReportViewModel.loadSleepAdvice]가 갱신하는 Idle/Loading/Ready 상태를 각각 다르게 그린다. */
@Composable
private fun SleepAdviceSection(
    adviceState: ReportContract.SleepAdviceUiState,
) {
    ReportInfoCard(title = stringResource(Res.string.report_ai_advice_title)) {
        when (adviceState) {
            is ReportContract.SleepAdviceUiState.Ready -> {
                Text(
                    text = adviceState.text,
                    style = MaterialTheme.typography.bodyText,
                    color = onBackground,
                )
                AdviceDisclaimer()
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
                    text = "맞춤 조언은 프리미엄 회원에게 보여 드려요.",
                    style = MaterialTheme.typography.bodyText,
                    color = onBackground.copy(alpha = 0.5f)
                )
            }
        }
    }
}

/**
 * 어제 판정에서 추천한 트랙을 오늘 밤 실제로 들었다면, 그게 도움이 됐는지 짚어주는 한 줄.
 *
 * 다른 사용자 평점이 아니라 "내 추천이 내게 어땠는가"라는 1인용 피드백 루프라 범용 수면
 * 코치 앱의 조언과 다르다 — AI 조언 바로 아래에 붙여, 조언이 앱 자체 기능(추천 음악)과
 * 실제로 연결되어 있다는 걸 보여준다. 추천을 따르지 않았거나 비교할 평균이 없으면 null.
 */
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
        color = onBackground,
        modifier = Modifier.padding(horizontal = 8.dp),
    )
}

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
    recentAverage: ReportContract.ReportData? = null,
    adviceState: ReportContract.SleepAdviceUiState,
    isUserPremium: Boolean,
    isGuest: Boolean = true,
    onUpgradeClicked: () -> Unit,
    wakeTimeline: WakeCauseAnalyzer.Timeline? = null,
    /** 소음 그래프에 표시 중인 깬 순간. */
    selectedWakeEvent: WakeCauseAnalyzer.WakeEvent? = null,
    onWakeEventClick: (WakeCauseAnalyzer.WakeEvent) -> Unit = {},
) {
    if (reportData == null) return

    // 게스트는 프리미엄 섹션 자체를 숨긴다.
    if (isGuest) return

    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (isUserPremium) {
            wakeTimeline?.let {
                WakeCauseTimelineCard(
                    timeline = it,
                    selectedEvent = selectedWakeEvent,
                    onEventClick = onWakeEventClick,
                )
            }
            SleepAdviceSection(adviceState)
            RecommendationFeedbackCaption(reportData, previousDay, recentAverage)
        } else {
            // 무엇이 잠겨 있는지 제목으로 먼저 알려 준다(예전엔 "탭하여 더 많은 기능을 이용하기"뿐이었다).
            PremiumLockOverlay(
                isLocked = true,
                title = stringResource(Res.string.report_premium_lock_insight_title),
                description = stringResource(Res.string.report_premium_lock_insight_description),
                onUnlockClick = onUpgradeClicked,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    wakeTimeline?.let { WakeCauseTimelineCard(it) }
                    SleepAdviceSection(adviceState)
                    RecommendationFeedbackCaption(reportData, previousDay, recentAverage)
                }
            }
        }
    }
}

/**
 * 점수 아래 "오늘의 수면 상태": 점수 구간 총평 한 줄 + 눈에 띄는 상태 태그 최대 2개.
 * 무료 사용자에게도 주는 제한된 규칙 기반 요약이다(깊은 분석·실천 조언은 프리미엄 AI 카드).
 */
@Composable
private fun SleepStatusSummaryRow(
    reportData: ReportContract.ReportData,
    score: Int = reportData.sleepScore,
    goalMinutes: Int = 450,
) {
    // 게이지에 보이는 점수와 같은 값으로 요약해야 "좋은 수면이었어요" 아래에 나쁜 태그만 붙는 모순이 없다.
    // "충분히 잤어요"는 설문에서 고른 목표 수면 시간을 기준으로 한다.
    val summary = remember(reportData, score, goalMinutes) { SleepStatusSummarizer.summarize(reportData, score, goalMinutes) }
    if (summary.points.isNotEmpty()) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            summary.points.forEach { point ->
                // 잘된 점은 primary, 아쉬운 점은 warning 으로 칠한다.
                val tint = if (point.isPositive) SleepTheme.primary else SleepTheme.warning
                Text(
                    text = stringResource(
                        when (point) {
                            SleepStatusSummarizer.Point.LONG_LATENCY -> Res.string.report_status_point_latency
                            SleepStatusSummarizer.Point.FREQUENT_WAKING -> Res.string.report_status_point_waking
                            SleepStatusSummarizer.Point.LOW_DEEP_SLEEP -> Res.string.report_status_point_deep
                            SleepStatusSummarizer.Point.NOISY -> Res.string.report_status_point_noise
                            SleepStatusSummarizer.Point.SHORT_SLEEP -> Res.string.report_status_point_short
                            SleepStatusSummarizer.Point.LOW_EFFICIENCY -> Res.string.report_status_point_efficiency
                            SleepStatusSummarizer.Point.QUICK_SLEEP_ONSET -> Res.string.report_status_point_quick_onset
                            SleepStatusSummarizer.Point.ENOUGH_SLEEP -> Res.string.report_status_point_enough_sleep
                            SleepStatusSummarizer.Point.GOOD_DEEP_SLEEP -> Res.string.report_status_point_good_deep
                            SleepStatusSummarizer.Point.HIGH_EFFICIENCY -> Res.string.report_status_point_high_efficiency
                            SleepStatusSummarizer.Point.RARELY_WOKE -> Res.string.report_status_point_rarely_woke
                        }
                    ),
                    style = MaterialTheme.typography.caption,
                    color = tint,
                    modifier = Modifier
                        .background(tint.copy(alpha = 0.12f), RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

/**
 * "내가 고른 고민: 잠들기 어려움 · 오늘 잠들기까지 23분" 한 줄.
 * 온보딩 설문 답이 리포트에서 쓰이지 않는다는 피드백에 따라, 첫 번째 고민과 그에 맞는 오늘 지표를 보여 준다.
 */
@Composable
private fun SurveyConcernLine(reportData: ReportContract.ReportData?, concerns: List<String>) {
    val data = reportData ?: return
    val concern = concerns.firstOrNull() ?: return
    val (label, value) = when (concern) {
        "sleep_latency" -> Res.string.report_concern_latency to
            stringResource(Res.string.report_concern_latency_value, data.sleepLatencyMinutes.toInt())
        "frequent_waking" -> Res.string.report_concern_waking to
            stringResource(Res.string.report_concern_waking_value, data.wakeCount)
        "noise_sensitive" -> Res.string.report_concern_noise to
            stringResource(Res.string.report_concern_noise_value, data.avgNoise.toInt())
        "tired_on_waking" -> Res.string.report_concern_tired to
            stringResource(Res.string.report_concern_tired_value, (data.sleepMinutes / 60).toInt(), (data.sleepMinutes % 60).toInt())
        else -> return
    }
    Text(
        text = stringResource(Res.string.report_concern_format, stringResource(label), value),
        style = MaterialTheme.typography.caption,
        color = SleepTheme.textSecondary,
        textAlign = TextAlign.Center,
    )
}
