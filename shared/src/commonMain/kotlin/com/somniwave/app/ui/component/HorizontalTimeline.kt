package com.somniwave.app.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.ic_bell
import com.somniwave.app.resources.ic_check
import com.somniwave.app.resources.ic_diamond
import com.somniwave.app.ui.theme.IconSize
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.caption
import org.jetbrains.compose.resources.painterResource

@Composable
fun HorizontalTimeline(
    items: List<VerticalTimelineItem>,
    modifier: Modifier = Modifier,
    activeStep: Int = 0,
) {
    Box(modifier = modifier.fillMaxWidth()) {
        val primaryColor = SleepTheme.primary
        val secondaryColor = SleepTheme.secondary
        val textDisabledColor = SleepTheme.textDisabled
        val safeActiveStep = activeStep.coerceIn(0, (items.size - 1).coerceAtLeast(0))
        val targetProgress = if (items.isEmpty()) 0f else (safeActiveStep + 0.5f) / items.size.toFloat()
        val progress by animateFloatAsState(
            targetValue = targetProgress,
            animationSpec = tween(650),
            label = "timelineProgress"
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(NODE_SIZE)
                .align(Alignment.TopCenter)
        ) {
            // 요청 디자인: 16dp 두께의 라운드 트랙. 배경과 진행 영역 모두 그라데이션을 사용한다.
            val trackHeight = 16.dp.toPx()
            val top = (size.height - trackHeight) / 2f
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        primaryColor.copy(0.4f),
                        secondaryColor.copy(0.4f),
                    ),
                ),
                topLeft = Offset(0f, top),
                size = Size(size.width, trackHeight),
                cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
            )
            val filledWidth = (size.width * progress).coerceIn(0f, size.width)
            if (filledWidth > 0f) {
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(primaryColor, secondaryColor),
                        endX = filledWidth,
                    ),
                    topLeft = Offset(0f, top),
                    size = Size(filledWidth, trackHeight),
                    cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth()) {
            items.forEachIndexed { index, item ->
                val isStepActive = index <= safeActiveStep
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(NODE_SIZE)
                            .background(
                                color = if (isStepActive) primaryColor else textDisabledColor,
                                shape = androidx.compose.foundation.shape.CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        val stepIcon = when {
                            items.size > 2 -> when (index) {
                                0 -> Res.drawable.ic_bell
                                1 -> Res.drawable.ic_diamond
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
                            tint = if (isStepActive) SleepTheme.onPrimary else SleepTheme.textSecondary,
                            modifier = Modifier.size(IconSize.Default),
                        )
                    }
                    Text(
                        text = "${item.label} · ${item.title}",
                        style = MaterialTheme.typography.body,
                        color = if (isStepActive) primaryColor else textDisabledColor,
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

private val NODE_SIZE = IconSize.Large * 1.5f
