package com.somniwave.app.ui.setting

import com.somniwave.app.platform.systemShowsClipboardConfirmation
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.material3.SnackbarHostState
import com.somniwave.app.resources.account_member_number_copied
import com.somniwave.app.resources.account_email_copied
import com.somniwave.app.resources.account_member_number_copy
import com.somniwave.app.resources.account_member_number_copy_description
import com.somniwave.app.resources.account_email_title
import com.somniwave.app.resources.account_email_guest
import com.somniwave.app.resources.account_email_copy_description
import com.somniwave.app.resources.ic_copy
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.text.AnnotatedString
import com.somniwave.app.ui.component.SleepSnackbarHost
import com.somniwave.app.ui.component.showInfo
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.IconButton
import kotlinx.coroutines.launch
import com.somniwave.app.resources.guest_benefit_backup
import com.somniwave.app.resources.guest_benefit_sync
import com.somniwave.app.resources.guest_benefit_title
import com.somniwave.app.resources.guest_last_used_provider
import com.somniwave.app.resources.guest_local_records_description
import com.somniwave.app.resources.guest_local_records_title
import com.somniwave.app.resources.early_bird_guest_desc
import com.somniwave.app.resources.early_bird_member_desc
import com.somniwave.app.ui.component.EarlyBirdBanner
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.somniwave.app.domain.model.User
import com.somniwave.app.enum_.AuthProvider
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.common_privacy_policy
import com.somniwave.app.resources.common_terms_of_service
import com.somniwave.app.resources.ic_headset
import com.somniwave.app.resources.ic_caret_right
import com.somniwave.app.resources.ic_message
import com.somniwave.app.resources.ic_paper
import com.somniwave.app.resources.ic_info
import com.somniwave.app.resources.ic_diamond
import com.somniwave.app.resources.ic_music
import androidx.compose.foundation.background
import com.somniwave.app.resources.early_bird_title
import com.somniwave.app.resources.ic_profile
import com.somniwave.app.resources.ic_moon
import com.somniwave.app.resources.mypage_account_profile
import com.somniwave.app.resources.mypage_app_info
import com.somniwave.app.resources.mypage_version_info
import com.somniwave.app.resources.setting_version_checking
import com.somniwave.app.resources.setting_version_latest
import com.somniwave.app.resources.setting_version_update_available
import com.somniwave.app.resources.mypage_contact_support
import com.somniwave.app.resources.mypage_leave_review
import com.somniwave.app.resources.mypage_premium_cancel
import com.somniwave.app.resources.mypage_premium_subscribe
import com.somniwave.app.resources.mypage_sleep_alarm_setting
import com.somniwave.app.resources.mypage_title
import com.somniwave.app.ui.auth.AuthViewModel
import com.somniwave.app.ui.component.AuthMethod
import com.somniwave.app.ui.component.LoginButton
import com.somniwave.app.ui.component.WithdrawnAccountDialog
import com.somniwave.app.ui.theme.IconSize
import com.somniwave.app.ui.theme.SleepTheme.primary
import com.somniwave.app.ui.theme.SleepTheme.surface
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.caption
import com.somniwave.app.ui.theme.title
import com.somniwave.app.ui.theme.SleepTheme
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import com.somniwave.app.ui.theme.body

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
    onWithdrawnAccountStartNew: () -> Unit = {},
    onNavigateToAppInfo: () -> Unit,
    onChatClick: () -> Unit,
    onNavigateToTerms: () -> Unit,
    onNavigateToPrivacy: () -> Unit,
) {
    val authState by authViewModel.state.collectAsState()
    val isGuest = authState.userType is User.AuthInfo.Guest
    LaunchedEffect(Unit) {
        authViewModel.sendIntent(com.somniwave.app.ui.auth.AuthContract.Intent.AccountScreenShown)
    }

    // PremiumGate 를 따른다(디버그 강제 프리미엄 포함).
    val isPremium by settingViewModel.isPremium.collectAsState()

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
    val clipboardManager = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val memberNumberCopiedMessage = stringResource(Res.string.account_member_number_copied)
    val emailCopiedMessage = stringResource(Res.string.account_email_copied)

    Box(modifier = Modifier.fillMaxSize()) {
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
            style = MaterialTheme.typography.title,
            color = SleepTheme.textPrimary,
        )
        // 24시간 얼리버드 배너는 로그인 혜택 카드보다 위 — 게스트에게는 "지금 가입하면", 회원에게는 남은 시간.
        // 구독 중이면 띄우지 않는다. 누르면 페이월로 간다.
        settingState.earlyBird?.takeIf { !isPremium }?.let { offer ->
            val title = stringResource(Res.string.early_bird_title)
            EarlyBirdBanner(
                offer = offer,
                title = { title },
                onExpired = { settingViewModel.sendIntent(SettingContract.Intent.EarlyBirdExpired) },
                onClick = { settingViewModel.sendIntent(SettingContract.Intent.ClickSubscribe) },
                // 아래 카드·소셜 로그인 버튼 묶음(가로 8dp 안쪽)과 폭을 맞춘다.
                modifier = Modifier.padding(horizontal = 8.dp).padding(top = 8.dp),
            )
        }
        // 게스트에게만 "로그인하면 이런 점이 좋아요" 카드를 보여 준다(닉네임 기능은 12-07 제거).
        if (isGuest) {
            SettingCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(top = 8.dp)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    GuestLoginBenefits(localSleepRecordCount = authState.localSleepRecordCount)
                }
            }
        }
        if(isGuest) {
            Column(
                // 아래 메뉴 카드(.padding(8.dp))와 좌우 폭을 맞춘다. 위 혜택 카드와는 16dp 띄운다.
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(top = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                LoginButton(
                    method = AuthMethod.Member(provider = AuthProvider.KAKAO),
                    onClick = { onSocialLogin(AuthProvider.KAKAO) },
                )
                LoginButton(
                    method = AuthMethod.Member(provider = AuthProvider.GOOGLE),
                    onClick = { onSocialLogin(AuthProvider.GOOGLE) },
                )
            }
            // 로그인 버튼과 아래 설정 메뉴 카드가 붙어 보이지 않게 띄운다.
            Spacer(Modifier.height(12.dp))
            authState.withdrawnAccountMessage?.let { message ->
                WithdrawnAccountDialog(
                    type = authState.withdrawnAccountType,
                    message = message,
                    onDismiss = onWithdrawnAccountDismiss,
                    onRestore = onWithdrawnAccountRestore,
                    onStartNew = onWithdrawnAccountStartNew,
                    onEmergencySupport = onChatClick,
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
                icon = painterResource(Res.drawable.ic_moon),
                title = stringResource(Res.string.mypage_sleep_alarm_setting),
                onClick = onNavigateToSleepSetting
            )
            // 게스트에게도 보여 준다. 페이월은 로그인 없이 볼 수 있고, 결제 버튼을 누를 때만 로그인을 요구한다.
            SettingItem(
                icon = painterResource(Res.drawable.ic_diamond),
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
                icon = painterResource(Res.drawable.ic_message),
                title = stringResource(Res.string.mypage_leave_review),
                onClick = {
                    settingViewModel.sendIntent(SettingContract.Intent.ClickReview)
                }
            )
            SettingItem(
                icon = painterResource(Res.drawable.ic_headset),
                title = stringResource(Res.string.mypage_contact_support),
                onClick = onChatClick
            )
            // 버전 정보는 앱 정보 화면 위쪽으로 옮겼다(오픈소스 라이선스와 한 화면).
            SettingItem(
                icon = painterResource(Res.drawable.ic_info),
                title = stringResource(Res.string.mypage_app_info),
                onClick = onNavigateToAppInfo
            )
            // 카카오톡 채널 문의용 회원번호. 게스트는 기기에서 만든 번호를 쓴다.
            val memberNumber = if (isGuest) authState.guestMemberNumber else authState.memberNumber
            memberNumber?.let { number ->
                CopyableInfoRow(
                    title = stringResource(Res.string.account_member_number_copy),
                    value = number,
                    copyDescription = stringResource(Res.string.account_member_number_copy_description),
                    onCopy = {
                        clipboardManager.setText(AnnotatedString(number))
                        if (!systemShowsClipboardConfirmation) {
                            coroutineScope.launch { snackbarHostState.showInfo(memberNumberCopiedMessage) }
                        }
                    },
                )
            }
            // 이메일: 게스트는 안내 문구만, 회원은 가입 이메일과 복사 버튼.
            val memberEmail = (authState.userType as? User.AuthInfo.Member)?.memberEmail?.takeIf { it.isNotBlank() }
            if (isGuest) {
                CopyableInfoRow(
                    title = stringResource(Res.string.account_email_title),
                    value = stringResource(Res.string.account_email_guest),
                    copyDescription = null,
                    onCopy = null,
                )
            } else if (memberEmail != null) {
                CopyableInfoRow(
                    title = stringResource(Res.string.account_email_title),
                    value = memberEmail,
                    copyDescription = stringResource(Res.string.account_email_copy_description),
                    onCopy = {
                        clipboardManager.setText(AnnotatedString(memberEmail))
                        if (!systemShowsClipboardConfirmation) {
                            coroutineScope.launch { snackbarHostState.showInfo(emailCopiedMessage) }
                        }
                    },
                )
            }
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
    SleepSnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
    )
    }
}

