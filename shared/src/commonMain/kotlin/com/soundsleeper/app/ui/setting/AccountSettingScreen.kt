@file:OptIn(ExperimentalStdlibApi::class)

package com.soundsleeper.app.ui.setting

import kotlin.time.Clock
import kotlinx.datetime.todayIn
import kotlinx.datetime.plus
import kotlinx.datetime.minus
import kotlinx.datetime.TimeZone
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import com.soundsleeper.app.util.DateTimeUtil
import com.soundsleeper.app.resources.ic_caret_right
import com.soundsleeper.app.resources.ic_caret_left
import com.soundsleeper.app.ui.component.MonthCalendarGrid
import com.soundsleeper.app.ui.theme.IconSize
import com.soundsleeper.app.resources.auth_reset_data_failed_title
import com.soundsleeper.app.resources.account_nickname_update_failed_title
import com.soundsleeper.app.resources.common_retry
import com.soundsleeper.app.resources.account_withdraw_loss_info_notice
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.mutableStateListOf
import com.soundsleeper.app.resources.account_withdraw_other_hint
import com.soundsleeper.app.resources.account_withdraw_loss_info_item_report
import com.soundsleeper.app.resources.account_withdraw_loss_info_item_music
import com.soundsleeper.app.resources.account_withdraw_loss_info_item_alarm
import com.soundsleeper.app.resources.account_withdraw_loss_info_item_account
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import com.soundsleeper.app.resources.account_nickname_edit
import com.soundsleeper.app.resources.account_nickname_save
import com.soundsleeper.app.resources.account_streak_format
import com.soundsleeper.app.resources.account_streak_none
import com.soundsleeper.app.resources.ic_check
import com.soundsleeper.app.resources.ic_edit
import com.soundsleeper.app.resources.ic_flame
import com.soundsleeper.app.resources.account_nickname_length_error
import com.soundsleeper.app.resources.account_nickname_rule_guide
import com.soundsleeper.app.resources.account_default_nickname

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.soundsleeper.app.domain.model.User
import com.soundsleeper.app.enum_.AuthProvider
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.report_calendar_next_month
import com.soundsleeper.app.resources.report_calendar_prev_month
import com.soundsleeper.app.resources.auth_restore_account
import com.soundsleeper.app.resources.auth_unusable_account_title
import com.soundsleeper.app.resources.auth_withdrawn_title
import com.soundsleeper.app.resources.common_cancel
import com.soundsleeper.app.resources.common_confirm_short
import com.soundsleeper.app.ui.component.CustomDialog
import com.soundsleeper.app.ui.component.DialogAction
import com.soundsleeper.app.ui.component.LoadingIndicator
import com.soundsleeper.app.resources.account_connect
import com.soundsleeper.app.resources.account_connect_other_method
import com.soundsleeper.app.resources.account_disconnect
import com.soundsleeper.app.resources.account_disconnect_blocked_message
import com.soundsleeper.app.resources.account_disconnect_blocked_title
import com.soundsleeper.app.resources.account_logout
import com.soundsleeper.app.resources.account_reset_data
import com.soundsleeper.app.resources.account_reset_data_action
import com.soundsleeper.app.resources.account_reset_data_confirm_message
import com.soundsleeper.app.resources.account_reset_data_confirm_title
import com.soundsleeper.app.resources.account_withdraw
import com.soundsleeper.app.resources.account_withdraw_accuracy_action
import com.soundsleeper.app.resources.account_withdraw_confirm_subtitle
import com.soundsleeper.app.resources.account_withdraw_confirm_title
import com.soundsleeper.app.resources.account_withdraw_content_action
import com.soundsleeper.app.resources.account_withdraw_continue
import com.soundsleeper.app.resources.account_withdraw_final
import com.soundsleeper.app.resources.account_withdraw_immediate_warning
import com.soundsleeper.app.resources.account_withdraw_other_action
import com.soundsleeper.app.resources.account_withdraw_privacy_action
import com.soundsleeper.app.resources.account_withdraw_reason_accuracy
import com.soundsleeper.app.resources.account_withdraw_reason_battery
import com.soundsleeper.app.resources.account_withdraw_reason_content
import com.soundsleeper.app.resources.account_withdraw_reason_other
import com.soundsleeper.app.resources.account_withdraw_reason_privacy
import com.soundsleeper.app.resources.account_withdraw_reason_title
import com.soundsleeper.app.resources.account_withdraw_solution_accuracy
import com.soundsleeper.app.resources.account_withdraw_solution_battery
import com.soundsleeper.app.resources.account_withdraw_solution_content
import com.soundsleeper.app.resources.account_withdraw_solution_other
import com.soundsleeper.app.resources.account_withdraw_solution_privacy
import com.soundsleeper.app.resources.auth_provider_google
import com.soundsleeper.app.resources.auth_provider_kakao
import com.soundsleeper.app.resources.common_close
import com.soundsleeper.app.resources.ic_google
import com.soundsleeper.app.resources.ic_kakao
import com.soundsleeper.app.resources.ic_paper
import com.soundsleeper.app.ui.auth.AuthContract
import com.soundsleeper.app.ui.component.ScreenTopBar
import com.soundsleeper.app.ui.component.LargeSelectableCardHeight
import com.soundsleeper.app.ui.component.SelectableCard
import com.soundsleeper.app.ui.theme.SleepTheme.background
import com.soundsleeper.app.ui.theme.SleepTheme.onBackground
import com.soundsleeper.app.ui.theme.SleepTheme.onPrimary
import com.soundsleeper.app.ui.theme.SleepTheme.primary
import com.soundsleeper.app.ui.theme.SleepTheme.surface
import com.soundsleeper.app.ui.theme.SleepTheme.warning
import com.soundsleeper.app.ui.theme.bodyText
import com.soundsleeper.app.ui.theme.caption
import com.soundsleeper.app.ui.theme.sectionTitle
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun AccountSettingContent(
    authState: AuthContract.State,
    onLogoutClick: () -> Unit,
    onWithdrawClick: () -> Unit,
    onSocialConnect: (AuthProvider) -> Unit,
    onSocialDisConnect: (AuthProvider) -> Unit,
    onLastAuthMethodBlockDismiss: () -> Unit,
    onMessageShown: () -> Unit = {},
    onResetDataClick: () -> Unit = {},
    onResetDataConfirmed: () -> Unit = {},
    onResetDataCancelled: () -> Unit = {},
    onResetDataErrorDismissed: () -> Unit = {},
    onWithdrawnAccountRestore: () -> Unit = {},
    onWithdrawnAccountDismiss: () -> Unit = {},
    onNicknameSave: (String) -> Unit = {},
    onNicknameErrorCleared: () -> Unit = {},
) {
    val isGuest = !authState.isAuthenticated || authState.userType is User.AuthInfo.Guest

    // 수단이 하나뿐이면 해제해 줄 수 없다. 진짜 방어선은 서버(409)지만, 여기서 먼저 알려야
    // 사용자가 요청을 보내고 거부당하는 왕복을 겪지 않는다. 버튼을 막지는 않는다 —
    // 비활성 버튼은 "눌러도 아무 반응 없음"으로만 읽혔다.
    //
    // state.connectedProviders 는 서버가 해제 가드에 쓰는 것과 같은 계산으로 내려온 값이다.
    val isLastAuthMethod = authState.connectedProviders.size <= 1

    val snackbarHostState = remember { SnackbarHostState() }

    // 선제 차단(로컬 판단)을 띄울지. 서버 409(state.lastAuthMethodBlockMessage)와 같은 팝업을 쓴다.
    var showLastAuthMethodDialog by remember { mutableStateOf(false) }

    // 연결/해제 실패는 state.message 로 온다. 예전에는 이 화면이 그걸 그리지 않아서
    // 400/401/5xx·네트워크 실패가 전부 조용히 묻히고 "눌러도 아무 반응 없음"으로 보였다.
    LaunchedEffect(authState.message) {
        authState.message?.let {
            snackbarHostState.showSnackbar(it)
            onMessageShown()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .background(background)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (!isGuest) {
                    NicknameCard(
                        nickname = authState.user?.nickname
                            ?: stringResource(Res.string.account_default_nickname),
                        streakDays = authState.sleepStreakDays,
                        calendarScores = authState.sleepCalendarScores,
                        isSaving = authState.isUpdatingNickname,
                        serverError = authState.nicknameError,
                        onSave = onNicknameSave,
                        onErrorCleared = onNicknameErrorCleared,
                    )
                }

            SettingCard {
                // 이메일은 위 카드로 옮겼다. isSocial 은 AuthProvider 에 이미 있는 헬퍼.
                Column(
                    modifier = Modifier.padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AuthProvider.entries.forEach { provider ->
                        AccountConnectItem(
                            provider = provider,
                            isConnected = provider in authState.connectedProviders,
                            canDisconnect = !isLastAuthMethod,
                            onConnect = onSocialConnect,
                            onDisconnect = onSocialDisConnect,
                            onLastAuthMethodAttempt = { showLastAuthMethodDialog = true },
                        )
                    }
                }
            }
            SettingCard {
                SettingItem(
                    icon = painterResource(Res.drawable.ic_paper),
                    title = stringResource(Res.string.account_reset_data),
                    onClick = onResetDataClick,
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Button(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp),
                    shape = RoundedCornerShape(50.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = primary,
                        contentColor = onPrimary
                    ),
                    onClick = { onLogoutClick() },
                ) {
                    Text(
                        text = stringResource(Res.string.account_logout),
                        style = MaterialTheme.typography.sectionTitle,
                        textAlign = TextAlign.Center,
                    )
                }
                TextButton(
                    onClick = onWithdrawClick,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        stringResource(Res.string.account_withdraw),
                        color = warning,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        // 통일된 스낵바 디자인
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 32.dp)
        ) { data ->
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = surface),
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                Text(
                    text = data.visuals.message,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    color = onBackground,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
            }
        }
        // 마지막 로그인 수단 해제 차단 안내.
        //
        // 선제 차단(showLastAuthMethodDialog)과 서버 409(lastAuthMethodBlockMessage)는 사용자에게
        // 같은 상황이므로 같은 팝업을 쓴다. "다른 수단 연결하기"는 팝업만 닫는다 —
        // 연결 버튼이 바로 이 화면 안에 있으므로 다른 화면으로 보낼 이유가 없다.
        val blockMessage = authState.lastAuthMethodBlockMessage
        if (showLastAuthMethodDialog || blockMessage != null) {
            val dismissDialog = {
                showLastAuthMethodDialog = false
                onLastAuthMethodBlockDismiss()
            }
            CustomDialog(
                onDismissRequest = dismissDialog,
                title = stringResource(Res.string.account_disconnect_blocked_title),
                message = blockMessage
                    ?: stringResource(Res.string.account_disconnect_blocked_message),
                confirm = DialogAction(
                    text = stringResource(Res.string.account_connect_other_method),
                    onClick = dismissDialog,
                ),
                dismiss = DialogAction(
                    text = stringResource(Res.string.common_close),
                    onClick = dismissDialog,
                ),
            )
        }

        if (authState.showResetDataDialog) {
            CustomDialog(
                onDismissRequest = onResetDataCancelled,
                title = stringResource(Res.string.account_reset_data_confirm_title),
                message = stringResource(Res.string.account_reset_data_confirm_message),
                confirm = DialogAction(
                    text = stringResource(Res.string.account_reset_data_action),
                    onClick = onResetDataConfirmed,
                    isDestructive = true,
                ),
                dismiss = DialogAction(
                    text = stringResource(Res.string.common_close),
                    onClick = onResetDataCancelled,
                ),
            )
        }

        // 초기화 실패 안내. 예전엔 "실패했어요" 스낵바 한 줄이라 왜 실패했는지 알 수 없었다.
        authState.resetDataError?.let { reason ->
            CustomDialog(
                onDismissRequest = onResetDataErrorDismissed,
                title = stringResource(Res.string.auth_reset_data_failed_title),
                message = reason,
                confirm = DialogAction(
                    text = stringResource(Res.string.common_retry),
                    onClick = onResetDataConfirmed,
                ),
                dismiss = DialogAction(
                    text = stringResource(Res.string.common_close),
                    onClick = onResetDataErrorDismissed,
                ),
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
}

/**
 * 소셜 로그인 수단(카카오·구글) 한 줄.
 *
 * 이메일은 더 이상 이 목록에 끼지 않는다 — 상단 이메일 카드에서 연결/해제를 모두 다룬다.
 * 그래서 provider 별 분기가 사라지고 콜백도 두 개로 줄었다.
 */
@Composable
fun AccountConnectItem(
    provider: AuthProvider,
    isConnected: Boolean,
    canDisconnect: Boolean,
    onConnect: (AuthProvider) -> Unit,
    onDisconnect: (AuthProvider) -> Unit,
    onLastAuthMethodAttempt: () -> Unit,
) {
    // 둘 다 브랜드 가이드가 정한 고정색이다 — 테마 토큰이 아니다.
    val authMethodBackgroundColor = when (provider) {
        AuthProvider.GOOGLE -> Color.White
        AuthProvider.KAKAO -> Color(0xFFFEE500)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 예전에는 배경과 아이콘이 똑같이 24dp 라 거터가 0이었다. 카카오의 노란 바탕이
            // 아이콘에 딱 붙어 사각형 스티커처럼 보였다. 타일을 키우고 안쪽에 패딩을 준다.
            // (background 를 먼저 걸어야 padding 이 배경 안쪽에 생긴다.)
            Image(
                modifier = Modifier
                    .size(72.dp)
                    .background(authMethodBackgroundColor, RoundedCornerShape(12.dp))
                    .padding(8.dp),
                painter = painterResource(getAuthProviderIconRes(provider)),
                contentDescription = null,
            )
            Text(
                text = getAuthProviderDisplayName(provider),
                style = MaterialTheme.typography.bodyMedium,
                color = onBackground
            )
        }

        if (isConnected) {
            // 마지막 수단일 때도 누를 수 있어야 한다. 예전에는 enabled=false 로 막아서
            // 눌러도 아무 일이 없었고, 사용자는 "버그"로 받아들였다. 이제 눌리고,
            // 왜 안 되는지와 무엇을 하면 되는지를 팝업으로 알려준다.
            Button(
                modifier = Modifier
                    .border(2.dp, warning, RoundedCornerShape(16.dp))
                    .height(32.dp),
                onClick = {
                    if (canDisconnect) onDisconnect(provider) else onLastAuthMethodAttempt()
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = warning.copy(0.4f),
                )
            ) {
                Text(
                    text = stringResource(Res.string.account_disconnect),
                    style = MaterialTheme.typography.caption,
                    color = onBackground
                )
            }
        } else {
            Button(
                modifier = Modifier.height(32.dp),
                onClick = { onConnect(provider) },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = primary)
            ) {
                Text(
                    text = stringResource(Res.string.account_connect),
                    style = MaterialTheme.typography.caption,
                    color = onBackground,
                )
            }
        }
    }
}

/**
 * 탈퇴 이유별로 제안할 대안.
 *
 * 각 항목에 대응하는 인텐트는 AuthViewModel에 이미 구현돼 있었지만 어떤 화면도 호출하지 않아
 * 사실상 잠들어 있었다. 이 화면이 그 인텐트들을 실제로 이어준다.
 */
enum class WithdrawAlternative(
    val titleRes: StringResource,
    val actionLabelRes: StringResource,
) {
    GUIDE(
        titleRes = Res.string.account_withdraw_solution_accuracy,
        actionLabelRes = Res.string.account_withdraw_accuracy_action
    ),
    BATTERY(
        titleRes = Res.string.account_withdraw_solution_battery,
        actionLabelRes = Res.string.account_withdraw_accuracy_action
    ),
    SUPPORT(
        titleRes = Res.string.account_withdraw_solution_content,
        actionLabelRes = Res.string.account_withdraw_content_action
    ),
    PRIVACY(
        titleRes = Res.string.account_withdraw_solution_privacy,
        actionLabelRes = Res.string.account_withdraw_privacy_action
    ),

    /** "기타" 선택 시. 제안할 구체적인 대안이 없으니 1:1 문의와 같은 카카오톡 채널로 보낸다. */
    OTHER(
        titleRes = Res.string.account_withdraw_solution_other,
        actionLabelRes = Res.string.account_withdraw_other_action
    ),
}

/**
 * 탈퇴 이유의 정체성(key)과 화면에 보일 문구(labelRes)를 분리한다. 예전에는 화면에 적힌
 * 한국어 문구 그 자체로 선택 상태를 비교했는데, 영어 로케일에서는 그 문구가 달라지므로
 * 선택 비교가 깨진다.
 *
 * "더 이상 앱이 필요하지 않아요"는 "사용하기 불편해요"와 똑같이 PAUSE 로 이어져 제안할
 * 내용이 겹쳐서 목록에서 뺐다. "원하는 수면 개선 효과를 보지 못했어요"도 뺐다 — 연결된 대안
 * ("수면 루틴 가이드")이 실제로는 없어서 측정 가이드로 잘못 보내고 있었다.
 */
data class WithdrawReasonOption(
    val key: String,
    val labelRes: StringResource,
    val alternative: WithdrawAlternative
)

private val withdrawReasons: List<WithdrawReasonOption> = listOf(
    WithdrawReasonOption(
        "accuracy",
        Res.string.account_withdraw_reason_accuracy,
        WithdrawAlternative.GUIDE
    ),
    WithdrawReasonOption(
        "battery",
        Res.string.account_withdraw_reason_battery,
        WithdrawAlternative.BATTERY
    ),
    WithdrawReasonOption(
        "content",
        Res.string.account_withdraw_reason_content,
        WithdrawAlternative.SUPPORT
    ),
    WithdrawReasonOption(
        "privacy",
        Res.string.account_withdraw_reason_privacy,
        WithdrawAlternative.PRIVACY
    ),
    WithdrawReasonOption(
        "other",
        Res.string.account_withdraw_reason_other,
        WithdrawAlternative.OTHER
    ),
)

/** "기타" 이유의 key. 이 이유만 자유 입력 칸을 보여준다. */
const val WITHDRAW_REASON_OTHER_KEY = "other"

/** "기타" 자유 입력의 최대 길이. 서버로는 쿼리 파라미터로 가므로 길게 받지 않는다. */
const val WITHDRAW_OTHER_TEXT_MAX = 200

/**
 * 서버로 보낼 탈퇴 이유 문자열을 만든다. 보통은 이유 key 그대로다.
 * "기타"에 입력한 내용이 있으면 `other: <입력>`으로 붙인다(앞뒤 공백 제거, 최대 [WITHDRAW_OTHER_TEXT_MAX]자).
 */
fun withdrawReasonPayload(reasonKey: String, otherText: String): String {
    if (reasonKey != WITHDRAW_REASON_OTHER_KEY) return reasonKey
    val text = otherText.trim().take(WITHDRAW_OTHER_TEXT_MAX)
    return if (text.isEmpty()) reasonKey else "$reasonKey: $text"
}

/**
 * 회원탈퇴 1단계. 이유 카드 4개 아래에 **고정된 영역 하나**를 두고, 고른 이유에 따라
 * 그 안의 내용만 바뀐다(맞춤 대안 카드, 또는 "기타"의 자유 입력 칸).
 *
 * 예전에는 고른 카드 바로 아래에서 대안이 아코디언으로 펼쳐졌다. 그래서 이유를 바꿀 때마다
 * 카드들이 위아래로 밀려, 다른 이유를 누르려던 손가락 아래의 카드가 바뀌었다.
 */
@Composable
fun WithdrawalReasonContent(
    authState: AuthContract.State,
    onReasonSelected: (String) -> Unit,
    onAlternativeSelected: (WithdrawAlternative) -> Unit,
    onBackClick: () -> Unit
) {
    var selectedReasonKey by remember { mutableStateOf<String?>(null) }
    var otherText by remember { mutableStateOf("") }
    // 닉네임이 없다고 화면 전체(뒤로가기 버튼 포함)를 안 그리면 탈출구 없는 막다른 화면이
    // 된다. 호칭만 일반화해서 화면은 항상 그린다.
    val nickname = authState.user?.nickname ?: "회원"
    val selectedOption = withdrawReasons.firstOrNull { it.key == selectedReasonKey }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(background)
            // systemBars 가 상태바와 내비게이션바를 둘 다 덮는다. 예전엔 navigationBarsPadding 을
            // 한 번 더 걸어 하단 여백이 두 번 들어갔다. 기타 입력 중 키보드가 버튼을 가리지 않게 imePadding.
            .windowInsetsPadding(WindowInsets.systemBars)
            .imePadding()
    ) {
        ScreenTopBar(
            title = stringResource(Res.string.account_withdraw),
            onBackClick = onBackClick,
        )
        Column(modifier = Modifier.weight(1f).padding(horizontal = 8.dp)) {
            Text(
                stringResource(Res.string.account_withdraw_reason_title, nickname),
                style = MaterialTheme.typography.sectionTitle,
                color = onBackground,
                modifier = Modifier.padding(bottom = 16.dp),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                withdrawReasons.forEach { option ->
                    SelectableCard(
                        text = stringResource(option.labelRes),
                        isSelected = selectedReasonKey == option.key,
                        onClick = {
                            selectedReasonKey =
                                if (selectedReasonKey == option.key) null else option.key
                        },
                        minHeight = LargeSelectableCardHeight,
                    )
                }
                // 고정 영역: 위치는 그대로이고 내용만 바뀐다.
                AnimatedContent(
                    modifier = Modifier.weight(1f),
                    targetState = selectedOption,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "withdrawSolution",
                ) { option ->
                    when {
                        option == null -> Spacer(Modifier.fillMaxWidth())
                        option.key == WITHDRAW_REASON_OTHER_KEY -> WithdrawOtherInput(
                            text = otherText,
                            onTextChange = { otherText = it.take(WITHDRAW_OTHER_TEXT_MAX) },
                        )
                        else -> WithdrawAlternativeCard(
                            alternative = option.alternative,
                            onClick = { onAlternativeSelected(option.alternative) },
                        )
                    }
                }
            }
            WithdrawActionRow(
                confirmLabel = stringResource(Res.string.account_withdraw_continue),
                confirmEnabled = selectedReasonKey != null,
                onConfirm = {
                    selectedReasonKey?.let { onReasonSelected(withdrawReasonPayload(it, otherText)) }
                }
            )
        }
    }
}

