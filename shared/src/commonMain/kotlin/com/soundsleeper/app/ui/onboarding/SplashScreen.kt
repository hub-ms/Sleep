package com.soundsleeper.app.ui.onboarding

import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.common_background_image_description
import com.soundsleeper.app.resources.logo_moon
import com.soundsleeper.app.resources.logo_wave
import com.soundsleeper.app.ui.theme.SleepTheme
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * 앱을 켜면 가장 먼저 보이는 화면.
 *
 * 달(logo_moon)은 가운데 고정해 두고, 파동(logo_wave)만 그 위에 겹쳐 좌우로 천천히
 * 오간다 — 알파 페이드로 "숨 쉬듯" 깜빡이던 예전 방식 대신, 달빛 아래 물결이 퍼지는
 * 느낌을 준다.
 */
@Suppress("UseOfNonLambdaOffsetOverload")
@Composable
fun SplashContent() {
    val waveOffset by rememberInfiniteTransition(label = "splashWave").animateFloat(
        initialValue = -16f,
        targetValue = 16f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 10, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "splashWaveOffset"
    )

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
                .offset(x = waveOffset.dp),
            contentScale = ContentScale.Fit
        )
    }
}
