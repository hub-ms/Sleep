package com.soundsleeper.app.ui.onboarding

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.time.TimeSource
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.auth_restore_account
import com.soundsleeper.app.resources.auth_unusable_account_title
import com.soundsleeper.app.resources.auth_withdrawn_title
import com.soundsleeper.app.resources.common_cancel
import com.soundsleeper.app.resources.common_confirm_short
import org.jetbrains.compose.resources.stringResource
import com.soundsleeper.app.enum_.AuthProvider
import com.soundsleeper.app.ui.auth.AuthContract
import com.soundsleeper.app.ui.component.CustomDialog
import com.soundsleeper.app.ui.component.DialogAction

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
 *
 * [onTripleTap] 이 있으면 버튼이 아닌 빈 곳을 연속 3번 탭할 때 호출한다(스토어 심사 계정 로그인).
 * 버튼은 탭을 스스로 소비하므로 버튼 위 탭은 세지 않는다 — 소셜 로그인이 같이 눌리지 않는다.
 */
@Composable
fun SignUpContent(
    authState: AuthContract.State,
    onGuestLogin: () -> Unit,
    onSocialLogin: (AuthProvider) -> Unit,
    onNavigateToTerms: () -> Unit,
    onNavigateToPrivacy: () -> Unit,
    onWithdrawnAccountRestore: () -> Unit,
    onWithdrawnAccountDismiss: () -> Unit,
    onMessageShown: () -> Unit = {},
    onTripleTap: (() -> Unit)? = null,
) {
    val snackbarHostState = remember { SnackbarHostState() }

    // 로그인 실패(취소/네트워크 오류 등)가 authState.message 로 오는데, 예전에는 이 화면이
    // 그걸 전혀 그리지 않아서 버튼을 눌러도 실패했다는 걸 알 방법이 없었다.
    LaunchedEffect(authState.message) {
        authState.message?.let {
            snackbarHostState.showSnackbar(it)
            onMessageShown()
        }
    }

    val currentOnTripleTap by rememberUpdatedState(onTripleTap)
    val currentIsLoading by rememberUpdatedState(authState.isLoading)
    val tripleTapDetector = remember { TripleTapDetector() }
    val tapClockOrigin = remember { TimeSource.Monotonic.markNow() }
    val tripleTapModifier = if (onTripleTap != null) {
        Modifier.pointerInput(Unit) {
            detectTapGestures(
                onTap = {
                    if (currentIsLoading) {
                        tripleTapDetector.reset()
                        return@detectTapGestures
                    }
                    if (tripleTapDetector.onTap(tapClockOrigin.elapsedNow().inWholeMilliseconds)) {
                        currentOnTripleTap?.invoke()
                    }
                },
            )
        }
    } else {
        Modifier
    }

    Box(modifier = Modifier.fillMaxSize().then(tripleTapModifier)) {
        OnboardingBackground()
        Column(
            modifier = Modifier
                .systemBarsPadding()
                .fillMaxSize(),
        ) {
            AuthActions(
                modifier = Modifier.fillMaxSize(),
                onGuestLogin = onGuestLogin,
                onSocialLogin = onSocialLogin,
                onNavigateToTerms = onNavigateToTerms,
                onNavigateToPrivacy = onNavigateToPrivacy,
                isLoading = authState.isLoading,
            )
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
        authState.withdrawnAccountMessage?.let { message ->
            // 복구 가능하면 "복구하기 / 취소" 두 갈래, 지났으면 "확인" 하나뿐이다.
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
}
