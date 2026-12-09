package com.somniwave.app.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.unit.dp
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.IconSize
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.caption
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.ic_alarm
import androidx.compose.foundation.shape.CircleShape
import org.jetbrains.compose.resources.painterResource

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
    /** 선택된 단계는 primary 2dp 테두리로 표시한다. */
    val isHighlighted: Boolean = false,
    val onClick: (() -> Unit)? = null,
)

/**
 * 왼쪽에 위아래로 **하나로 이어진 세로 선**이 있고, 각 단계의 점이 그 선 위에 놓인 타임라인.
 *
 * 예전에는 행마다 자기 높이만큼 선분을 그려서 행마다 그라데이션이 처음부터 다시 시작했고, 선택 행의
 * 배경이 선을 가려 끊겨 보였다. 이제 행 높이를 재서 첫 점 중심부터 마지막 점 중심까지 선 하나를
 * Column 뒤에 그린다(위 primary → 아래 secondary). 선택된 행은 배경 대신 primary 2dp 테두리로 표시한다.
 */
@Composable
fun VerticalTimeline(
    items: List<VerticalTimelineItem>,
    modifier: Modifier = Modifier,
) {
    val topColor = SleepTheme.primary.copy(alpha = 0.35f)
    val bottomColor = SleepTheme.secondary.copy(alpha = 0.35f)
    val rowHeights = remember(items.size) { mutableStateListOf<Int>().apply { repeat(items.size) { add(0) } } }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                if (items.size < 2 || rowHeights.size != items.size) return@drawBehind
                val nodeCenter = NODE_TOP.toPx() + NODE_SIZE.toPx() / 2f
                val top = nodeCenter
                val bottom = rowHeights.dropLast(1).sum() + nodeCenter
                if (bottom <= top) return@drawBehind
                val x = ROW_PADDING.toPx() + NODE_SIZE.toPx() / 2f
                drawLine(
                    brush = Brush.verticalGradient(listOf(topColor, bottomColor), startY = top, endY = bottom),
                    start = Offset(x, top),
                    end = Offset(x, bottom),
                    strokeWidth = NODE_SIZE.toPx(),
                    cap = StrokeCap.Round,
                )
            },
    ) {
        items.forEachIndexed { index, item ->
            val accent = if (item.accent == Color.Unspecified) SleepTheme.primary else item.accent
            val shape = RoundedCornerShape(12.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { if (index < rowHeights.size) rowHeights[index] = it.height }
                    .clip(shape)
                    .then(if (item.isHighlighted) Modifier.border(2.dp, SleepTheme.primary, shape) else Modifier)
                    .then(item.onClick?.let { Modifier.clickable(onClick = it) } ?: Modifier)
                    .padding(horizontal = ROW_PADDING),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = NODE_TOP)
                        .size(NODE_SIZE)
                        // 선 위에 놓인 점이 선을 비쳐 보이지 않게 배경색을 먼저 깐다.
                        .background(SleepTheme.surface, CircleShape)
                        .border(2.dp, accent, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_alarm),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(IconSize.Default),
                    )
                }
                Column(
                    modifier = Modifier.padding(vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.caption,
                        color = SleepTheme.textSecondary,
                    )
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.body,
                        color = SleepTheme.textPrimary,
                    )
                    item.description?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.caption,
                            color = SleepTheme.textSecondary,
                        )
                    }
                }
            }
        }
    }
}

private val ROW_PADDING = 4.dp
private val NODE_SIZE = IconSize.Default
private val NODE_TOP = 4.dp
