package com.soundsleeper.app.ui.setting

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.soundsleeper.app.domain.model.User
import com.soundsleeper.app.enum_.AuthProvider
import com.soundsleeper.app.enum_.LoginButtonType
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.auth_restore_account
import com.soundsleeper.app.resources.auth_unusable_account_title
import com.soundsleeper.app.resources.auth_withdrawn_title
import com.soundsleeper.app.resources.common_cancel
import com.soundsleeper.app.resources.common_confirm_short
import com.soundsleeper.app.resources.common_privacy_policy
import com.soundsleeper.app.resources.common_terms_of_service
import com.soundsleeper.app.resources.ic_support
import com.soundsleeper.app.resources.ic_caret_right
import com.soundsleeper.app.resources.ic_comment
import com.soundsleeper.app.resources.ic_paper
import com.soundsleeper.app.resources.ic_premium
import com.soundsleeper.app.resources.ic_profile
import com.soundsleeper.app.resources.ic_sleep
import com.soundsleeper.app.resources.mypage_account_profile
import com.soundsleeper.app.resources.mypage_app_info
import com.soundsleeper.app.resources.mypage_contact_support
import com.soundsleeper.app.resources.mypage_leave_review
import com.soundsleeper.app.resources.mypage_premium_cancel
import com.soundsleeper.app.resources.mypage_premium_subscribe
import com.soundsleeper.app.resources.mypage_sleep_alarm_setting
import com.soundsleeper.app.resources.mypage_title
import com.soundsleeper.app.ui.auth.AuthViewModel
import com.soundsleeper.app.ui.component.AuthMethod
import com.soundsleeper.app.ui.component.CustomDialog
import com.soundsleeper.app.ui.component.DialogAction
import com.soundsleeper.app.ui.component.LoginButton
import com.soundsleeper.app.ui.theme.IconSize
import com.soundsleeper.app.ui.theme.SleepTheme.primary
import com.soundsleeper.app.ui.theme.SleepTheme.surface
import com.soundsleeper.app.ui.theme.bodyText
import com.soundsleeper.app.ui.theme.caption
import com.soundsleeper.app.ui.theme.sectionTitle
import com.soundsleeper.app.ui.theme.SleepTheme
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import com.soundsleeper.app.ui.theme.SleepTheme.onBackground

