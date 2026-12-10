package com.somniwave.app.ui.report

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.somniwave.app.domain.model.SmartWakeResult
import com.somniwave.app.resources.report_smart_wake_early_lead
import com.somniwave.app.resources.report_smart_wake_early_unit
import com.somniwave.app.resources.report_smart_wake_fallback
import com.somniwave.app.resources.report_smart_wake_on_time
import com.somniwave.app.resources.report_smart_wake_reason_breath
import com.somniwave.app.resources.report_smart_wake_reason_heart
import com.somniwave.app.resources.report_smart_wake_reason_light
import com.somniwave.app.resources.report_smart_wake_reason_movement
import com.somniwave.app.resources.report_smart_wake_reason_stage
import com.somniwave.app.resources.report_smart_wake_title
import com.somniwave.app.ui.component.VerticalTimeline
import com.somniwave.app.ui.component.VerticalTimelineItem
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.fillMaxWidth
import com.somniwave.app.resources.insight_wake_tap_hint
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.somniwave.app.domain.insight.WakeCauseAnalyzer
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.insight_wake_cause_light
import com.somniwave.app.resources.insight_wake_cause_movement
import com.somniwave.app.resources.insight_wake_cause_natural
import com.somniwave.app.resources.insight_wake_cause_noise
import com.somniwave.app.resources.insight_wake_summary
import com.somniwave.app.resources.insight_wake_cause_none
import com.somniwave.app.resources.insight_wake_cause_unknown
import com.somniwave.app.resources.insight_wake_title
import com.somniwave.app.resources.insight_wake_row_time
import com.somniwave.app.resources.insight_wake_cause_movement_evidence
import com.somniwave.app.resources.insight_wake_cause_light_evidence
import com.somniwave.app.resources.insight_wake_cause_noise_evidence
import com.somniwave.app.resources.insight_wake_row_time_on_hour
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.title
import com.somniwave.app.ui.theme.caption
import org.jetbrains.compose.resources.stringResource

/**
 * "깨운 원인 타임라인": 잠든 뒤 깬 순간을 시간순 세로 타임라인으로 보여 주고, 각 각성 옆에
 * 그 직전에 잡힌 원인(소음 dB) 또는 "뚜렷한 원인 없음"을 적는다.
 */
@Composable
fun WakeCauseTimelineContent(
    timeline: WakeCauseAnalyzer.Timeline,
    /** 소음 그래프에 표시 중인 깬 순간(강조해서 보여 준다). */
    selectedEvent: WakeCauseAnalyzer.WakeEvent? = null,
    /** 행을 누르면 그 깬 순간을 소음 그래프에 표시한다. null 이면 누를 수 없다(잠금 미리보기 등). */
    onEventClick: ((WakeCauseAnalyzer.WakeEvent) -> Unit)? = null,
) {
    Text(
        text = stringResource(Res.string.insight_wake_title),
        style = MaterialTheme.typography.title,
        color = SleepTheme.textPrimary,
    )
    if (timeline.events.isEmpty()) {
        Text(
            text = stringResource(Res.string.insight_wake_cause_none),
            style = MaterialTheme.typography.caption,
            color = SleepTheme.textSecondary,
        )
        return
    }
    Text(
        text = stringResource(Res.string.insight_wake_summary, timeline.events.size, timeline.explainedCount),
        style = MaterialTheme.typography.body,
        color = SleepTheme.textPrimary,
    )
    if (onEventClick != null) {
        Text(
            text = stringResource(Res.string.insight_wake_tap_hint),
            style = MaterialTheme.typography.caption,
            color = SleepTheme.textSecondary,
        )
    }
    VerticalTimeline(
        items = timeline.events.map { event ->
            VerticalTimelineItem(
                label = if (event.start.minute == 0) {
                    stringResource(Res.string.insight_wake_row_time_on_hour, event.start.hour, event.durationMinutes)
                } else {
                    stringResource(Res.string.insight_wake_row_time, event.start.hour, event.start.minute, event.durationMinutes)
                },
                // 근거 수치(횟수·최고 dB·평소 대비 배수)가 있으면 문장에 함께 보여 준다.
                title = when (event.cause) {
                    WakeCauseAnalyzer.Cause.NOISE -> {
                        val count = event.noiseSpikeCount
                        if (count != null && count >= 2) {
                            stringResource(Res.string.insight_wake_cause_noise_evidence, count, event.noiseDb ?: 0)
                        } else {
                            stringResource(Res.string.insight_wake_cause_noise, event.noiseDb ?: 0)
                        }
                    }
                    WakeCauseAnalyzer.Cause.LIGHT -> event.changeRatio
                        ?.let { stringResource(Res.string.insight_wake_cause_light_evidence, it) }
                        ?: stringResource(Res.string.insight_wake_cause_light)
                    WakeCauseAnalyzer.Cause.MOVEMENT -> event.changeRatio
                        ?.let { stringResource(Res.string.insight_wake_cause_movement_evidence, it) }
                        ?: stringResource(Res.string.insight_wake_cause_movement)
                    WakeCauseAnalyzer.Cause.NATURAL -> stringResource(Res.string.insight_wake_cause_natural)
                    WakeCauseAnalyzer.Cause.UNKNOWN -> stringResource(Res.string.insight_wake_cause_unknown)
                },
                accent = when (event.cause) {
                    // 환경 원인(소음·빛)은 바꿀 수 있는 것이라 경고색, 몸의 원인은 보조색.
                    WakeCauseAnalyzer.Cause.NOISE, WakeCauseAnalyzer.Cause.LIGHT -> SleepTheme.warning
                    WakeCauseAnalyzer.Cause.MOVEMENT, WakeCauseAnalyzer.Cause.NATURAL -> SleepTheme.secondary
                    WakeCauseAnalyzer.Cause.UNKNOWN -> SleepTheme.textSecondary
                },
                isHighlighted = event == selectedEvent,
                onClick = onEventClick?.let { click -> { click(event) } },
            )
        },
    )
}

