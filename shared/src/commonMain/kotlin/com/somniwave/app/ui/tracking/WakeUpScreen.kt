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
import kotlinx.coroutines.launch

/** 기상 화면. 측정 중 화면의 중앙 그라데이션 원과 같은 위치·크기의 원을 길게 눌러 알람을 끈다. */
@Composable
fun WakeUpContent(
    onStopAlarm: () -> Unit,
) {
    val holdProgress = remember { Animatable(0f) }
    val currentTime = remember { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SleepTheme.background),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = currentTime.to24TimeString(),
            style = MaterialTheme.typography.display,
            color = SleepTheme.textPrimary,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 48.dp),
        )
        Box(
            modifier = Modifier
                .size(212.dp)
                .scale(1f + holdProgress.value * 0.08f)
                .background(
                    brush = Brush.verticalGradient(listOf(secondary, primary)),
                    shape = CircleShape,
                )
                .pointerInput(Unit) {
                    detectTapGestures(onPress = {
                        val completed = kotlinx.coroutines.coroutineScope {
                            val job = launch {
                                holdProgress.animateTo(
                                    1f,
                                    animationSpec = tween(900, easing = FastOutSlowInEasing),
                                )
                            }
                            tryAwaitRelease()
                            job.cancel()
                            holdProgress.value >= 0.98f
                        }
                        if (completed) onStopAlarm() else holdProgress.snapTo(0f)
                    })
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "길게 눌러 알람 끄기",
                color = SleepTheme.textPrimary,
                style = MaterialTheme.typography.title,
            )
        }
    }
}


