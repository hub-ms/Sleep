package com.somniwave.app.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.auth_new_start_confirm
import com.somniwave.app.resources.auth_withdrawn_emergency_link
import com.somniwave.app.resources.auth_withdrawn_restore_action
import com.somniwave.app.resources.auth_withdrawn_title_7days
import com.somniwave.app.resources.auth_withdrawn_title_8_30days
import com.somniwave.app.resources.auth_withdrawn_title_after_30days
import com.somniwave.app.resources.common_close
import com.somniwave.app.resources.common_confirm_short
import com.somniwave.app.resources.common_cancel
import com.somniwave.app.ui.auth.WithdrawnAccountType
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.caption
import org.jetbrains.compose.resources.stringResource

@Composable
fun WithdrawnAccountDialog(
    type: WithdrawnAccountType,
    message: String,
    onDismiss: () -> Unit,
    onRestore: () -> Unit,
    onStartNew: () -> Unit,
    onEmergencySupport: () -> Unit,
) {
    val title = when (type) {
        WithdrawnAccountType.WITHIN_7_DAYS -> stringResource(Res.string.auth_withdrawn_title_7days)
        WithdrawnAccountType.BETWEEN_8_AND_30_DAYS -> stringResource(Res.string.auth_withdrawn_title_8_30days)
        WithdrawnAccountType.AFTER_30_DAYS -> stringResource(Res.string.auth_withdrawn_title_after_30days)
    }
    val confirm = when (type) {
        WithdrawnAccountType.WITHIN_7_DAYS -> DialogAction(
            text = stringResource(Res.string.common_confirm_short),
            onClick = onDismiss,
        )
        WithdrawnAccountType.BETWEEN_8_AND_30_DAYS -> DialogAction(
            text = stringResource(Res.string.auth_withdrawn_restore_action),
            onClick = onRestore,
        )
        WithdrawnAccountType.AFTER_30_DAYS -> DialogAction(
            text = stringResource(Res.string.auth_new_start_confirm),
            onClick = onStartNew,
        )
    }
    val dismiss = when (type) {
        WithdrawnAccountType.WITHIN_7_DAYS -> null
        WithdrawnAccountType.BETWEEN_8_AND_30_DAYS -> DialogAction(
            text = stringResource(Res.string.common_cancel),
            onClick = onDismiss,
        )
        WithdrawnAccountType.AFTER_30_DAYS -> DialogAction(
            text = stringResource(Res.string.common_close),
            onClick = onDismiss,
        )
    }

    CustomDialog(
        onDismissRequest = onDismiss,
        title = title,
        // 서버/인증 SDK가 반환한 영어 오류 원문은 사용자에게 그대로 노출하지 않는다.
        message = friendlyUserMessage(message),
        confirm = confirm,
        dismiss = dismiss,
        content = if (type == WithdrawnAccountType.WITHIN_7_DAYS) {
            {
                Text(
                    text = stringResource(Res.string.auth_withdrawn_emergency_link),
                    style = MaterialTheme.typography.caption.copy(
                        textDecoration = TextDecoration.Underline,
                    ),
                    color = SleepTheme.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.clickable(onClick = onEmergencySupport),
                )
            }
        } else {
            null
        },
    )
}
