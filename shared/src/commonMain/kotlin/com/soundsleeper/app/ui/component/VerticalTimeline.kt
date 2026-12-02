package com.soundsleeper.app.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.soundsleeper.app.ui.theme.SleepTheme
import com.soundsleeper.app.ui.theme.bodyText
import com.soundsleeper.app.ui.theme.caption

/** 세로 타임라인의 한 단계. */
data class VerticalTimelineItem(
    /** 위쪽 작은 글씨(시각·날짜). */
    val label: String,
    /** 굵은 본문(무슨 일이 있었는지/있을지). */
    val title: String,
    /** 그 아래 설명(원인·금액 등). */
    val description: String? = null,
    /** 점과 설명 글자 색. */
    val accent: Color = Color.Unspecified,
    /** 선택된 단계는 행 배경을 옅게 칠한다. */
    val isHighlighted: Boolean = false,
    val onClick: (() -> Unit)? = null,
)

/**
 * 왼쪽에 위아래로 **하나로 이어진 세로 막대**가 있고, 각 단계의 점이 그 막대 위에 놓인 타임라인.
 *
 * 행 사이에 간격을 두지 않고 각 행이 자기 높이만큼 막대를 그려서, 행 높이가 달라도 막대가 끊기지 않는다.
 * 리포트의 "깨운 원인 타임라인"과 페이월의 구독 일정 안내가 같이 쓴다.
 */
@Composable
fun VerticalTimeline(
    items: List<VerticalTimelineItem>,
    modifier: Modifier = Modifier,
    barColor: Color = SleepTheme.onBackground.copy(alpha = 0.18f),
) {
    Column(modifier = modifier.fillMaxWidth()) {
        items.forEachIndexed { index, item ->
            val accent = if (item.accent == Color.Unspecified) SleepTheme.primary else item.accent
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (item.isHighlighted) accent.copy(alpha = 0.12f) else Color.Transparent)
                    .then(item.onClick?.let { Modifier.clickable(onClick = it) } ?: Modifier)
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(modifier = Modifier.width(DOT_SIZE).fillMaxHeight()) {
                    Canvas(modifier = Modifier.fillMaxHeight().width(DOT_SIZE)) {
                        val x = size.width / 2f
                        val dotCenterY = DOT_TOP.toPx() + DOT_SIZE.toPx() / 2f
                        val barWidth = BAR_WIDTH.toPx()
                        // 첫 행은 점 아래부터, 마지막 행은 점 위까지만 — 사이 행은 위아래 끝까지 그려 막대가 이어진다.
                        val top = if (index == 0) dotCenterY else 0f
                        val bottom = if (index == items.lastIndex) dotCenterY else size.height
                        if (items.size > 1 && bottom > top) {
                            drawLine(
                                color = barColor,
                                start = Offset(x, top),
                                end = Offset(x, bottom),
                                strokeWidth = barWidth,
                                cap = StrokeCap.Butt,
                            )
                        }
                        drawCircle(color = accent, radius = DOT_SIZE.toPx() / 2f, center = Offset(x, dotCenterY))
                    }
                }
                Column(
                    modifier = Modifier.padding(vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.caption,
                        fontWeight = FontWeight.Bold,
                        color = SleepTheme.textSecondary,
                    )
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodyText,
                        color = SleepTheme.onBackground,
                    )
                    item.description?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.caption,
                            color = accent,
                        )
                    }
                }
            }
        }
    }
}

private val DOT_SIZE = 12.dp
private val DOT_TOP = 10.dp
private val BAR_WIDTH = 4.dp

