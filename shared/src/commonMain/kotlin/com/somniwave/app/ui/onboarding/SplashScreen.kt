package com.somniwave.app.ui.onboarding

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.common_background_image_description
import com.somniwave.app.resources.logo_moon
import com.somniwave.app.resources.logo_wave
import com.somniwave.app.ui.theme.SleepTheme
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** 스플래시 최소 표시 시간. 로그인 확인이 빠르게 끝나도 화면 전환이 급하게 느껴지지 않도록 유지한다. */
const val SPLASH_MIN_DISPLAY_MILLIS = 2_000L

/**
 * 앱을 켜면 가장 먼저 보이는 화면.
 *
 * 달(logo_moon)과 파동(logo_wave)을 같은 중심에 고정해 안정적인 스플래시를 보여 준다.
 */
@Suppress("UseOfNonLambdaOffsetOverload")
@Composable
fun SplashContent() {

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
                .size(160.dp),
            contentScale = ContentScale.Fit
        )
        Image(
            painter = painterResource(Res.drawable.logo_wave),
            contentDescription = null,
            modifier = Modifier
                .size(160.dp),
            contentScale = ContentScale.Fit
        )
    }
}
