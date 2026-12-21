package com.somniwave.app.ui.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.common_background_image_description
import com.somniwave.app.resources.logo_moon
import com.somniwave.app.resources.logo_wave
import com.somniwave.app.resources.signup_welcome_description
import com.somniwave.app.resources.signup_welcome_start
import com.somniwave.app.resources.signup_welcome_title
import com.somniwave.app.ui.onboarding.OnboardingButton
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.SleepTheme.background
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.title
import org.jetbrains.compose.resources.painterResource
import io.github.alexzhirkevich.compottie.rememberLottiePainter
import io.github.alexzhirkevich.compottie.rememberLottieComposition
import io.github.alexzhirkevich.compottie.LottieCompositionSpec
import org.jetbrains.compose.resources.stringResource

/**
 * 처음 소셜 로그인으로 가입한 사용자에게 보여 주는 가입 축하 화면.
 *
 * 예전에는 1.2초짜리 로딩 문구("가입을 마무리하고 있어요")만 보여 주고 곧장 페이월로 넘겨서, 가입이 끝났다는
 * 느낌 없이 결제 화면부터 만났다. 축하 + 다음 단계 안내를 보여 주고 사용자가 "시작하기"를 눌러야 넘어간다.
 * 이미 가입한 사람의 재로그인은 이 화면을 거치지 않고 바로 홈으로 간다(AuthViewModel.emitPostLoginNavigation).
 */
@Composable
fun SignUpLoadingContent(
    onStart: () -> Unit = {},
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(background)
            .navigationBarsPadding()
            .padding(24.dp),
    ) {
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SignUpCelebration(modifier = Modifier.size(CELEBRATION_SIZE))
            Text(
                text = stringResource(Res.string.signup_welcome_title),
                style = MaterialTheme.typography.title,
                color = SleepTheme.textPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(Res.string.signup_welcome_description),
                style = MaterialTheme.typography.body,
                color = SleepTheme.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
        Box(modifier = Modifier.align(Alignment.BottomCenter)) {
            OnboardingButton(text = stringResource(Res.string.signup_welcome_start), onClick = onStart)
        }
    }
}

private val CELEBRATION_SIZE = 160.dp

/** 가입 축하 Lottie. composeResources/files 아래 이 경로에 둔다. */
private const val CELEBRATION_LOTTIE_PATH = "files/signup_celebration.json"

/**
 * 가입 축하 일러스트(Lottie, 한 번 재생). 파일이 없거나 읽지 못하면 앱 캐릭터(달 로고)를 대신 보여 준다.
 * 불러오는 짧은 동안은 비워 둔다(로고가 잠깐 보였다가 바뀌며 깜빡이지 않게).
 */
@Composable
private fun SignUpCelebration(modifier: Modifier = Modifier) {
    val result = rememberLottieComposition {
        LottieCompositionSpec.JsonString(Res.readBytes(CELEBRATION_LOTTIE_PATH).decodeToString())
    }
    val composition = result.value
    when {
        composition != null -> Image(
            painter = rememberLottiePainter(composition = composition, iterations = 1),
            contentDescription = null,
            modifier = modifier,
        )
        result.isFailure -> /*Image(
            painter = painterResource(Res.drawable.logo_moon),
            contentDescription = null,
            modifier = modifier,
        )*/
        Box(
            modifier = Modifier
                .size(CELEBRATION_SIZE)
                .background(SleepTheme.background),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(Res.drawable.logo_moon),
                contentDescription = stringResource(Res.string.common_background_image_description),
                modifier = Modifier
                    .size(CELEBRATION_SIZE),
                contentScale = ContentScale.Fit
            )
            Image(
                painter = painterResource(Res.drawable.logo_wave),
                contentDescription = null,
                modifier = Modifier
                    .size(CELEBRATION_SIZE),
                contentScale = ContentScale.Fit
            )
        }
        else -> Spacer(modifier)
    }
}