/** "기타" 이유의 자유 입력 칸. 입력은 선택 사항이다. */
@Composable
private fun WithdrawOtherInput(
    text: String,
    onTextChange: (String) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = onTextChange,
            modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
            placeholder = {
                Text(
                    text = stringResource(Res.string.account_withdraw_other_hint),
                    style = MaterialTheme.typography.bodyText,
                    color = onBackground.copy(alpha = 0.5f),
                )
            },
            textStyle = MaterialTheme.typography.bodyText.copy(color = onBackground),
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = primary,
                unfocusedBorderColor = onBackground.copy(alpha = 0.25f),
                cursorColor = primary,
                focusedContainerColor = surface,
                unfocusedContainerColor = surface,
            ),
        )
        Text(
            text = "${text.length}/$WITHDRAW_OTHER_TEXT_MAX",
            style = MaterialTheme.typography.caption,
            color = onBackground.copy(alpha = 0.6f),
            modifier = Modifier.align(Alignment.End),
        )
    }
}

@Composable
private fun WithdrawAlternativeCard(
    alternative: WithdrawAlternative,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .background(
                color = surface,
                shape = RoundedCornerShape(16.dp)
            ),
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(alternative.titleRes),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = onBackground,
            )
            TextButton(
                onClick = onClick,
                modifier = Modifier.align(Alignment.End)
            ) {
                Text(stringResource(alternative.actionLabelRes), color = primary)
            }
        }
    }
}

