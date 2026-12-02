package com.soundsleeper.app.ui.setting

import com.soundsleeper.app.resources.guest_benefit_early_bird
import com.soundsleeper.app.resources.guest_benefit_backup
import com.soundsleeper.app.resources.guest_benefit_title
import com.soundsleeper.app.resources.ic_check
import com.soundsleeper.app.resources.ic_report
import com.soundsleeper.app.ui.component.EarlyBirdBanner
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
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
import com.soundsleeper.app.resources.ic_info
import com.soundsleeper.app.resources.ic_premium
import com.soundsleeper.app.resources.ic_profile
import com.soundsleeper.app.resources.ic_sleep
import com.soundsleeper.app.resources.mypage_account_profile
import com.soundsleeper.app.resources.mypage_app_info
import com.soundsleeper.app.resources.mypage_version_info
import com.soundsleeper.app.resources.setting_version_checking
import com.soundsleeper.app.resources.setting_version_latest
import com.soundsleeper.app.resources.setting_version_update_available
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
import com.soundsleeper.app.ui.theme.bodyHighlight

/** 마이페이지: 프로필·로그인 버튼, 구독, 리뷰, 앱 정보, 문의, 약관 링크. */
@Composable
@ExperimentalStdlibApi
fun SettingContent(
    authViewModel: AuthViewModel,
    settingViewModel: SettingViewModel,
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
    // 로그인/로그아웃으로 게스트 여부가 바뀌면 안내 문구("지금 가입하면" ↔ "확보됨")도 바뀐다.
    LaunchedEffect(isGuest) {
        settingViewModel.sendIntent(SettingContract.Intent.LoadEarlyBirdStatus(isGuest))
    }
    val settingState by settingViewModel.state.collectAsState()
    // 마이페이지의 "버전 정보" 행이 최신 여부를 보여주므로 들어올 때마다 서버 최신 버전과 비교한다.
    LaunchedEffect(Unit) {
        settingViewModel.sendIntent(SettingContract.Intent.CheckLatestVersion)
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
        // 게스트에게는 로그인 버튼 바로 위에서 "지금 가입하면 얼리버드 요금"을, 회원에게는
        // 메뉴 위에서 "얼리버드 요금 확보"를 보여준다(가입일 기준 코호트라 가입 자체가 혜택).
        settingState.earlyBird?.let {
            // 아래 소셜 로그인 버튼 묶음(가로 8dp 안쪽)과 폭을 맞춘다.
            EarlyBirdBanner(status = it, modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp))
        }
        if(isGuest) {
            Column(
                // 아래 메뉴 카드(.padding(8.dp))와 좌우 폭을 맞춘다.
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                LoginButton(
                    method = AuthMethod.Member(provider = AuthProvider.KAKAO),
                    onClick = {
                        onSocialLogin(AuthProvider.KAKAO)
                    }
                )
                LoginButton(
                    method = AuthMethod.Member(provider = AuthProvider.GOOGLE),
                    onClick = {
                        onSocialLogin(AuthProvider.GOOGLE)
                    }
                )
            }
            // 로그인하면 무엇이 좋아지는지 알려 준다(게스트에게만).
            GuestLoginBenefitsCard(
                showEarlyBird = settingState.earlyBird != null,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
            )
            // 로그인 버튼과 아래 설정 메뉴 카드가 붙어 보이지 않게 띄운다.
            Spacer(Modifier.height(12.dp))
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
        SettingCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
        ) {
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
            // 게스트에게도 보여 준다. 페이월은 로그인 없이 볼 수 있고, 결제 버튼을 누를 때만 로그인을 요구한다.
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
            // 앱 정보(오픈소스 라이선스) 바로 아래에 버전 정보 행을 둔다.
            SettingItem(
                icon = painterResource(Res.drawable.ic_paper),
                title = stringResource(Res.string.mypage_app_info),
                onClick = onNavigateToAppInfo
            )
            SettingItem(
                icon = painterResource(Res.drawable.ic_info),
                // "버전 정보 1.0.0" — 현재 설치된 버전을 숫자로 함께 보여 준다(-debug 같은 접미사는 뗀다).
                title = stringResource(Res.string.mypage_version_info) +
                    settingState.currentVersion.displayVersion().let { if (it.isEmpty()) "" else " $it" },
                trailingText = when {
                    settingState.isCheckingVersion -> stringResource(Res.string.setting_version_checking)
                    settingState.isLatestVersion -> stringResource(Res.string.setting_version_latest)
                    else -> stringResource(Res.string.setting_version_update_available)
                },
                // 업데이트가 있을 때만 스토어로 간다(ViewModel 이 최신이면 무시한다).
                onClick = { settingViewModel.sendIntent(SettingContract.Intent.OpenStorePage) },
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

/** 밑줄 친 약관 링크 텍스트. */
@Composable
private fun LegalTextLink(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyHighlight,
        textDecoration = TextDecoration.Underline,
        color = onBackground,
        modifier = Modifier
            .clickable { onClick() }
            .padding(8.dp)
    )
}

/** 설정 항목들을 묶는 둥근 카드. */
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
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            content()
        }
    }
}
/** 설정 한 줄(아이콘·제목·부제목, 오른쪽에 꺾쇠 또는 상태 텍스트). */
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

/** "1.0.0-debug" → "1.0.0". 숫자와 점으로 된 앞부분만 남긴다. */
internal fun String.displayVersion(): String =
    Regex("""^\d+(\.\d+)*""").find(trim())?.value.orEmpty()

/** 게스트 마이페이지의 "로그인하면 이런 점이 좋아요" 카드. */
@Composable
private fun GuestLoginBenefitsCard(showEarlyBird: Boolean, modifier: Modifier = Modifier) {
    val benefits = buildList {
        add(Res.drawable.ic_report to Res.string.guest_benefit_backup)
        if (showEarlyBird) add(Res.drawable.ic_check to Res.string.guest_benefit_early_bird)
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = surface.copy(alpha = 0.6f)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(Res.string.guest_benefit_title),
                style = MaterialTheme.typography.bodyHighlight,
                color = onBackground,
            )
            benefits.forEach { (icon, text) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        painter = painterResource(icon),
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(text),
                        style = MaterialTheme.typography.bodyText,
                        color = onBackground,
                    )
                }
            }
        }
    }
}
