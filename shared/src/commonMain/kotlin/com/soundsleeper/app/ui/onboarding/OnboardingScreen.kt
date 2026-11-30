package com.soundsleeper.app.ui.onboarding

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.soundsleeper.app.enum_.AuthProvider
import com.soundsleeper.app.enum_.LoginButtonType
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.auth_guest_browse
import com.soundsleeper.app.resources.auth_terms_prefix
import com.soundsleeper.app.resources.auth_terms_suffix
import com.soundsleeper.app.resources.bg_onboarding
import com.soundsleeper.app.resources.common_background_image_description
import com.soundsleeper.app.resources.common_privacy_policy
import com.soundsleeper.app.resources.common_terms_of_service
import com.soundsleeper.app.resources.logo_moon
import com.soundsleeper.app.resources.onboarding_cta_last
import com.soundsleeper.app.resources.onboarding_skip
import com.soundsleeper.app.resources.onboarding_welcome_subtitle
import com.soundsleeper.app.resources.onboarding_welcome_title
import com.soundsleeper.app.ui.component.AuthMethod
import com.soundsleeper.app.ui.component.LoadingIndicator
import com.soundsleeper.app.ui.component.LoginButton
import com.soundsleeper.app.ui.theme.SleepTheme
import com.soundsleeper.app.ui.theme.SleepTheme.primary
import com.soundsleeper.app.ui.theme.bodyText
import com.soundsleeper.app.ui.theme.caption
import com.soundsleeper.app.ui.theme.sectionTitle
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import com.soundsleeper.app.ui.theme.SleepTheme.onBackground

/**
 * 가치 제안 3장.
 *
 * 한 장으로 줄였던 적이 있다. 장이 많을수록 설문·가입 전에 이탈할 자리가 늘어난다는 이유였는데,
 * 그때는 보여줄 일러스트가 공용 배경 한 장뿐이라 장을 늘려도 같은 그림에 글자만 바뀌었다.
 * 지금은 기능별 일러스트 세 장(음악/분석/조언)이 있어서, 장마다 **다른 그림으로 다른 약속**을
 * 보여줄 수 있다.
 *
 * 문구와 버튼은 화면 아래쪽에 모아 둔다. 위에 붙여 두면 일러스트를 가리고, 엄지가 닿는
 * 자리에서 멀어진다.
 */



/** 온보딩 화면: 소개 문구와 소셜 로그인·게스트 시작 버튼. */
@Composable
fun OnboardingContent(
    onStartSurvey: () -> Unit,
    onSkip: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        OnboardingBackground()
        OnboardingPageContent()
        TextButton(
            modifier = Modifier
                .systemBarsPadding()
                .align(Alignment.TopEnd),
            onClick = {
                onSkip()
            }
        ) {
            Text(
                modifier = Modifier.padding(8.dp),
                text = stringResource(Res.string.onboarding_skip),
                style = MaterialTheme.typography.bodyText,
                color = onBackground.copy(alpha = 0.7f),
            )
        }
        Column(
            modifier = Modifier
                .systemBarsPadding()
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            OnboardingButton(
                text = stringResource(Res.string.onboarding_cta_last),
                onClick = {
                    onStartSurvey()
                }
            )

        }
    }
}

private val BOTTOM_CONTROLS_RESERVE = 190.dp

/** 로고와 소개 문구 영역. */
@Composable
private fun OnboardingPageContent() {
    Column(
        modifier = Modifier
            .systemBarsPadding()
            .fillMaxSize()
            .padding(horizontal = 24.dp)
            .padding(bottom = BOTTOM_CONTROLS_RESERVE),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 🎨 UI/UX 개편: "웰컴 페이지에 앱 로고 아이콘 추가" — 스플래시와 같은 달/파동
        // 모티프(logo_moon)를 재사용해 스플래시→온보딩 전환에서 같은 브랜드 마크가
        // 이어지게 한다. 별도 캐릭터 일러스트는 추가하지 않기로 했다 — logo_moon이 최종 디자인.
        Image(
            painter = painterResource(Res.drawable.logo_moon),
            contentDescription = null,
            modifier = Modifier
                .padding(bottom = 16.dp)
                .height(72.dp),
            contentScale = ContentScale.Fit
        )
        Text(
            text = stringResource(Res.string.onboarding_welcome_title),
            style = MaterialTheme.typography.sectionTitle,
            color = onBackground,
            textAlign = TextAlign.Center
        )
        Text(
            text = stringResource(Res.string.onboarding_welcome_subtitle),
            style = MaterialTheme.typography.bodyText,
            color = onBackground.copy(alpha = 0.8f),
            textAlign = TextAlign.Center
        )
    }
}

/**
 * 온보딩 흐름 전체(가치 제안 → 설문 → 가입)가 공유하는 배경.
 *
 * 스플래시와 같은 밤하늘을 쓴다. 예전에는 `bg_onboarding` 을 따로 두어 앱을 켠 직후 배경이
 * 한 번 바뀌었다 - 같은 장면이 이어지는 편이 흐름이 끊기지 않는다.
 */
@Composable
fun OnboardingBackground() {
    Image(
        painter = painterResource(Res.drawable.bg_onboarding),
        contentDescription = stringResource(Res.string.common_background_image_description),
        modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.Crop,
    )
}

