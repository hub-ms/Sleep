package com.somniwave.app.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.somniwave.app.ui.theme.caption
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 길게 눌러야 실행되는 뱃지 버튼.
 *
 * 누르고 있는 동안 [holdMillis] 에 걸쳐 안쪽이 왼쪽에서 오른쪽으로 [color] 로 채워지고, 끝까지 찬 뒤
 * 손을 떼면 [onConfirmed] 를 부른다. 중간에 손을 떼면 채움이 빠르게 되감겨 "끝까지 눌러야 한다"는 걸 보여 준다.
 * 실수로 끄면 곤란한 동작(측정 중 기상 알람 끄기 등)에 쓴다.
 */
@Composable
fun HoldToConfirmButton(
    text: String,
    color: Color,
    onConfirmed: () -> Unit,
    modifier: Modifier = Modifier,
    holdMillis: Int = 1500,
    /** 글자 색. 기본은 [color] 와 같고, 강조색으로 칠한 뱃지 위 글자를 읽기 쉽게 따로 줄 수 있다. */
    textColor: Color = color,
) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val latestOnConfirmed by rememberUpdatedState(onConfirmed)
    val shape = RoundedCornerShape(50)

    Box(
        modifier = modifier
            .clip(shape)
            .background(color.copy(alpha = 0.12f))
            .border(2.dp, color.copy(alpha = 0.6f), shape)
            .pointerInput(holdMillis) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    // 🐛 채움 시간을 애니메이션(tween)으로 재면, 기기에서 애니메이션을 끈 경우(개발자 옵션 배율 0,
                    // 접근성 "애니메이션 제거") 누르자마자 다 찬 것으로 처리돼 한 번 탭으로도 알람이 꺼졌다.
                    // 실제 경과 시간(프레임 시계)으로 채움 정도를 계산해, 설정과 상관없이 정해진 시간만큼 눌러야 한다.
                    val startProgress = progress.value
                    val fillJob: Job = scope.launch {
                        val startMs = withFrameMillis { it }
                        while (true) {
                            val now = withFrameMillis { it }
                            val p = (startProgress + (now - startMs).toFloat() / holdMillis).coerceAtMost(1f)
                            progress.snapTo(p)
                            if (p >= 1f) break
                        }
                    }
                    waitForUpOrCancellation()
                    // 🐛 다 차는 순간 바로 확인 팝업을 띄우면, 아직 누르고 있던 손가락을 떼는 동작이 팝업 바깥
                    // 터치로 처리돼 팝업이 곧바로 닫혔다. 끝까지 찬 뒤 **손을 뗄 때** 실행한다.
                    fillJob.cancel()
                    if (progress.value >= 1f) {
                        latestOnConfirmed()
                        scope.launch { progress.snapTo(0f) }
                    } else {
                        // 중간에 떼면 되감는다(되감기도 프레임 시계로, 애니메이션 설정과 무관하게 보인다).
                        scope.launch {
                            val from = progress.value
                            val startMs = withFrameMillis { it }
                            while (true) {
                                val now = withFrameMillis { it }
                                val p = (from - (now - startMs).toFloat() / REWIND_MILLIS * from).coerceAtLeast(0f)
                                progress.snapTo(p)
                                if (p <= 0f) break
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // 채워지는 부분: 왼쪽에서 오른쪽으로 너비가 늘어난다.
        Box(modifier = Modifier.matchParentSize()) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress.value.coerceIn(0f, 1f))
                    .background(color.copy(alpha = 0.45f)),
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.caption,
            color = textColor,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

/** 중간에 손을 뗐을 때 채움이 0으로 되감기는 시간. */
private const val REWIND_MILLIS = 250f

/**
 * [HoldToConfirmButton] 과 같은 모양(옅은 [color] 안쪽, 같은 색 2dp 테두리, 둥근 알약, 굵은 caption)의
 * **탭** 버튼. 측정 중 화면에서 "기상 알람 켜기"·"알람 시각 변경"이 "길게 눌러 끄기"와 한 벌로 보이게 한다.
 */
@Composable
fun AlarmPillButton(
    text: String,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    textColor: Color = color,
    trailingIcon: Painter? = null,
    trailingIconTint: Color = textColor,
    trailingIconSize: Dp = 16.dp,
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .clip(shape)
            .background(color.copy(alpha = 0.12f))
            .border(2.dp, color.copy(alpha = 0.6f), shape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.caption,
                color = textColor,
            )
            trailingIcon?.let { icon ->
                Icon(
                    painter = icon,
                    contentDescription = null,
                    tint = trailingIconTint,
                    modifier = Modifier.size(trailingIconSize),
                )
            }
        }
    }
}
