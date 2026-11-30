package com.soundsleeper.app.ui.tracking

import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.wakeup_cta
import com.soundsleeper.app.resources.wakeup_description
import com.soundsleeper.app.resources.wakeup_title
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.soundsleeper.app.util.DateTimeUtil.to24TimeString
import kotlin.time.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import com.soundsleeper.app.ui.theme.SleepTheme.onBackground
// 밤 -> 아침으로 넘어가는 기상 화면의 그라데이션.
// 배경 팔레트가 #030418 로 더 어두워지면서 기존 시작색(#1A237E)이 너무 밝아
// 화면 위쪽이 들떠 보였다. 시작을 낮추고 끝을 수면 단계 deep 색과 맞춘다.
private val WakeNight = Color(0xFF0B1033)
private val WakeDawn = Color(0xFF2B3A8F)
private val WakeMorning = Color(0xFF8B6FD4)

/** 기상 화면: 현재 시각과 알람 끄기 버튼. */
@Composable
fun WakeUpContent(
    onStopAlarm: () -> Unit,
) {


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
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        WakeNight,  // 깊은 밤
                        WakeDawn,   // 새벽녘
                        WakeMorning // 아침 햇살 느낌
                    )
                )
            )
            // 🎨 UI/UX 개편: "1.2초 길게 누르기 → 화면 전체 탭 한 번으로 해제" — 오작동 방지
            // 가드를 잃는 트레이드오프지만 사용자가 이미 수용했다. 화면 전체(이 Box)가 탭을
            // 받으므로, 안쪽 원형 버튼은 이제 순수 장식(탭 위치 안내)으로만 남는다.
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onStopAlarm() })
            },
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
                    fontSize = 72.sp,
                    fontWeight = FontWeight.Light,
                    color = onBackground
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(Res.string.wakeup_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = onBackground,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(Res.string.wakeup_description),
                    style = MaterialTheme.typography.bodyLarge,
                    color = onBackground.copy(alpha = 0.8f)
                )
            }

            // 알람 정지 버튼 — 실제 탭 감지는 화면 전체(바깥 Box)가 담당하므로, 여기서는
            // "여기를 누르면 꺼진다"는 걸 알려주는 장식(펄스+원)만 그린다.
            WakeTapHintButton(
                pulseScale = pulseScale,
                pulseAlpha = pulseAlpha,
            )
        }
    }
}


/**
 * 알람 정지가 화면 전체 탭으로 처리된다는 걸 보여주는 장식용 원형 버튼.
 *
 * 탭 감지는 바깥 [WakeUpContent]의 Box가 전담하므로, 이 컴포저블 자체는 클릭 핸들러를
 * 갖지 않는다(갖더라도 바깥 Box가 먼저/같이 탭을 받아 중복 호출 위험이 생긴다).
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
                .background(onBackground.copy(alpha = 0.3f), CircleShape)
        )
        Surface(
            modifier = Modifier.size(140.dp),
            shape = CircleShape,
            color = onBackground,
            tonalElevation = 8.dp
        ) {}
        Text(
            text = stringResource(Res.string.wakeup_cta),
            color = WakeDawn,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
    }
}
