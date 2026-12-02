package com.soundsleeper.app.ui.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.logo_moon
import com.soundsleeper.app.resources.signup_welcome_description
import com.soundsleeper.app.resources.signup_welcome_start
import com.soundsleeper.app.resources.signup_welcome_title
import com.soundsleeper.app.resources.signup_welcome_title_named
import com.soundsleeper.app.ui.onboarding.OnboardingButton
import com.soundsleeper.app.ui.theme.SleepTheme
import com.soundsleeper.app.ui.theme.SleepTheme.background
import com.soundsleeper.app.ui.theme.SleepTheme.onBackground
import com.soundsleeper.app.ui.theme.bodyText
import com.soundsleeper.app.ui.theme.sectionTitle
import org.jetbrains.compose.resources.painterResource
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
    nickname: String? = null,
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Image(
                painter = painterResource(Res.drawable.logo_moon),
                contentDescription = null,
                modifier = Modifier.size(120.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = nickname?.takeIf { it.isNotBlank() }
                    ?.let { stringResource(Res.string.signup_welcome_title_named, it) }
                    ?: stringResource(Res.string.signup_welcome_title),
                style = MaterialTheme.typography.sectionTitle,
                fontWeight = FontWeight.Bold,
                color = onBackground,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(Res.string.signup_welcome_description),
                style = MaterialTheme.typography.bodyText,
                color = SleepTheme.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
        Box(modifier = Modifier.align(Alignment.BottomCenter)) {
            OnboardingButton(text = stringResource(Res.string.signup_welcome_start), onClick = onStart)
        }
    }
}
