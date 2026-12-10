package com.somniwave.app.ui.setting

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.somniwave.app.enum_.AuthProvider
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.guest_benefit_backup
import com.somniwave.app.resources.guest_benefit_restore
import com.somniwave.app.resources.guest_benefit_sync
import com.somniwave.app.resources.guest_benefit_title
import com.somniwave.app.resources.guest_local_records_description
import com.somniwave.app.resources.guest_local_records_title
import com.somniwave.app.resources.ic_calendar
import com.somniwave.app.resources.ic_diamond
import com.somniwave.app.resources.ic_paper
import com.somniwave.app.resources.login_benefits_screen_title
import com.somniwave.app.ui.auth.AuthContract
import com.somniwave.app.ui.component.AuthMethod
import com.somniwave.app.ui.component.LoadingIndicator
import com.somniwave.app.ui.component.LoginButton
import com.somniwave.app.ui.component.ScreenTopBar
import com.somniwave.app.ui.component.SleepSnackbarHost
import com.somniwave.app.ui.component.WithdrawnAccountDialog
import com.somniwave.app.ui.component.showError
import com.somniwave.app.ui.component.showInfo
import com.somniwave.app.ui.onboarding.TermsNotice
import com.somniwave.app.ui.theme.IconSize
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.caption
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * 로그인 혜택 + 카카오·구글 로그인 버튼 화면(12-10 마이페이지에서 분리).
 *
 * 예전에는 마이페이지 맨 위에 혜택 카드와 로그인 버튼이 함께 있어 메뉴가 아래로 밀렸다.
 * 마이페이지에는 진입 항목 하나만 두고, 이 화면에서 왜 로그인해야 하는지와 로그인 수단을 함께 보여 준다.
 */
@OptIn(ExperimentalStdlibApi::class)
@Composable
fun LoginBenefitsContent(
    authState: AuthContract.State,
    onSocialLogin: (AuthProvider) -> Unit,
    onNavigateToTerms: () -> Unit,
    onNavigateToPrivacy: () -> Unit,
    onBackClick: () -> Unit,
    onMessageShown: () -> Unit = {},
    onWithdrawnAccountRestore: () -> Unit = {},
    onWithdrawnAccountDismiss: () -> Unit = {},
    onWithdrawnAccountStartNew: () -> Unit = {},
    onWithdrawnAccountSupport: () -> Unit = {},
) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(authState.message) {
        authState.message?.let {
            if (authState.isMessageInfo) snackbarHostState.showInfo(it) else snackbarHostState.showError(it)
            onMessageShown()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SleepTheme.background)
            .windowInsetsPadding(WindowInsets.systemBars),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            ScreenTopBar(title = stringResource(Res.string.login_benefits_screen_title), onBackClick = onBackClick)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                SettingCard(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        GuestLoginBenefits(localSleepRecordCount = authState.localSleepRecordCount)
                    }
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                LoginButton(
                    method = AuthMethod.Member(provider = AuthProvider.KAKAO),
                    enabled = !authState.isLoading,
                    onClick = { onSocialLogin(AuthProvider.KAKAO) },
                )
                LoginButton(
                    method = AuthMethod.Member(provider = AuthProvider.GOOGLE),
                    enabled = !authState.isLoading,
                    onClick = { onSocialLogin(AuthProvider.GOOGLE) },
                )
                if (authState.isLoading) {
                    LoadingIndicator(size = 24.dp)
                } else {
                    Spacer(Modifier.height(24.dp))
                }
                TermsNotice(onNavigateToTerms = onNavigateToTerms, onNavigateToPrivacy = onNavigateToPrivacy)
            }
        }
        SleepSnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
        )
        authState.withdrawnAccountMessage?.let { message ->
            WithdrawnAccountDialog(
                type = authState.withdrawnAccountType,
                message = message,
                onDismiss = onWithdrawnAccountDismiss,
                onRestore = onWithdrawnAccountRestore,
                onStartNew = onWithdrawnAccountStartNew,
                onEmergencySupport = onWithdrawnAccountSupport,
            )
        }
    }
}

/** 로그인 혜택 목록. 로컬 기록이 있으면 사라질 수 있다는 안내를 먼저 보여 준다. */
@Composable
internal fun GuestLoginBenefits(localSleepRecordCount: Int) {
    val benefits = listOf(
        Res.drawable.ic_paper to Res.string.guest_benefit_backup,
        Res.drawable.ic_calendar to Res.string.guest_benefit_restore,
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
                    tint = SleepTheme.primary,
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