/**
 * 제목 + 값 + (있으면) 복사 버튼 한 줄. [onCopy] 가 null 이면 복사 버튼 없이 값만 보여 준다(게스트 이메일 안내).
 * 앞쪽은 아이콘 있는 메뉴 행의 제목과 맞춘다.
 */
@Composable
internal fun CopyableInfoRow(
    title: String,
    value: String,
    copyDescription: String?,
    onCopy: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(start = 8.dp + IconSize.Default + 12.dp, end = if (onCopy == null) 16.dp else 0.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.body,
            color = SleepTheme.textPrimary,
        )
        // 긴 이메일은 제목 오른쪽 남는 폭 안에서 말줄임한다.
        Text(
            text = value,
            style = MaterialTheme.typography.body,
            color = SleepTheme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f).padding(start = 12.dp),
        )
        if (onCopy != null) {
            IconButton(onClick = onCopy) {
                Icon(
                    painter = painterResource(Res.drawable.ic_copy),
                    contentDescription = copyDescription,
                    tint = SleepTheme.primary,
                    modifier = Modifier.size(IconSize.Default),
                )
            }
        }
    }
}

/** 밑줄 친 약관 링크 텍스트. */
@Composable
private fun LegalTextLink(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        style = MaterialTheme.typography.body,
        textDecoration = TextDecoration.Underline,
        color = SleepTheme.textSecondary,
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
            containerColor = surface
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
    /** 왼쪽 아이콘 색. 데이터 초기화처럼 위험한 동작은 warning 으로 준다. */
    iconTint: Color = primary,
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
                    tint = iconTint,
                    modifier = Modifier.size(IconSize.Default)
                )

                Spacer(Modifier.width(12.dp))
            }

            Column {

                Text(
                    text = title,
                    style = MaterialTheme.typography.body,
                    color = SleepTheme.textPrimary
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
                tint = SleepTheme.iconSecondary,
                modifier = Modifier.size(IconSize.Default)
            )
        }
    }
}

