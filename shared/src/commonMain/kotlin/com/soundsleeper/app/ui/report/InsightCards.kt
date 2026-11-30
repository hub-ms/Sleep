package com.soundsleeper.app.ui.report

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
import com.soundsleeper.app.resources.insight_wake_shielded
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
 * 그 직전에 잡힌 원인(소음 dB) 또는 "뚜렷한 원인 없음"을 적는다. 소음 방어 실드가 가려서
 * 깨지 않고 넘어간 소음 횟수를 맨 위에 요약한다.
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
        if (timeline.shieldTotal > 0) {
            Text(
                text = stringResource(Res.string.insight_wake_shielded, timeline.shieldedCount, timeline.shieldTotal),
                style = MaterialTheme.typography.caption,
                color = SleepTheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(SleepTheme.primary.copy(alpha = 0.12f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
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
        timeline.events.forEachIndexed { index, event ->
            val isSelected = event == selectedEvent
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isSelected) SleepTheme.warning.copy(alpha = 0.12f) else Color.Transparent)
                    .then(if (onEventClick != null) Modifier.clickable { onEventClick(event) } else Modifier)
                    .padding(horizontal = 4.dp),
            ) {
                // 세로 타임라인: 점 + 다음 항목까지 잇는 선
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(12.dp)) {
                    Box(
                        Modifier
                            .padding(top = 4.dp)
                            .size(10.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (event.cause == WakeCauseAnalyzer.Cause.NOISE) SleepTheme.warning else SleepTheme.textSecondary)
                    )
                    if (index != timeline.events.lastIndex) {
                        Box(Modifier.width(2.dp).height(28.dp).background(SleepTheme.onBackground.copy(alpha = 0.15f)))
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(
                            Res.string.insight_wake_row_time,
                            event.start.hour.toString().padStart(2, '0'),
                            event.start.minute.toString().padStart(2, '0'),
                            event.durationMinutes,
                        ),
                        style = MaterialTheme.typography.bodyText,
                        color = SleepTheme.onBackground,
                    )
                    Text(
                        text = when (event.cause) {
                            WakeCauseAnalyzer.Cause.NOISE ->
                                stringResource(Res.string.insight_wake_cause_noise, event.noiseDb ?: 0)
                            WakeCauseAnalyzer.Cause.UNKNOWN -> stringResource(Res.string.insight_wake_cause_unknown)
                        },
                        style = MaterialTheme.typography.caption,
                        color = if (event.cause == WakeCauseAnalyzer.Cause.NOISE) SleepTheme.warning else SleepTheme.textSecondary,
                    )
                }
            }
        }
    }
}
