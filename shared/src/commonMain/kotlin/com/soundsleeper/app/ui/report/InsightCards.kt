package com.soundsleeper.app.ui.report

import com.soundsleeper.app.ui.component.VerticalTimelineItem
import com.soundsleeper.app.ui.component.VerticalTimeline
import com.soundsleeper.app.resources.insight_wake_tap_hint
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.soundsleeper.app.domain.insight.WakeCauseAnalyzer
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.insight_wake_cause_noise
import com.soundsleeper.app.resources.insight_wake_cause_none
import com.soundsleeper.app.resources.insight_wake_cause_unknown
import com.soundsleeper.app.resources.insight_wake_title
import com.soundsleeper.app.resources.insight_wake_row_time
import com.soundsleeper.app.ui.theme.SleepTheme
import com.soundsleeper.app.ui.theme.bodyText
import com.soundsleeper.app.ui.theme.caption
import org.jetbrains.compose.resources.stringResource

@Composable
private fun InsightCardFrame(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SleepTheme.surface, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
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

/**
 * "깨운 원인 타임라인": 잠든 뒤 깬 순간을 시간순 세로 타임라인으로 보여 주고, 각 각성 옆에
 * 그 직전에 잡힌 원인(소음 dB) 또는 "뚜렷한 원인 없음"을 적는다.
 */
@Composable
fun WakeCauseTimelineCard(
    timeline: WakeCauseAnalyzer.Timeline,
    /** 소음 그래프에 표시 중인 깬 순간(강조해서 보여 준다). */
    selectedEvent: WakeCauseAnalyzer.WakeEvent? = null,
    /** 행을 누르면 그 깬 순간을 소음 그래프에 표시한다. null 이면 누를 수 없다(잠금 미리보기 등). */
    onEventClick: ((WakeCauseAnalyzer.WakeEvent) -> Unit)? = null,
) {
    InsightCardFrame(title = stringResource(Res.string.insight_wake_title)) {
        if (timeline.events.isEmpty()) {
            Text(
                text = stringResource(Res.string.insight_wake_cause_none),
                style = MaterialTheme.typography.caption,
                color = SleepTheme.textSecondary,
            )
            return@InsightCardFrame
        }
        if (onEventClick != null) {
            Text(
                text = stringResource(Res.string.insight_wake_tap_hint),
                style = MaterialTheme.typography.caption,
                color = SleepTheme.textSecondary,
            )
        }
        // 하나로 이어진 세로 막대 위에 깬 순간을 점으로 찍는다(페이월 구독 일정과 같은 컴포넌트).
        VerticalTimeline(
            items = timeline.events.map { event ->
                val isNoise = event.cause == WakeCauseAnalyzer.Cause.NOISE
                VerticalTimelineItem(
                    label = stringResource(
                        Res.string.insight_wake_row_time,
                        event.start.hour.toString().padStart(2, '0'),
                        event.start.minute.toString().padStart(2, '0'),
                        event.durationMinutes,
                    ),
                    title = when (event.cause) {
                        WakeCauseAnalyzer.Cause.NOISE ->
                            stringResource(Res.string.insight_wake_cause_noise, event.noiseDb ?: 0)
                        WakeCauseAnalyzer.Cause.UNKNOWN -> stringResource(Res.string.insight_wake_cause_unknown)
                    },
                    accent = if (isNoise) SleepTheme.warning else SleepTheme.textSecondary,
                    isHighlighted = event == selectedEvent,
                    onClick = onEventClick?.let { click -> { click(event) } },
                )
            },
        )
    }
}