@Composable
@ExperimentalStdlibApi
fun SettingContent(
    authViewModel: AuthViewModel,
    settingViewModel: SettingViewModel,
    progressState: ProgressState = ProgressState(),
    onSocialLogin: (AuthProvider) -> Unit,
    onNavigateToAccountSetting: () -> Unit,
    onNavigateToSleepSetting: () -> Unit,
    onWithdrawnAccountRestore: () -> Unit,
    onWithdrawnAccountDismiss: () -> Unit,
    onNavigateToAppInfo: () -> Unit,
    onChatClick: () -> Unit,
    onNavigateToTerms: () -> Unit,
    onNavigateToPrivacy: () -> Unit,
) {
    val authState by authViewModel.state.collectAsState()
    val isGuest = authState.userType is User.AuthInfo.Guest

    val isPremium = authState.user?.isPremium == true

    LaunchedEffect(Unit) {
        if (!isGuest) {
            settingViewModel.sendIntent(SettingContract.Intent.RefreshSubscriptionStatus)
        }
    }

    Column(
        modifier = Modifier
            .padding(8.dp)
            .fillMaxSize(),
        // 메뉴 카드는 위에서부터 붙여 쌓고, 남는 세로 공간은 아래 약관 링크 앞의 Spacer 가
        // 한 번에 가져간다. 예전에는 SpaceBetween 으로 카드 사이에 공간을 나눠 줬는데,
        // 카드 수가 줄자 메뉴 사이가 화면 높이만큼 벌어져 한 덩어리로 읽히지 않았다.
        verticalArrangement = Arrangement.Top,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(Res.string.mypage_title),
            style = MaterialTheme.typography.sectionTitle,
            color = onBackground,
        )
        if(isGuest) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                LoginButton(
                    method = AuthMethod.Member(provider = AuthProvider.KAKAO),
                    shape = LoginButtonType.FullWidth,
                    onClick = {
                        onSocialLogin(AuthProvider.KAKAO)
                    }
                )
                LoginButton(
                    method = AuthMethod.Member(provider = AuthProvider.GOOGLE),
                    shape = LoginButtonType.FullWidth,
                    onClick = {
                        onSocialLogin(AuthProvider.GOOGLE)
                    }
                )
            }
            authState.withdrawnAccountMessage?.let { message ->
                val restorable = authState.isWithdrawnAccountRestorable
                CustomDialog(
                    onDismissRequest = onWithdrawnAccountDismiss,
                    title = stringResource(
                        if (restorable) Res.string.auth_withdrawn_title
                        else Res.string.auth_unusable_account_title
                    ),
                    message = message,
                    confirm = DialogAction(
                        text = stringResource(
                            if (restorable) Res.string.auth_restore_account
                            else Res.string.common_confirm_short
                        ),
                        onClick = if (restorable) onWithdrawnAccountRestore else onWithdrawnAccountDismiss,
                    ),
                    dismiss = if (restorable) {
                        DialogAction(
                            text = stringResource(Res.string.common_cancel),
                            onClick = onWithdrawnAccountDismiss,
                        )
                    } else {
                        null
                    },
                )
            }
        }
        if (!isGuest) {
            ConstellationProgressCard(
                totalStars = progressState.totalStars,
                streakDays = progressState.streakDays,
            )
        }
        SettingCard(modifier = Modifier.fillMaxWidth()) {
            if (!isGuest) {
                SettingItem(
                    icon = painterResource(Res.drawable.ic_profile),
                    title = stringResource(Res.string.mypage_account_profile),
                    onClick = onNavigateToAccountSetting
                )
            }
            SettingItem(
                icon = painterResource(Res.drawable.ic_sleep),
                title = stringResource(Res.string.mypage_sleep_alarm_setting),
                onClick = onNavigateToSleepSetting
            )
            if (!isGuest) {
                SettingItem(
                    icon = painterResource(Res.drawable.ic_premium),
                    title = if (isPremium) stringResource(Res.string.mypage_premium_cancel)
                    else stringResource(Res.string.mypage_premium_subscribe),
                    onClick = {
                        settingViewModel.sendIntent(
                            if (isPremium) SettingContract.Intent.ClickManageSubscription
                            else SettingContract.Intent.ClickSubscribe
                        )
                    }
                )
            }
            SettingItem(
                icon = painterResource(Res.drawable.ic_comment),
                title = stringResource(Res.string.mypage_leave_review),
                onClick = {
                    settingViewModel.sendIntent(SettingContract.Intent.ClickReview)
                }
            )
            SettingItem(
                icon = painterResource(Res.drawable.ic_support),
                title = stringResource(Res.string.mypage_contact_support),
                onClick = onChatClick
            )
            // 🎨 UI/UX 개편: "오픈소스 라이선스 + 버전을 앱 정보 화면 하나로" — 두 행을
            // 하나로 합쳐 AppInfoScreen으로 보낸다. 거기서 버전 상태를 먼저, 라이선스
            // 목록을 그 아래에 보여준다.
            SettingItem(
                icon = painterResource(Res.drawable.ic_paper),
                title = stringResource(Res.string.mypage_app_info),
                onClick = onNavigateToAppInfo
            )
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.Center
            ) {
                LegalTextLink(stringResource(Res.string.common_terms_of_service), onNavigateToTerms)
                LegalTextLink(stringResource(Res.string.common_privacy_policy), onNavigateToPrivacy)
            }
        }
    }
}

@Composable
private fun LegalTextLink(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyText,
        textDecoration = TextDecoration.Underline,
        color = onBackground,
        modifier = Modifier
            .clickable { onClick() }
            .padding(vertical = 10.dp, horizontal = 4.dp)
    )
}

@ExperimentalStdlibApi
@Composable
fun SettingCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = surface.copy(alpha = 0.4f)
        ),
    ) {
        Column {
            content()
        }
    }
}
@Composable
fun SettingItem(
    title: String,
    onClick: () -> Unit,
    icon: Painter? = null,
    subtitle: String? = null,
    // 🎨 UI/UX 개편: "버전 행은 꺾쇠 대신 상태 텍스트" — 기본값(null)이면 기존처럼 꺾쇠를
    // 그대로 보여줘 다른 행에 영향이 없다. 값을 주면 꺾쇠 대신 이 텍스트를 보여준다.
    trailingText: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {

        Row(verticalAlignment = Alignment.CenterVertically) {

            if (icon != null) {
                Icon(
                    painter = icon,
                    contentDescription = null,
                    tint = primary,
                    modifier = Modifier.size(IconSize.Default)
                )

                Spacer(Modifier.width(12.dp))
            }

            Column {

                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyText,
                    color = onBackground
                )

                subtitle?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.caption,
                        color = SleepTheme.textSecondary
                    )
                }
            }
        }

        if (trailingText != null) {
            Text(
                text = trailingText,
                style = MaterialTheme.typography.caption,
                color = SleepTheme.textSecondary
            )
        } else {
            Icon(
                painter = painterResource(
                    Res.drawable.ic_caret_right
                ),
                contentDescription = null,
                tint = SleepTheme.onBackground.copy(alpha = 0.6f),
                modifier = Modifier.size(IconSize.Default)
            )
        }
    }
}
