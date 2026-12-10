package com.somniwave.app.ui.onboarding

import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import com.somniwave.app.ui.setting.SettingCard
import com.somniwave.app.ui.setting.GuestLoginBenefits
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import com.somniwave.app.ui.component.SleepSnackbarHost
import com.somniwave.app.ui.component.showError
import com.somniwave.app.ui.component.showInfo
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.somniwave.app.resources.Res
import org.jetbrains.compose.resources.stringResource
import com.somniwave.app.enum_.AuthProvider
import com.somniwave.app.ui.auth.AuthContract
import com.somniwave.app.ui.component.WithdrawnAccountDialog

/**
 * 가입/로그인 화면.
 *
 * 예전에는 가치 제안 페이저의 마지막 장에 로그인 블록이 얹혀 있었다. 설문이 사이에 들어오면서
 * 독립 화면으로 떼어냈다.
 *
 * 이 화면은 상태를 받는다. 예전 온보딩은 람다 세 개만 받아서, 로그인 실패 메시지가
 * ViewModel 에 쌓여도 사용자에게는 아무것도 보이지 않았다.
 *
 * 한때 위쪽 절반에 설문 결과(동물 유형) 카드를 띄웠지만 그 기능은 제품에서 빠졌다.
 * 지금은 로그인 블록이 화면을 다 쓴다.
 */
@OptIn(ExperimentalStdlibApi::class)
@Composable
fun SignUpContent(
    authState: AuthContract.State,
    onGuestLogin: () -> Unit,
    onSocialLogin: (AuthProvider) -> Unit,
    onNavigateToTerms: () -> Unit,
    onNavigateToPrivacy: () -> Unit,
    onWithdrawnAccountRestore: () -> Unit,
    onWithdrawnAccountDismiss: () -> Unit,
    onWithdrawnAccountStartNew: () -> Unit = {},
    onWithdrawnAccountSupport: () -> Unit = {},
    onMessageShown: () -> Unit = {},
) {
    val snackbarHostState = remember { SnackbarHostState() }

    // 로그인 실패(취소/네트워크 오류 등)가 authState.message 로 오는데, 예전에는 이 화면이
    // 그걸 전혀 그리지 않아서 버튼을 눌러도 실패했다는 걸 알 방법이 없었다.
    LaunchedEffect(authState.message) {
        authState.message?.let {
            if (authState.isMessageInfo) snackbarHostState.showInfo(it) else snackbarHostState.showError(it)
            onMessageShown()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        OnboardingBackground()
        Column(
            modifier = Modifier
                .systemBarsPadding()
                .fillMaxSize(),
        ) {
            // 로그인하면 무엇이 좋은지 먼저 보여 준다(마이페이지 로그인 화면과 같은 블록).
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                SettingCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        GuestLoginBenefits(localSleepRecordCount = 0)
                    }
                }
            }
            AuthActions(
                modifier = Modifier.fillMaxWidth(),
                onGuestLogin = onGuestLogin,
                onSocialLogin = onSocialLogin,
                onNavigateToTerms = onNavigateToTerms,
                onNavigateToPrivacy = onNavigateToPrivacy,
                isLoading = authState.isLoading,
            )
        }
        SleepSnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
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