/** 탈퇴 화면 하단 버튼. 뒤로가기는 상단바 화살표가 맡으므로 진행 버튼 하나만 둔다. */
@Composable
private fun WithdrawActionRow(
    confirmLabel: String,
    confirmEnabled: Boolean,
    onConfirm: () -> Unit,
    isLoading: Boolean = false,
) {
    Button(
        onClick = onConfirm,
        enabled = confirmEnabled,
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .padding(vertical = 8.dp),
        colors = ButtonDefaults.buttonColors(containerColor = warning),
        shape = RoundedCornerShape(50.dp)
    ) {
        // 비활성화에는 두 가지 뜻이 섞여 있다 — "아직 이유를 안 골랐다"와 "지금 탈퇴
        // 처리 중이다". 후자일 때만 스피너로 구분해 보여준다.
        if (isLoading) {
            LoadingIndicator(size = 20.dp, color = onBackground)
        } else {
            Text(
                text = confirmLabel,
                style = MaterialTheme.typography.sectionTitle,
                color = onBackground
            )
        }
    }
}

/** 말풍선 모양 경고 — 꼬리가 아래 버튼을 향한다. */
@Composable
private fun WarningBubble(text: String, modifier: Modifier = Modifier) {
    val bubbleColor = warning.copy(alpha = 0.12f)
    val borderColor = warning.copy(alpha = 0.4f)
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = bubbleColor,
            border = BorderStroke(1.dp, borderColor),
        ) {
            Text(
                text = text,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                style = MaterialTheme.typography.caption,
                color = warning,
                textAlign = TextAlign.Center,
            )
        }
        Canvas(modifier = Modifier.size(width = 16.dp, height = 8.dp)) {
            drawPath(
                path = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(size.width, 0f)
                    lineTo(size.width / 2f, size.height)
                    close()
                },
                color = borderColor,
            )
        }
    }
}