/**
 * 가입/로그인 화면의 로그인 블록.
 *
 * 카카오/구글은 풀폭 CTA로 올려 위계를 주고, 이메일과 게스트 시작은 텍스트 링크로 내렸다.
 * 애플 로그인 버튼은 온보딩에서만 제거했다 - 계정 설정의 애플 연동과 로그인 혜택 화면은 그대로다.
 *
 * 높이를 스스로 정하지 않고 [modifier] 로 받는다. 한때 가입 화면이 위쪽 절반을 설문 결과
 * 카드에 내주고 이 블록을 아래쪽 절반에 넣었기 때문인데, 그 카드가 사라진 지금은 가입 화면이
 * `fillMaxSize` 를 넘겨 화면을 다 쓴다. 배치를 호출부에 맡기는 계약 자체는 그대로 둔다 -
 * 내용물이 아래로 정렬되도록(`Arrangement.Bottom`) 잡혀 있어 어느 높이를 받아도 맞는다.
 */
@Composable
fun AuthActions(
    onGuestLogin: () -> Unit,
    onSocialLogin: (AuthProvider) -> Unit,
    onNavigateToTerms: () -> Unit,
    onNavigateToPrivacy: () -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Bottom),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LoginButton(
            method = AuthMethod.Member(provider = AuthProvider.KAKAO),
            shape = LoginButtonType.FullWidth,
            enabled = !isLoading,
            onClick = {
                onSocialLogin(AuthProvider.KAKAO)
            }
        )
        LoginButton(
            method = AuthMethod.Member(provider = AuthProvider.GOOGLE),
            shape = LoginButtonType.FullWidth,
            enabled = !isLoading,
            onClick = {
                onSocialLogin(AuthProvider.GOOGLE)
            }
        )
        if (isLoading) {
            LoadingIndicator(modifier = Modifier.padding(top = 4.dp), size = 24.dp)
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(Res.string.auth_guest_browse),
                    style = MaterialTheme.typography.labelLarge,
                    color = onBackground.copy(alpha = 0.7f),
                    textDecoration = TextDecoration.Underline,
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .clickable { onGuestLogin() }
                )
            }
        }

        TermsNotice(
            onNavigateToTerms = onNavigateToTerms,
            onNavigateToPrivacy = onNavigateToPrivacy,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

/**
 * "계속 진행하면 약관에 동의한 것으로 봅니다" 안내 한 문장.
 *
 * 별도 체크박스 없이 진행만으로 동의한 것으로 보므로, 그 사실과 원문 링크를 로그인 수단
 * 바로 아래에 둔다. 이메일 가입 화면도 같은 문장을 보여야 해서 [AuthActions] 안쪽에서
 * 꺼냈다 - 복사해 두면 한쪽 문구만 고쳐지는 날이 온다.
 *
 * 예전에는 Row 안에 Text 세 개를 늘어놓고 "에 동의하는 것으로 간주합니다"만 Row 바깥 아래에
 * 따로 뒀다. Row 는 줄바꿈을 못 해서 좁은 화면에서는 조각들이 눌려 잘렸고, 넓은 화면에서도
 * 문장이 늘 같은 자리에서 강제로 끊겼다. 한 문장을 하나의 AnnotatedString 으로 만들면
 * 자연스럽게 줄이 나뉘고, 링크는 LinkAnnotation 이 글자 단위로 터치를 받으므로
 * clickable+padding 트릭도 필요 없다.
 */
@Composable
fun TermsNotice(
    onNavigateToTerms: () -> Unit,
    onNavigateToPrivacy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val linkStyle = SpanStyle(
        color = onBackground.copy(alpha = 0.9f),
        textDecoration = TextDecoration.Underline
    )
    val termsLabel = stringResource(Res.string.common_terms_of_service)
    val privacyLabel = stringResource(Res.string.common_privacy_policy)
    Text(
        modifier = modifier.fillMaxWidth(),
        text = buildAnnotatedString {
            append(stringResource(Res.string.auth_terms_prefix))
            withLink(LinkAnnotation.Clickable("terms") { onNavigateToTerms() }) {
                withStyle(linkStyle) { append(termsLabel) }
            }
            append(", ")
            withLink(LinkAnnotation.Clickable("privacy") { onNavigateToPrivacy() }) {
                withStyle(linkStyle) { append(privacyLabel) }
            }
            append(stringResource(Res.string.auth_terms_suffix))
        },
        style = MaterialTheme.typography.caption,
        color = SleepTheme.textSecondary,
        textAlign = TextAlign.Center
    )
}

/** 온보딩·설문에서 쓰는 큰 둥근 버튼. */
@Composable
fun OnboardingButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp),
        shape = RoundedCornerShape(50.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = primary,
            contentColor = SleepTheme.onPrimary,
            // 조건을 못 채웠을 때 "눌러도 안 된다"가 보이게 한다. 예전에는 흐린 primary 라
            // 활성 버튼의 옅은 버전처럼 보여서 눌리는 버튼으로 읽혔다. 무채색으로 바꿔
            // 비활성임을 분명히 한다.
            disabledContainerColor = onBackground.copy(alpha = 0.10f),
            disabledContentColor = onBackground.copy(alpha = 0.35f)
        )
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.sectionTitle,
            textAlign = TextAlign.Center
        )
    }
}
