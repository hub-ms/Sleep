package com.somniwave.app.ui.onboarding

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.somniwave.app.resources.ic_eye
import com.somniwave.app.resources.ic_eye_off
import com.somniwave.app.resources.reviewer_login_hide_password
import com.somniwave.app.resources.reviewer_login_show_password
import com.somniwave.app.ui.theme.IconSize
import org.jetbrains.compose.resources.painterResource
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.common_cancel
import com.somniwave.app.resources.reviewer_login_confirm
import com.somniwave.app.resources.reviewer_login_email
import com.somniwave.app.resources.reviewer_login_message
import com.somniwave.app.resources.reviewer_login_password
import com.somniwave.app.resources.reviewer_login_title
import com.somniwave.app.ui.auth.AuthContract
import com.somniwave.app.ui.component.CustomDialog
import com.somniwave.app.ui.component.DialogAction
import com.somniwave.app.ui.component.DialogEmphasis
import com.somniwave.app.ui.component.LoadingIndicator
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.caption
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.unit.dp

/**
 * 짧은 시간 안에 탭이 [requiredTaps] 번 이어졌는지 센다. 탭 사이가 [windowMillis] 보다 벌어지면 처음부터 다시 센다.
 * 화면 코드와 떼어 둔 순수 로직이라 단위 테스트한다.
 */
class TapCounter(
    private val requiredTaps: Int = 3,
    private val windowMillis: Long = 1_500L,
) {
    private var count = 0
    private var firstTapAt = 0L

    /** 탭 하나를 기록한다. 이번 탭으로 목표 횟수를 채웠으면 true 를 돌려주고 다시 0부터 센다. */
    fun onTap(nowMillis: Long): Boolean {
        if (count == 0 || nowMillis - firstTapAt > windowMillis) {
            count = 0
            firstTapAt = nowMillis
        }
        count++
        if (count >= requiredTaps) {
            count = 0
            return true
        }
        return false
    }
}

/**
 * 화면의 비상호작용 영역을 빠르게 3번 탭하면 [onTriggered] 를 부른다.
 * 하위 버튼·링크·입력란이 소비한 탭은 세지 않는다. 사용 가능 여부는 ViewModel이 서버에 확인한다.
 */
fun Modifier.reviewerTripleTap(enabled: Boolean, onTriggered: () -> Unit): Modifier =
    if (!enabled) {
        this
    } else {
        this.pointerInput(Unit) {
            val counter = TapCounter()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                var consumedByChild = down.isConsumed
                var stillPressed = true
                while (stillPressed) {
                    val event = awaitPointerEvent(PointerEventPass.Final)
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change == null) {
                        stillPressed = false
                    } else {
                        if (change.isConsumed) consumedByChild = true
                        stillPressed = change.pressed
                    }
                }
                if (!consumedByChild && counter.onTap(down.uptimeMillis)) onTriggered()
            }
        }
    }

/**
 * 온보딩 화면을 감싸 심사관 로그인(3번 탭 → 이메일·비밀번호 팝업)을 붙인다.
 *
 * 로그인하지 않은 사용자만 탭을 감지하며, 서버 플래그가 켜져 있을 때만 팝업을 연다.
 * 이메일·비밀번호는 앱에 들어 있지 않다. 심사관이 Play Console 안내를 보고 입력하고, 서버가 Firebase 로 확인한다.
 */
@Composable
fun ReviewerLoginHost(
    authState: AuthContract.State,
    onIntent: (AuthContract.Intent) -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .reviewerTripleTap(enabled = !authState.isAuthenticated) {
                onIntent(AuthContract.Intent.ReviewerLoginTriggered)
            },
    ) {
        content()
        if (authState.isReviewerLoginDialogVisible) {
            ReviewerLoginDialog(
                isLoading = authState.isReviewerLoginLoading,
                error = authState.reviewerLoginError,
                onSubmit = { email, password -> onIntent(AuthContract.Intent.ReviewerLoginSubmitted(email, password)) },
                onDismiss = { onIntent(AuthContract.Intent.ReviewerLoginDismissed) },
            )
        }
    }
}

/** 심사관 이메일·비밀번호 입력 팝업. 비밀번호는 화면 회전에도 남기지 않는다(rememberSaveable 쓰지 않음). */
@Composable
private fun ReviewerLoginDialog(
    isLoading: Boolean,
    error: String?,
    onSubmit: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = SleepTheme.textPrimary,
        unfocusedTextColor = SleepTheme.textPrimary,
        focusedBorderColor = SleepTheme.primary,
        unfocusedBorderColor = SleepTheme.textTertiary,
        focusedLabelColor = SleepTheme.primary,
        unfocusedLabelColor = SleepTheme.textTertiary,
        cursorColor = SleepTheme.primary,
        focusedContainerColor = SleepTheme.surface,
        unfocusedContainerColor = SleepTheme.surface,
    )

    CustomDialog(
        onDismissRequest = { if (!isLoading) onDismiss() },
        title = stringResource(Res.string.reviewer_login_title),
        message = stringResource(Res.string.reviewer_login_message),
        confirm = DialogAction(
            text = stringResource(Res.string.reviewer_login_confirm),
            onClick = { if (!isLoading) onSubmit(email, password) },
            emphasis = DialogEmphasis.Filled,
        ),
        dismiss = DialogAction(
            text = stringResource(Res.string.common_cancel),
            onClick = { if (!isLoading) onDismiss() },
        ),
        dismissible = !isLoading,
    ) {
        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(Res.string.reviewer_login_email), style = MaterialTheme.typography.caption) },
            textStyle = MaterialTheme.typography.body,
            singleLine = true,
            enabled = !isLoading,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
            colors = fieldColors,
        )
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(Res.string.reviewer_login_password), style = MaterialTheme.typography.caption) },
            textStyle = MaterialTheme.typography.body,
            singleLine = true,
            enabled = !isLoading,
            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { passwordVisible = !passwordVisible }, enabled = !isLoading) {
                    Icon(
                        painter = painterResource(if (passwordVisible) Res.drawable.ic_eye_off else Res.drawable.ic_eye),
                        contentDescription = stringResource(
                            if (passwordVisible) Res.string.reviewer_login_hide_password else Res.string.reviewer_login_show_password
                        ),
                        tint = SleepTheme.textSecondary,
                        modifier = Modifier.size(IconSize.Default),
                    )
                }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            colors = fieldColors,
        )
        if (isLoading) {
            LoadingIndicator(size = 32.dp)
        }
        if (error != null) {
            Text(text = error, style = MaterialTheme.typography.caption, color = SleepTheme.error)
        }
    }
}
