package com.soundsleeper.app.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.breathing_guide_phase_exhale
import com.soundsleeper.app.resources.breathing_guide_phase_hold
import com.soundsleeper.app.resources.breathing_guide_phase_inhale
import com.soundsleeper.app.resources.breathing_guide_start
import com.soundsleeper.app.resources.breathing_guide_stop
import com.soundsleeper.app.resources.breathing_guide_title
import com.soundsleeper.app.ui.theme.SleepTheme
import com.soundsleeper.app.ui.theme.bodyText
import com.soundsleeper.app.ui.theme.sectionTitle
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** 4-7-8 호흡의 한 단계: 안내 문구, 길이(초), 끝날 때 원 크기와 색 진하기. */
private enum class BreathPhase(
    val label: StringResource,
    val seconds: Int,
    val targetScale: Float,
    val targetIntensity: Float,
) {
    // 들이쉬는 동안 원이 커지며 진해지고, 멈추는 동안 그대로, 내쉬는 동안 작아지며 옅어진다.
    INHALE(Res.string.breathing_guide_phase_inhale, 4, 2f, MAX_INTENSITY),
    HOLD(Res.string.breathing_guide_phase_hold, 7, 2f, MAX_INTENSITY),
    EXHALE(Res.string.breathing_guide_phase_exhale, 8, MIN_SCALE, MIN_INTENSITY),
}

private const val MIN_SCALE = 0.5f

/** 숨 멈춤 구간의 떨림: 원 크기를 3%만, 0.8초 주기로 부드럽게 오르내린다. */
private const val HOLD_TREMBLE_AMPLITUDE = 0.03f
private const val HOLD_TREMBLE_HALF_PERIOD_MS = 400L

/** 원 색(primary)의 알파. 숨이 가득 찰수록 진하다. */
private const val MIN_INTENSITY = 0.25f
private const val MAX_INTENSITY = 0.9f

/**
 * 음악 없이 잠들려는 사용자를 위한 잠들기 전 호흡 가이드(4-7-8 호흡).
 *
 * 홈에서 고른 음악이 없거나 "측정 중 음악"을 껐을 때 현재 음악 카드 자리에 보인다. 소리는 내지 않고,
 * 원이 4초 동안 커지며 진해지고(들이쉬기) 7초 멈췄다가(참기) 8초 동안 작아지며 옅어져(내쉬기)
 * 호흡 속도를 안내한다. 단계 문구에 "4초 동안"처럼 길이를 함께 적는다.
 */
@Composable
fun BreathingGuideCard(modifier: Modifier = Modifier) {
    var running by remember { mutableStateOf(false) }
    var phase by remember { mutableStateOf(BreathPhase.INHALE) }
    var secondsLeft by remember { mutableStateOf(BreathPhase.INHALE.seconds) }
    val scale = remember { Animatable(MIN_SCALE) }
    val intensity = remember { Animatable(MIN_INTENSITY) }

    LaunchedEffect(running) {
        if (!running) {
            phase = BreathPhase.INHALE
            secondsLeft = BreathPhase.INHALE.seconds
            coroutineScope {
                launch { scale.animateTo(MIN_SCALE, tween(600)) }
                launch { intensity.animateTo(MIN_INTENSITY, tween(600)) }
            }
            return@LaunchedEffect
        }
        while (true) {
            for (p in BreathPhase.entries) {
                phase = p
                secondsLeft = p.seconds
                // 들이쉴 땐 커지며 진해지고, 내쉴 땐 작아지며 옅어진다(단계 길이에 맞춘 선형 변화).
                // 멈춤 단계는 크기를 유지한 채 숨을 참는 느낌으로 아주 작게, 부드럽게 떨린다.
                coroutineScope {
                    val spec = tween<Float>(p.seconds * 1000, easing = LinearEasing)
                    if (p == BreathPhase.HOLD) {
                        launch {
                            val endAt = p.seconds * 1000L
                            var spent = 0L
                            while (spent + HOLD_TREMBLE_HALF_PERIOD_MS * 2 <= endAt) {
                                scale.animateTo(1f - HOLD_TREMBLE_AMPLITUDE, tween(HOLD_TREMBLE_HALF_PERIOD_MS.toInt(), easing = FastOutSlowInEasing))
                                scale.animateTo(1f, tween(HOLD_TREMBLE_HALF_PERIOD_MS.toInt(), easing = FastOutSlowInEasing))
                                spent += HOLD_TREMBLE_HALF_PERIOD_MS * 2
                            }
                        }
                    } else {
                        launch { scale.animateTo(p.targetScale, spec) }
                    }
                    launch { intensity.animateTo(p.targetIntensity, spec) }
                    repeat(p.seconds) {
                        delay(1000)
                        secondsLeft = (p.seconds - it - 1).coerceAtLeast(0)
                    }
                }
            }
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = SleepTheme.surface,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = if (running) stringResource(phase.label) else stringResource(Res.string.breathing_guide_title),
                style = MaterialTheme.typography.bodyText,
                fontWeight = FontWeight.Bold,
                color = SleepTheme.onBackground,
            )
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(modifier = Modifier.size(88.dp), contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .scale(scale.value)
                            .background(SleepTheme.primary.copy(alpha = intensity.value), CircleShape)
                    )
                    if (running) {
                        Text(
                            text = secondsLeft.toString(),
                            style = MaterialTheme.typography.sectionTitle,
                            color = SleepTheme.onBackground,
                        )
                    }
                }
                TextButton(onClick = { running = !running }) {
                    Text(
                        text = stringResource(if (running) Res.string.breathing_guide_stop else Res.string.breathing_guide_start),
                        style = MaterialTheme.typography.bodyText,
                        fontWeight = FontWeight.Bold,
                        color = SleepTheme.primary,
                    )
                }
            }
        }
    }
}