/**
 * 스마트 알람 결과 카드(12-08, 체험 1일째 아침에 "작동했다"를 보여 준다).
 * 얕은 잠에서 몇 분 일찍 깨웠는지와 그 근거 신호를 한 장에 보여 준다. 정시에 울렸으면 그 이유를 적는다.
 */
@Composable
fun SmartWakeResultCard(result: SmartWakeResult, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = SleepTheme.surface,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(Res.string.report_smart_wake_title),
                style = MaterialTheme.typography.title,
                color = SleepTheme.textPrimary,
            )
            when {
                result.fallback -> Text(
                    text = stringResource(Res.string.report_smart_wake_fallback),
                    style = MaterialTheme.typography.body,
                    color = SleepTheme.textPrimary,
                )
                result.minutesEarly < 1 -> Text(
                    text = stringResource(Res.string.report_smart_wake_on_time),
                    style = MaterialTheme.typography.body,
                    color = SleepTheme.textPrimary,
                )
                else -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(Res.string.report_smart_wake_early_lead),
                        style = MaterialTheme.typography.body,
                        color = SleepTheme.textPrimary,
                        modifier = Modifier.alignByBaseline(),
                    )
                    Text(
                        text = result.minutesEarly.toString(),
                        style = MaterialTheme.typography.title,
                        color = SleepTheme.primary,
                        modifier = Modifier.alignByBaseline(),
                    )
                    Text(
                        text = stringResource(Res.string.report_smart_wake_early_unit),
                        style = MaterialTheme.typography.body,
                        color = SleepTheme.textPrimary,
                        modifier = Modifier.alignByBaseline(),
                    )
                }
            }
            if (!result.fallback) {
                val reasonLabels = result.reasons.mapNotNull { reason ->
                    when (reason) {
                        SmartWakeResult.REASON_MOVEMENT -> Res.string.report_smart_wake_reason_movement
                        SmartWakeResult.REASON_HEART -> Res.string.report_smart_wake_reason_heart
                        SmartWakeResult.REASON_BREATH -> Res.string.report_smart_wake_reason_breath
                        SmartWakeResult.REASON_LIGHT -> Res.string.report_smart_wake_reason_light
                        else -> null
                    }
                }.map { stringResource(it) }
                Text(
                    text = if (reasonLabels.isEmpty()) stringResource(Res.string.report_smart_wake_reason_stage)
                    else reasonLabels.joinToString(" · "),
                    style = MaterialTheme.typography.caption,
                    color = SleepTheme.textSecondary,
                )
            }
        }
    }
}
