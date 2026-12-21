package com.somniwave.app.ui.setting

import com.somniwave.app.platform.PlatformBackHandler

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.somniwave.app.enum_.AuthProvider
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.guest_benefit_backup
import com.somniwave.app.resources.guest_benefit_sync
import com.somniwave.app.resources.guest_benefit_title
import com.somniwave.app.resources.guest_local_records_description
import com.somniwave.app.resources.guest_local_records_empty_title
import com.somniwave.app.resources.guest_local_records_title
import com.somniwave.app.resources.ic_diamond
import com.somniwave.app.resources.ic_paper
import com.somniwave.app.resources.login_backup_cta
import com.somniwave.app.resources.login_benefits_screen_title
import com.somniwave.app.resources.login_brand_tagline
import com.somniwave.app.resources.login_exit_warning_message
import com.somniwave.app.resources.login_exit_warning_title
import com.somniwave.app.resources.login_exit_without_backup
import com.somniwave.app.resources.login_recent_badge
import com.somniwave.app.resources.logo_moon
import com.somniwave.app.resources.logo_wave
import com.somniwave.app.ui.auth.AuthContract
import com.somniwave.app.ui.component.AuthMethod
import com.somniwave.app.ui.component.CustomDialog
import com.somniwave.app.ui.component.DialogAction
import com.somniwave.app.ui.component.DialogEmphasis
import com.somniwave.app.ui.component.LoadingIndicator
import com.somniwave.app.ui.component.LoginButton
import com.somniwave.app.ui.component.PillBadge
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
import com.somniwave.app.ui.theme.title
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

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
    var showExitWarning by remember { mutableStateOf(false) }
    PlatformBackHandler(enabled = true) { showExitWarning = true }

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
            ScreenTopBar(
                title = stringResource(Res.string.login_benefits_screen_title),
                onBackClick = { showExitWarning = true },
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SettingCard(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        GuestLoginBenefits(localSleepRecordCount = authState.localSleepRecordCount)
                    }
                }
                Box(
                    modifier = Modifier
                        .size(160.dp)
                        .align(Alignment.CenterHorizontally),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(Res.drawable.logo_moon),
                        contentDescription = null,
                        modifier = Modifier.size(160.dp),
                        contentScale = ContentScale.Fit,
                    )
                    Image(
                        painter = painterResource(Res.drawable.logo_wave),
                        contentDescription = null,
                        modifier = Modifier.size(160.dp),
                        contentScale = ContentScale.Fit,
                    )
                }
                Text(
                    text = stringResource(Res.string.login_brand_tagline),
                    style = MaterialTheme.typography.title,
                    color = SleepTheme.textPrimary,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
            // LoginBenefitsScreen.kt 하단 버튼 영역 수정본
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                LoginButton(
                    method = AuthMethod.Member(provider = AuthProvider.KAKAO),
                    enabled = !authState.isLoading,
                    showRecentBadge = authState.lastUsedProvider == AuthProvider.KAKAO,
                    onClick = { onSocialLogin(AuthProvider.KAKAO) },
                )
                LoginButton(
                    method = AuthMethod.Member(provider = AuthProvider.GOOGLE),
                    enabled = !authState.isLoading,
                    showRecentBadge = authState.lastUsedProvider == AuthProvider.GOOGLE,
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
        if (showExitWarning) {
            CustomDialog(
                onDismissRequest = { showExitWarning = false },
                title = stringResource(Res.string.login_exit_warning_title),
                message = stringResource(Res.string.login_exit_warning_message),
                confirm = DialogAction(
                    text = stringResource(Res.string.login_backup_cta),
                    emphasis = DialogEmphasis.Filled,
                    onClick = { showExitWarning = false },
                ),
                dismiss = DialogAction(
                    text = stringResource(Res.string.login_exit_without_backup),
                    onClick = {
                        showExitWarning = false
                        onBackClick()
                    },
                ),
            )
        }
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

@Composable
internal fun GuestLoginBenefits(localSleepRecordCount: Int) {
    val benefits = listOf(
        Res.drawable.ic_paper to Res.string.guest_benefit_backup,
        Res.drawable.ic_diamond to Res.string.guest_benefit_sync,
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = if (localSleepRecordCount > 0) {
                stringResource(Res.string.guest_local_records_title, localSleepRecordCount)
            } else {
                stringResource(Res.string.guest_local_records_empty_title)
            },
            style = MaterialTheme.typography.title,
            color = SleepTheme.textPrimary,
        )
        if (localSleepRecordCount > 0) {
            Text(
                text = stringResource(Res.string.guest_local_records_description),
                style = MaterialTheme.typography.caption,
                color = SleepTheme.textSecondary,
            )
        }
        Text(
            text = stringResource(Res.string.guest_benefit_title),
            style = MaterialTheme.typography.title.copy(fontWeight = FontWeight.Bold),
            color = SleepTheme.textPrimary,
        )
        benefits.forEach { (icon, text) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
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
