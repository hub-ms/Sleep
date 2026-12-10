package com.somniwave.app.ui.onboarding

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.common_background_image_description
import com.somniwave.app.resources.logo_moon
import com.somniwave.app.resources.logo_wave
import com.somniwave.app.ui.theme.SleepTheme
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** 스플래시 최소 표시 시간. 로그인 확인이 빨리 끝나도 파동이 달을 한 번 가로지를 만큼은 보여 준다. */
const val SPLASH_MIN_DISPLAY_MILLIS = 2_000L

/** 파동이 달 중앙을 한 번 가로지르는 시간(한쪽 방향). */
private const val WAVE_CROSS_MILLIS = 1_400

/**
 * 앱을 켜면 가장 먼저 보이는 화면.
 *
 * 달(logo_moon)은 가운데 고정해 두고, 파동(logo_wave)만 그 위에 겹쳐 달 중앙을 가로질러
 * 좌우로 천천히 오간다. 끝에서 살짝 옅어졌다가 중앙에서 또렷해져 물결이 지나가는 느낌을 준다.
 *
 * 🐛 예전에는 한 방향 이동이 10ms 라 파동이 떨리기만 하고 움직이는 것으로 보이지 않았다.
 */
@Suppress("UseOfNonLambdaOffsetOverload")
@Composable
fun SplashContent() {
    val transition = rememberInfiniteTransition(label = "splashWave")
    val waveOffset by transition.animateFloat(
        initialValue = -28f,
        targetValue = 28f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = WAVE_CROSS_MILLIS, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "splashWaveOffset"
    )
    // 중앙(0)에서 1, 양 끝(±28)에서 0.55.
    val waveAlpha = 1f - 0.45f * (kotlin.math.abs(waveOffset) / 28f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SleepTheme.background),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(Res.drawable.logo_moon),
            contentDescription = stringResource(Res.string.common_background_image_description),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            contentScale = ContentScale.Fit
        )
        Image(
            painter = painterResource(Res.drawable.logo_wave),
            contentDescription = null,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .offset(x = waveOffset.dp)
                .alpha(waveAlpha),
            contentScale = ContentScale.Fit
        )
    }
}