@Composable
fun WithdrawalConfirmDetailContent(
    authState: AuthContract.State,
    onWithdrawClick: () -> Unit,
    onMessageShown: () -> Unit = {},
    onBackClick: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }

    // 탈퇴 API가 실패했을 때의 안내. 예전에는 버튼을 누르면 결과와 상관없이 곧바로
    // 다음 화면으로 넘어가 실패가 가려져 있었다.
    LaunchedEffect(authState.message) {
        authState.message?.let {
            snackbarHostState.showSnackbar(it)
            onMessageShown()
        }
    }

    // 삭제되는 항목을 하나씩 눌러 확인해야 탈퇴 버튼이 켜진다.
    val checkedLossItems = remember { mutableStateListOf<StringResource>() }
    val allLossItemsChecked = withdrawLossItems.all { it in checkedLossItems }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(background)
                // 상단 제목이 상태바 밑으로 들어가 가려지지 않게 한다.
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            ScreenTopBar(
                title = stringResource(Res.string.account_withdraw),
                onBackClick = onBackClick,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
                        text = stringResource(Res.string.account_withdraw_confirm_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = onBackground,
                    )
                    Text(
                        stringResource(Res.string.account_withdraw_confirm_subtitle),
                        color = onBackground,
                        modifier = Modifier.padding(bottom = 32.dp)
                    )

                    SettingCard {
                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
                            withdrawLossItems.forEach { item ->
                                val checked = item in checkedLossItems
                                WithdrawLossItemRow(
                                    text = stringResource(item),
                                    checked = checked,
                                    onToggle = {
                                        if (checked) checkedLossItems.remove(item)
                                        else checkedLossItems.add(item)
                                    },
                                )
                            }
                        }
                    }
                    // 재가입해도 복구 안 됨 + 구독은 스토어에서 직접 해지해야 한다는 안내. 체크 항목은
                    // 아니지만 놓치면 결제가 계속되는 중요한 정보라 리스트 아래에 남긴다.
                    Text(
                        modifier = Modifier.padding(top = 12.dp, start = 4.dp, end = 4.dp),
                        text = stringResource(Res.string.account_withdraw_loss_info_notice),
                        style = MaterialTheme.typography.caption,
                        color = onBackground.copy(alpha = 0.7f),
                    )
                }
                Column {
                    WarningBubble(
                        text = stringResource(Res.string.account_withdraw_immediate_warning),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    )
                    WithdrawActionRow(
                        confirmLabel = stringResource(Res.string.account_withdraw_final),
                        confirmEnabled = allLossItemsChecked && !authState.isLoading,
                        onConfirm = onWithdrawClick,
                        isLoading = authState.isLoading,
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 32.dp)
        ) { data ->
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = surface),
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                Text(
                    text = data.visuals.message,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    color = onBackground,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/** 탈퇴하면 지워지는 항목. 확인 화면에서 하나씩 체크해야 탈퇴 버튼이 켜진다. */
private val withdrawLossItems: List<StringResource> = listOf(
    Res.string.account_withdraw_loss_info_item_report,
    Res.string.account_withdraw_loss_info_item_music,
    Res.string.account_withdraw_loss_info_item_alarm,
    Res.string.account_withdraw_loss_info_item_account,
)

/** 삭제 항목 한 줄: 불릿 + 문구 + 오른쪽 체크 아이콘. 줄 전체를 누르면 체크가 토글된다. */
@Composable
private fun WithdrawLossItemRow(
    text: String,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text = "\u2022", style = MaterialTheme.typography.bodyText, color = onBackground)
        Text(
            text = text,
            style = MaterialTheme.typography.bodyText,
            color = onBackground,
            modifier = Modifier.weight(1f),
        )
        Icon(
            painter = painterResource(Res.drawable.ic_check),
            contentDescription = null,
            tint = if (checked) primary else onBackground.copy(alpha = 0.25f),
            modifier = Modifier.size(20.dp),
        )
    }
}

