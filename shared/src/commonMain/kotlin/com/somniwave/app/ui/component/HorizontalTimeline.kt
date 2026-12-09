package com.somniwave.app.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.ic_bell
import com.somniwave.app.resources.ic_check
import com.somniwave.app.resources.ic_diamond
import com.somniwave.app.resources.ic_play
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.IconSize
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.caption
import org.jetbrains.compose.resources.painterResource

/**
 * [VerticalTimeline] 의 가로판. 두꺼운 그라데이션 트랙 스타일과 테두리 원형 노드로 개편.
 */
@Composable
fun HorizontalTimeline(
    items: List<VerticalTimelineItem>,
    modifier: Modifier = Modifier,
    barColor: Color = SleepTheme.textTertiary,
) {
    Box(modifier = modifier.fillMaxWidth()) {
        // 단계를 잇는 한 번에 이어진 그라데이션 트랙 (중간에 끊기지 않음)
        val primaryColor = SleepTheme.primary
        val secondaryColor = SleepTheme.secondary
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(NODE_SIZE)
                .align(Alignment.TopCenter)
        ) {
            val trackHeight = NODE_SIZE.toPx()
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.35f),
                        secondaryColor.copy(alpha = 0.35f)
                    )
                ),
                topLeft = Offset(0f, (size.height - trackHeight) / 2f),
                size = Size(size.width, trackHeight),
                cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
            )
        }

        Row(modifier = Modifier.fillMaxWidth()) {
            items.forEachIndexed { index, item ->
                val accent = if (item.accent == Color.Unspecified) SleepTheme.primary else item.accent
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(NODE_SIZE)
                            .border(BorderStroke(2.dp, accent), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        val stepIcon = when {
                            items.size > 2 -> when (index) {
                                0 -> Res.drawable.ic_diamond
                                1 -> Res.drawable.ic_bell
                                2 -> Res.drawable.ic_diamond
                                else -> Res.drawable.ic_check
                            }
                            else -> when (index) {
                                0 -> Res.drawable.ic_diamond
                                else -> Res.drawable.ic_check
                            }
                        }
                        Icon(
                            painter = painterResource(stepIcon),
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(IconSize.Large),
                        )
                    }
                    Text(
                        text = "${item.label} · ${item.title}",
                        style = MaterialTheme.typography.body,
                        color = SleepTheme.textPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    item.description?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.caption,
                            color = SleepTheme.textSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

// 트랙 높이 = 노드 지름. 12-08: 24dp → 48dp(2배), 안의 아이콘은 IconSize.Large.
private val NODE_SIZE = IconSize.Default * 2
