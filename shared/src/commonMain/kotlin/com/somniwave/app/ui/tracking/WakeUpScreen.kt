package com.somniwave.app.ui.tracking

import com.somniwave.app.resources.Res
import com.somniwave.app.resources.wakeup_cta
import com.somniwave.app.resources.wakeup_description
import com.somniwave.app.resources.wakeup_title
import org.jetbrains.compose.resources.stringResource
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.somniwave.app.util.DateTimeUtil.to24TimeString
import kotlin.time.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import com.somniwave.app.ui.theme.SleepTheme.primary
import com.somniwave.app.ui.theme.SleepTheme.secondary
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.display
import com.somniwave.app.ui.theme.title
import com.somniwave.app.ui.theme.body

/** 기상 화면: 현재 시각과 알람 끄기 버튼. */
@Composable
fun WakeUpContent(
    onStopAlarm: () -> Unit,
) {
    // 중앙에서 4방향으로 확장되는 연한 secondary(0.2) 원 애니메이션
    val expandAnim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        expandAnim.animateTo(
            targetValue = 3.5f,
            animationSpec = tween(1200, easing = FastOutSlowInEasing)
        )
    }

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.6f,
        targetValue = 0.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    val currentTime = remember { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SleepTheme.background)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onStopAlarm() })
            },
        contentAlignment = Alignment.Center
    ) {
        // 중앙에서 커지는 연한 secondary(0.2) 원형 애니메이션 오버레이
        Box(
            modifier = Modifier
                .size(300.dp)
                .scale(expandAnim.value)
                .background(secondary.copy(alpha = 0.20f), CircleShape)
        )

        // 기상 화면 메인 배경 & 컨텐츠
        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha((expandAnim.value / 1.5f).coerceIn(0f, 1f))
                .background(
                    brush = Brush.verticalGradient(
                        // 밤 -> 아침: 앱 배경 -> 카드면 -> 옅은 primary
                        colors = listOf(
                            SleepTheme.background,
                            SleepTheme.surface,
                            primary.copy(alpha = 0.45f)
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(48.dp)
            ) {
                // 시간 및 메시지 영역
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = currentTime.to24TimeString(),
                        style = MaterialTheme.typography.display,
                        color = SleepTheme.textPrimary
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = stringResource(Res.string.wakeup_title),
                        style = MaterialTheme.typography.title,
                        color = SleepTheme.textPrimary,
                    )
                    Text(
                        text = stringResource(Res.string.wakeup_description),
                        style = MaterialTheme.typography.body,
                        color = SleepTheme.textSecondary
                    )
                }

                // 알람 정지 버튼 (primary 색상 적용)
                WakeTapHintButton(
                    pulseScale = pulseScale,
                    pulseAlpha = pulseAlpha,
                )
            }
        }
    }
}


/**
 * 알람 정지가 화면 전체 탭으로 처리된다는 걸 보여주는 장식용 원형 버튼.
 */
@Composable
private fun WakeTapHintButton(
    pulseScale: Float,
    pulseAlpha: Float,
) {
    Box(contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(160.dp)
                .scale(pulseScale)
                .alpha(pulseAlpha)
                .background(primary.copy(alpha = 0.3f), CircleShape)
        )
        Surface(
            modifier = Modifier.size(140.dp),
            shape = CircleShape,
            color = primary,
        ) {}
        Text(
            text = stringResource(Res.string.wakeup_cta),
            color = SleepTheme.textPrimary,
            style = MaterialTheme.typography.title,
        )
    }
}