fun getAuthProviderIconRes(provider: AuthProvider) = when (provider) {
    AuthProvider.KAKAO -> Res.drawable.ic_kakao
    AuthProvider.GOOGLE -> Res.drawable.ic_google
}

@Composable
fun getAuthProviderDisplayName(provider: AuthProvider): String {
    return when (provider) {
        AuthProvider.KAKAO -> stringResource(Res.string.auth_provider_kakao)
        AuthProvider.GOOGLE -> stringResource(Res.string.auth_provider_google)
    }
}

@Composable
private fun NicknameCard(
    nickname: String,
    streakDays: Int,
    calendarScores: Map<LocalDate, Int>,
    isSaving: Boolean,
    serverError: String?,
    onSave: (String) -> Unit,
    onErrorCleared: () -> Unit,
) {
    var isEditing by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf(TextFieldValue(nickname)) }
    var saveRequested by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    val trimmed = draft.text.trim()
    val isLengthValid = trimmed.length in NICKNAME_MIN_LENGTH..NICKNAME_MAX_LENGTH
    val lengthError = if (isEditing && draft.text.isNotEmpty() && !isLengthValid) {
        stringResource(Res.string.account_nickname_length_error, NICKNAME_MIN_LENGTH, NICKNAME_MAX_LENGTH)
    } else {
        null
    }
    // 입력 중 실시간 경고는 길이만 밑줄로 보여준다. 저장 실패 이유는 아래 팝업이 맡는다.
    val errorText = lengthError
    // 체크 버튼을 눌렀는데 저장할 수 없을 때 띄울 이유(로컬 길이 검증). 서버 실패는 serverError 로 온다.
    var localSubmitError by remember { mutableStateOf<String?>(null) }
    val lengthRuleMessage =
        stringResource(Res.string.account_nickname_length_error, NICKNAME_MIN_LENGTH, NICKNAME_MAX_LENGTH)

    LaunchedEffect(isSaving, serverError) {
        if (saveRequested && !isSaving) {
            saveRequested = false
            if (serverError == null) isEditing = false
        }
    }
    LaunchedEffect(isEditing) {
        if (isEditing) focusRequester.requestFocus()
    }

    fun startEditing() {
        onErrorCleared()
        draft = TextFieldValue(nickname, selection = TextRange(nickname.length))
        isEditing = true
    }

    fun submit() {
        if (isSaving) return
        if (trimmed == nickname) {
            isEditing = false
            keyboardController?.hide()
            return
        }
        if (!isLengthValid) {
            localSubmitError = lengthRuleMessage
            return
        }
        saveRequested = true
        keyboardController?.hide()
        onSave(trimmed)
    }

    // 저장 실패 팝업: 서버 거절(중복·30일 제한·길이) 또는 연결·로그인 만료·서버 오류의 이유를 보여준다.
    // 닫아도 편집 모드와 입력값은 그대로라 바로 고쳐서 다시 저장할 수 있다.
    val submitError = localSubmitError ?: serverError?.takeIf { isEditing }
    if (submitError != null) {
        val dismissError = {
            localSubmitError = null
            onErrorCleared()
        }
        CustomDialog(
            onDismissRequest = dismissError,
            title = stringResource(Res.string.account_nickname_update_failed_title),
            message = submitError,
            confirm = DialogAction(
                text = stringResource(Res.string.common_confirm_short),
                onClick = dismissError,
            ),
        )
    }

    SettingCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    if (isEditing) {
                        BasicTextField(
                            value = draft,
                            onValueChange = {
                                draft = it.copy(text = it.text.take(NICKNAME_MAX_LENGTH + 4))
                                if (serverError != null) onErrorCleared()
                            },
                            enabled = !isSaving,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.sectionTitle.copy(color = onBackground),
                            cursorBrush = SolidColor(primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submit() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester),
                        )
                        Box(
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(if (errorText != null) warning else primary)
                        )
                    } else {
                        Text(
                            text = nickname,
                            style = MaterialTheme.typography.sectionTitle,
                            color = onBackground,
                        )
                    }
                }
                IconButton(
                    onClick = { if (isEditing) submit() else startEditing() },
                    enabled = !isSaving,
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = primary,
                        )
                    } else {
                        Icon(
                            painter = painterResource(if (isEditing) Res.drawable.ic_check else Res.drawable.ic_edit),
                            contentDescription = stringResource(
                                if (isEditing) Res.string.account_nickname_save else Res.string.account_nickname_edit
                            ),
                            tint = if (isEditing) primary else onBackground.copy(alpha = 0.7f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            if (isEditing) {
                Text(
                    text = errorText ?: stringResource(
                        Res.string.account_nickname_rule_guide,
                        NICKNAME_MIN_LENGTH,
                        NICKNAME_MAX_LENGTH,
                        NICKNAME_CHANGE_COOLDOWN_DAYS,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (errorText != null) warning else onBackground.copy(alpha = 0.6f),
                )
            }
            StreakBadge(streakDays = streakDays)
            // 연속 측정 배지 아래: 리포트 화면과 같은 달력 격자로 측정한 날과 점수를 보여 준다.
            SleepRecordCalendar(scores = calendarScores)
        }
    }
}

/**
 * 측정 기록 달력. 리포트 화면 달력과 같은 [MonthCalendarGrid] 를 쓰고, 달 이동은 최근 1년
 * (연속 측정 계산에 읽어 둔 범위) 안에서만 된다. 날짜를 눌러도 이동하지 않는 표시 전용이다.
 */
@OptIn(kotlin.time.ExperimentalTime::class)
@Composable
private fun SleepRecordCalendar(scores: Map<LocalDate, Int>) {
    val today = remember { Clock.System.todayIn(TimeZone.currentSystemDefault()) }
    val thisMonth = remember(today) { LocalDate(today.year, today.month, 1) }
    val oldestMonth = remember(thisMonth) { thisMonth.minus(CALENDAR_MONTHS_BACK, DateTimeUnit.MONTH) }
    var displayMonth by remember { mutableStateOf(thisMonth) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(
                onClick = { displayMonth = displayMonth.minus(1, DateTimeUnit.MONTH) },
                enabled = displayMonth > oldestMonth,
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_caret_left),
                    contentDescription = stringResource(Res.string.report_calendar_prev_month),
                    tint = onBackground.copy(alpha = if (displayMonth > oldestMonth) 1f else 0.3f),
                    modifier = Modifier.size(IconSize.Default),
                )
            }
            Text(
                text = DateTimeUtil.formatCalendarMonth(displayMonth),
                style = MaterialTheme.typography.bodyText,
                fontWeight = FontWeight.Bold,
                color = onBackground,
            )
            IconButton(
                onClick = { displayMonth = displayMonth.plus(1, DateTimeUnit.MONTH) },
                enabled = displayMonth < thisMonth,
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_caret_right),
                    contentDescription = stringResource(Res.string.report_calendar_next_month),
                    tint = onBackground.copy(alpha = if (displayMonth < thisMonth) 1f else 0.3f),
                    modifier = Modifier.size(IconSize.Default),
                )
            }
        }
        MonthCalendarGrid(
            displayMonth = displayMonth,
            selectedDate = today,
            markedDates = scores.keys,
            dailyScores = scores,
            onDateSelected = {},
        )
    }
}

/** 계정 달력에서 거슬러 볼 수 있는 달 수(연속 측정 계산에 읽는 1년과 맞춘다). */
private const val CALENDAR_MONTHS_BACK = 11

private const val NICKNAME_MIN_LENGTH = 2
private const val NICKNAME_MAX_LENGTH = 12
private const val NICKNAME_CHANGE_COOLDOWN_DAYS = 30

@Composable
/** 연속 수면 기록 배지. 표시 전용이다(예전 "레벨" 상세 화면은 미완성이라 제거했다). */
private fun StreakBadge(streakDays: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(primary.copy(alpha = if (streakDays > 0) 0.16f else 0.08f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Icon(
            painter = painterResource(Res.drawable.ic_flame),
            contentDescription = null,
            tint = if (streakDays > 0) primary else onBackground.copy(alpha = 0.5f),
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = if (streakDays > 0) {
                stringResource(Res.string.account_streak_format, streakDays)
            } else {
                stringResource(Res.string.account_streak_none)
            },
            style = MaterialTheme.typography.caption,
            color = if (streakDays > 0) onBackground else onBackground.copy(alpha = 0.6f),
        )
    }
}