/** "1.0.0-debug" → "1.0.0". 숫자와 점으로 된 앞부분만 남긴다. */
internal fun String.displayVersion(): String =
    Regex("""^\d+(\.\d+)*""").find(trim())?.value.orEmpty()

/** 게스트 마이페이지 맨 위 카드의 "로그인하면 이런 점이 좋아요" 내용. */
@Composable
private fun GuestLoginBenefits(localSleepRecordCount: Int) {
    val benefits = listOf(
        Res.drawable.ic_paper to Res.string.guest_benefit_backup,
        Res.drawable.ic_diamond to Res.string.guest_benefit_sync,
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (localSleepRecordCount > 0) {
            Text(
                text = stringResource(Res.string.guest_local_records_title, localSleepRecordCount),
                style = MaterialTheme.typography.body,
                color = SleepTheme.textPrimary,
            )
            Text(
                text = stringResource(Res.string.guest_local_records_description),
                style = MaterialTheme.typography.caption,
                color = SleepTheme.textSecondary,
            )
        }
        Text(
            text = stringResource(Res.string.guest_benefit_title),
            style = MaterialTheme.typography.body,
            color = SleepTheme.textPrimary,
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
                    modifier = Modifier.size(IconSize.Default),
                )
                Text(
                    text = stringResource(text),
                    style = MaterialTheme.typography.body,
                    color = SleepTheme.textSecondary,
                )
            }
        }
    }
}


