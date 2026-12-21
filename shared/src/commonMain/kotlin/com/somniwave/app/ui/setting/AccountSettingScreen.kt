@file:OptIn(ExperimentalStdlibApi::class)

package com.somniwave.app.ui.setting

import kotlin.time.Clock
import kotlinx.datetime.todayIn
import kotlinx.datetime.plus
import kotlinx.datetime.minus
import kotlinx.datetime.TimeZone
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import com.somniwave.app.util.DateTimeUtil
import com.somniwave.app.resources.ic_caret_right
import com.somniwave.app.resources.ic_caret_left
import com.somniwave.app.ui.component.MonthCalendarGrid
import com.somniwave.app.ui.theme.IconSize
import com.somniwave.app.resources.auth_reset_data_failed_title
import com.somniwave.app.resources.common_retry
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.mutableStateListOf
import com.somniwave.app.resources.account_withdraw_loss_info_item_report
import com.somniwave.app.resources.account_withdraw_loss_info_item_music
import com.somniwave.app.resources.account_withdraw_loss_info_item_alarm
import com.somniwave.app.resources.account_withdraw_loss_info_item_account
import androidx.compose.foundation.text.BasicTextField
import com.somniwave.app.resources.account_logout_confirm_title
import androidx.compose.material3.OutlinedButton
import com.somniwave.app.ui.component.SleepBottomSheet
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.somniwave.app.resources.ic_check
import com.somniwave.app.resources.ic_trash
import com.somniwave.app.resources.ic_copy
import com.somniwave.app.resources.account_member_number_copy
import com.somniwave.app.resources.account_member_number_copied
import com.somniwave.app.resources.account_disconnect_title
import com.somniwave.app.resources.account_disconnect_active_body
import com.somniwave.app.resources.account_disconnect_inactive_body
import com.somniwave.app.resources.account_disconnect_confirm
import com.somniwave.app.resources.account_disconnect_error_already_title
import com.somniwave.app.resources.account_disconnect_error_already_body
import com.somniwave.app.resources.account_disconnect_error_network_title
import com.somniwave.app.resources.account_disconnect_error_network_body
import com.somniwave.app.resources.account_disconnect_error_generic_title
import com.somniwave.app.resources.account_disconnect_error_generic_body
import com.somniwave.app.resources.mypage_account_profile
import com.somniwave.app.resources.account_member_number_copy_description
import com.somniwave.app.ui.auth.AuthContract.DisconnectError
import com.somniwave.app.resources.ic_pencil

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
import androidx.compose.foundation.layout.navigationBars
import com.somniwave.app.ui.onboarding.OnboardingButton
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
import com.somniwave.app.ui.component.SleepSnackbarHost
import com.somniwave.app.ui.component.showError
import com.somniwave.app.ui.component.showInfo
import com.somniwave.app.ui.component.friendlyUserMessage
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import com.somniwave.app.domain.model.User
import com.somniwave.app.enum_.AuthProvider
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.report_calendar_next_month
import com.somniwave.app.resources.report_calendar_prev_month
import com.somniwave.app.resources.common_cancel
import com.somniwave.app.resources.common_confirm_short
import com.somniwave.app.ui.component.CustomDialog
import com.somniwave.app.ui.component.LoadingDialog
import com.somniwave.app.resources.ic_graph
import com.somniwave.app.resources.ic_profile
import com.somniwave.app.resources.ic_alarm
import com.somniwave.app.resources.ic_bookmark_filled
import com.somniwave.app.resources.account_withdraw_loading
import com.somniwave.app.resources.account_withdraw_loss_confirm
import com.somniwave.app.resources.account_withdraw_loss_detail_report
import com.somniwave.app.resources.account_withdraw_loss_detail_music
import com.somniwave.app.resources.account_withdraw_loss_detail_alarm
import com.somniwave.app.resources.account_withdraw_loss_detail_account
import org.jetbrains.compose.resources.DrawableResource
import com.somniwave.app.ui.component.DialogAction
import com.somniwave.app.ui.component.WithdrawnAccountDialog
import com.somniwave.app.ui.component.LoadingIndicator
import com.somniwave.app.resources.account_connect
import com.somniwave.app.resources.account_connect_other_method
import com.somniwave.app.resources.account_disconnect
import com.somniwave.app.resources.account_disconnect_blocked_message
import com.somniwave.app.resources.account_disconnect_blocked_title
import com.somniwave.app.resources.account_logout
import com.somniwave.app.resources.account_reset_data
import com.somniwave.app.resources.account_reset_data_action
import com.somniwave.app.resources.account_reset_data_confirm_message
import com.somniwave.app.resources.account_reset_data_confirm_title
import com.somniwave.app.resources.account_withdraw
import com.somniwave.app.resources.account_withdraw_accuracy_action
import com.somniwave.app.resources.account_withdraw_confirm_subtitle
import com.somniwave.app.resources.account_withdraw_confirm_title
import com.somniwave.app.resources.account_withdraw_content_action
import com.somniwave.app.resources.account_withdraw_continue
import com.somniwave.app.resources.account_withdraw_final
import com.somniwave.app.resources.account_withdraw_final_confirm_title
import com.somniwave.app.resources.account_withdraw_final_confirm_message
import com.somniwave.app.resources.account_withdraw_final_confirm_action
import com.somniwave.app.resources.account_withdraw_success_toast
import com.somniwave.app.resources.account_withdraw_warning_message
import com.somniwave.app.resources.account_withdraw_privacy_action
import com.somniwave.app.resources.account_withdraw_solution_inconvenient
import com.somniwave.app.resources.account_withdraw_inconvenient_action
import com.somniwave.app.resources.account_withdraw_solution_disuse
import com.somniwave.app.resources.account_withdraw_disuse_action
import com.somniwave.app.resources.account_withdraw_reason_accuracy
import com.somniwave.app.resources.account_withdraw_reason_content
import com.somniwave.app.resources.account_withdraw_reason_inconvenient
import com.somniwave.app.resources.account_withdraw_reason_disuse
import com.somniwave.app.resources.account_withdraw_reason_privacy
import com.somniwave.app.resources.account_withdraw_reason_title
import com.somniwave.app.resources.account_withdraw_loss_info_item_subscription
import com.somniwave.app.resources.account_withdraw_loss_detail_subscription
import com.somniwave.app.resources.account_withdraw_loss_info_item_inquiry
import com.somniwave.app.resources.account_withdraw_loss_detail_inquiry
import com.somniwave.app.resources.account_withdraw_solution_accuracy
import com.somniwave.app.resources.account_withdraw_solution_content
import com.somniwave.app.resources.account_withdraw_solution_privacy
import com.somniwave.app.resources.auth_provider_google
import com.somniwave.app.resources.auth_provider_kakao
import com.somniwave.app.resources.common_close
import com.somniwave.app.resources.ic_google
import com.somniwave.app.resources.ic_kakao
import com.somniwave.app.resources.ic_link
import com.somniwave.app.resources.ic_paper
import com.somniwave.app.resources.ic_unlink
import com.somniwave.app.ui.auth.AuthContract
import com.somniwave.app.ui.auth.WithdrawStep
import com.somniwave.app.ui.component.ScreenTopBar
import com.somniwave.app.ui.component.AuthMethod
import com.somniwave.app.ui.component.LoginButton
import com.somniwave.app.ui.component.LargeSelectableCardHeight
import com.somniwave.app.ui.component.PillBadge
import com.somniwave.app.ui.component.SelectableCard
import com.somniwave.app.ui.theme.SleepTheme.background
import com.somniwave.app.ui.theme.SleepTheme.primary
import com.somniwave.app.ui.theme.SleepTheme.surface
import com.somniwave.app.ui.theme.SleepTheme.error
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.caption
import com.somniwave.app.ui.theme.title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun AccountSettingContent(
    authState: AuthContract.State,
    onLogoutClick: () -> Unit,
    onWithdrawClick: () -> Unit,
    onSocialConnect: (AuthProvider) -> Unit,
    onSocialLogin: (AuthProvider) -> Unit = onSocialConnect,
    onSocialDisConnect: (AuthProvider) -> Unit,
    onLastAuthMethodBlockDismiss: () -> Unit,
    /** 확인 다이얼로그에서 해제를 눌렀다. [onSocialDisConnect] 는 해제 버튼(확인 다이얼로그 열기)이다. */
    onDisconnectConfirmed: (AuthProvider) -> Unit = {},
    onDisconnectConfirmDismiss: () -> Unit = {},
    onDisconnectErrorDismiss: () -> Unit = {},
    onMessageShown: () -> Unit = {},
    onResetDataClick: () -> Unit = {},
    onResetDataConfirmed: () -> Unit = {},
    onResetDataCancelled: () -> Unit = {},
    onResetDataErrorDismissed: () -> Unit = {},
    onWithdrawnAccountRestore: () -> Unit = {},
    onWithdrawnAccountDismiss: () -> Unit = {},
    onWithdrawnAccountStartNew: () -> Unit = {},
    onWithdrawnAccountSupport: () -> Unit = {},
    onBackClick: () -> Unit = {},
) {
    val isGuest = !authState.isAuthenticated || authState.userType is User.AuthInfo.Guest

    // 수단이 하나뿐이면 해제해 줄 수 없다. 진짜 방어선은 서버(409)지만, 여기서 먼저 알려야
    // 사용자가 요청을 보내고 거부당하는 왕복을 겪지 않는다. 버튼을 막지는 않는다 —
    // 비활성 버튼은 "눌러도 아무 반응 없음"으로만 읽혔다.
    //
    // state.connectedProviders 는 서버가 해제 가드에 쓰는 것과 같은 계산으로 내려온 값이다.
    val isLastAuthMethod = authState.connectedProviders.size <= 1

    val snackbarHostState = remember { SnackbarHostState() }
    // 로그아웃은 한 번 더 묻는다(실수로 눌러 로그인 수단을 다시 거쳐야 하는 일을 막는다).
    var showLogoutDialog by remember { mutableStateOf(false) }

    // 선제 차단(로컬 판단)을 띄울지. 서버 409(state.lastAuthMethodBlockMessage)와 같은 팝업을 쓴다.
    var showLastAuthMethodDialog by remember { mutableStateOf(false) }

    // 연결/해제 실패는 state.message 로 온다. 예전에는 이 화면이 그걸 그리지 않아서
    // 400/401/5xx·네트워크 실패가 전부 조용히 묻히고 "눌러도 아무 반응 없음"으로 보였다.
    LaunchedEffect(authState.message) {
        authState.message?.let {
            if (authState.isMessageInfo) snackbarHostState.showInfo(it) else snackbarHostState.showError(it)
            onMessageShown()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .background(background)
                    .padding(8.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // 다른 하위 화면과 같은 상단바(왼쪽 꺾쇠 + 가운데 제목). 이 Column 의 8dp 안쪽 여백을
                // 상단바만 무시하고 화면 가장자리까지 펼쳐, 꺾쇠 위치가 다른 화면과 같게 한다.
                ScreenTopBar(
                    title = stringResource(Res.string.mypage_account_profile),
                    onBackClick = onBackClick,
                    modifier = Modifier
                        .layout { measurable, constraints ->
                            val inset = 8.dp.roundToPx()
                            val placeable = measurable.measure(
                                constraints.copy(
                                    minWidth = constraints.maxWidth + inset * 2,
                                    maxWidth = constraints.maxWidth + inset * 2,
                                )
                            )
                            layout(constraints.maxWidth, placeable.height) { placeable.place(-inset, -inset) }
                        },
                )
                // 게스트도 계정 관리 화면에서 기존 로그인 혜택과 로컬 기록 백업 안내를 확인한다.
                if (isGuest) {
                    SettingCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            GuestLoginBenefits(localSleepRecordCount = authState.localSleepRecordCount)
                        }
                    }
                }
                // 측정 기록 달력은 로그인 사용자에게만 표시한다.
                if (!isGuest) {
                    SettingCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                            SleepRecordCalendar(scores = authState.sleepCalendarScores)
                        }
                    }
                }

            SettingCard {
                if (isGuest) {
                    // 게스트는 기존 소셜 계정 연결(회원 전용) 대신 로그인 혜택 화면과 동일한
                    // 카카오·Google 로그인 버튼으로 로컬 기록을 계정에 연결한다.
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        LoginButton(
                            method = AuthMethod.Member(AuthProvider.KAKAO),
                            enabled = !authState.isLoading,
                            showRecentBadge = authState.lastUsedProvider == AuthProvider.KAKAO,
                            onClick = { onSocialLogin(AuthProvider.KAKAO) },
                        )
                        LoginButton(
                            method = AuthMethod.Member(AuthProvider.GOOGLE),
                            enabled = !authState.isLoading,
                            showRecentBadge = authState.lastUsedProvider == AuthProvider.GOOGLE,
                            onClick = { onSocialLogin(AuthProvider.GOOGLE) },
                        )
                        if (authState.isLoading) {
                            LoadingIndicator(size = 24.dp)
                        }
                    }
                } else {
                    // 회원은 기존 연결·해제 UI를 유지한다.
                    Column(
                        modifier = Modifier.padding(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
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
            }
            SettingCard {
                SettingItem(
                    icon = painterResource(Res.drawable.ic_trash),
                    iconTint = error,
                    title = stringResource(Res.string.account_reset_data),
                    onClick = onResetDataClick,
                )
                // 이메일·회원번호 복사는 마이페이지로 옮겼다(게스트도 회원번호를 볼 수 있게).
            }
            // 게스트에는 로그아웃·회원탈퇴 개념이 없으므로 관련 액션과 확인 다이얼로그 진입점을 숨긴다.
            if (!isGuest) {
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
                            contentColor = SleepTheme.onPrimary
                        ),
                        onClick = { showLogoutDialog = true },
                    ) {
                        Text(
                            text = stringResource(Res.string.account_logout),
                            style = MaterialTheme.typography.title,
                            textAlign = TextAlign.Center,
                        )
                    }
                    TextButton(
                        onClick = onWithdrawClick,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            stringResource(Res.string.account_withdraw),
                            color = SleepTheme.error,
                            style = MaterialTheme.typography.body
                        )
                    }
                }
            }
        }

        if (showLogoutDialog && !isGuest) {
            CustomDialog(
                onDismissRequest = { showLogoutDialog = false },
                title = stringResource(Res.string.account_logout_confirm_title),
                confirm = DialogAction(
                    text = stringResource(Res.string.account_logout),
                    onClick = {
                        showLogoutDialog = false
                        onLogoutClick()
                    },
                ),
                dismiss = DialogAction(
                    text = stringResource(Res.string.common_cancel),
                    onClick = { showLogoutDialog = false },
                ),
            )
        }

        SleepSnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 32.dp)
        )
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
                message = blockMessage?.let(::friendlyUserMessage)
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
                message = friendlyUserMessage(reason),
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

        // 연결 해제 확인. 지금 로그인한 수단이면 자동 전환을 강하게 알리고, 아니면 기록이 남는다고만 알린다.
        authState.disconnectConfirm?.let { confirm ->
            val name = providerName(confirm.provider)
            val switchName = confirm.switchTo?.let { providerName(it) }
            CustomDialog(
                onDismissRequest = onDisconnectConfirmDismiss,
                title = stringResource(Res.string.account_disconnect_title, name),
                message = if (confirm.isActive && switchName != null) {
                    stringResource(Res.string.account_disconnect_active_body, name, switchName)
                } else {
                    stringResource(Res.string.account_disconnect_inactive_body, name)
                },
                confirm = DialogAction(
                    text = stringResource(Res.string.account_disconnect_confirm),
                    onClick = { onDisconnectConfirmed(confirm.provider) },
                    isDestructive = confirm.isActive,
                ),
                dismiss = DialogAction(
                    text = stringResource(Res.string.common_cancel),
                    onClick = onDisconnectConfirmDismiss,
                ),
            )
        }

        // 연결 해제 실패. 예전엔 "disconnectSocial failed: 400 Bad Request" 같은 영어 예외 문구가 스낵바로 떴다.
        authState.disconnectError?.let { error ->
            val (title, body) = when (error) {
                DisconnectError.ALREADY_DISCONNECTED ->
                    Res.string.account_disconnect_error_already_title to Res.string.account_disconnect_error_already_body
                DisconnectError.NETWORK ->
                    Res.string.account_disconnect_error_network_title to Res.string.account_disconnect_error_network_body
                DisconnectError.GENERIC ->
                    Res.string.account_disconnect_error_generic_title to Res.string.account_disconnect_error_generic_body
            }
            CustomDialog(
                onDismissRequest = onDisconnectErrorDismiss,
                title = stringResource(title),
                message = stringResource(body),
                confirm = DialogAction(
                    text = stringResource(Res.string.common_close),
                    onClick = onDisconnectErrorDismiss,
                ),
            )
        }

        authState.withdrawnAccountMessage?.let { message ->
            WithdrawnAccountDialog(
                type = authState.withdrawnAccountType,
                message = friendlyUserMessage(message),
                onDismiss = onWithdrawnAccountDismiss,
                onRestore = onWithdrawnAccountRestore,
                onStartNew = onWithdrawnAccountStartNew,
                onEmergencySupport = onWithdrawnAccountSupport,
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
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // 예전에는 배경과 아이콘이 똑같이 24dp 라 거터가 0이었다. 카카오의 노란 바탕이
            // 아이콘에 딱 붙어 사각형 스티커처럼 보였다. 타일을 키우고 안쪽에 패딩을 준다.
            // (background 를 먼저 걸어야 padding 이 배경 안쪽에 생긴다.)
            Image(
                modifier = Modifier
                    .size(36.dp)
                    .background(authMethodBackgroundColor, RoundedCornerShape(12.dp))
                    .padding(8.dp),
                painter = painterResource(getAuthProviderIconRes(provider)),
                contentDescription = null,
            )
            Text(
                text = getAuthProviderDisplayName(provider),
                style = MaterialTheme.typography.body,
                color = SleepTheme.textSecondary
            )
        }

        if (isConnected) {
            PillBadge(
                text = stringResource(Res.string.account_disconnect),
                icon = painterResource(Res.drawable.ic_unlink),
                onClick = {
                    if (canDisconnect) onDisconnect(provider) else onLastAuthMethodAttempt()
                },
                containerColor = SleepTheme.error.copy(alpha = 0.14f),
                contentColor = SleepTheme.textPrimary,
                iconTint = SleepTheme.textPrimary,
                borderColor = SleepTheme.error,
            )
        } else {
            PillBadge(
                text = stringResource(Res.string.account_connect),
                icon = painterResource(Res.drawable.ic_link),
                onClick = { onConnect(provider) },
                contentColor = SleepTheme.textPrimary,
                iconTint = SleepTheme.textPrimary,
            )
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
    SUPPORT(
        titleRes = Res.string.account_withdraw_solution_content,
        actionLabelRes = Res.string.account_withdraw_content_action
    ),
    /** 사용이 불편함 → 불편한 점을 카카오톡 채널로 알려 주면 고친다. */
    FEEDBACK(
        titleRes = Res.string.account_withdraw_solution_inconvenient,
        actionLabelRes = Res.string.account_withdraw_inconvenient_action
    ),
    /** 잘 안 쓰게 됨 → 탈퇴 대신 로그아웃(기록 보존). */
    PAUSE(
        titleRes = Res.string.account_withdraw_solution_disuse,
        actionLabelRes = Res.string.account_withdraw_disuse_action
    ),
    PRIVACY(
        titleRes = Res.string.account_withdraw_solution_privacy,
        actionLabelRes = Res.string.account_withdraw_privacy_action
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
        "content",
        Res.string.account_withdraw_reason_content,
        WithdrawAlternative.SUPPORT
    ),
    WithdrawReasonOption(
        "inconvenient",
        Res.string.account_withdraw_reason_inconvenient,
        WithdrawAlternative.FEEDBACK
    ),
    WithdrawReasonOption(
        "privacy",
        Res.string.account_withdraw_reason_privacy,
        WithdrawAlternative.PRIVACY
    ),
    WithdrawReasonOption(
        "disuse",
        Res.string.account_withdraw_reason_disuse,
        WithdrawAlternative.PAUSE
    ),
)

/**
 * 회원탈퇴 1단계. 이유 카드 아래에 고른 이유에 맞는 대안 카드를 표시한다.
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
    // 첫 번째 이유를 기본으로 골라 둔다. 이유 선택은 해제할 수 없고 다른 이유로만 바꾼다.
    var selectedReasonKey by remember { mutableStateOf<String?>(withdrawReasons.first().key) }
    val selectedOption = withdrawReasons.firstOrNull { it.key == selectedReasonKey }
    // "로그아웃하기"는 바로 로그아웃하지 않고 한 번 더 묻는다(계정 설정의 로그아웃과 같은 확인).
    var showLogoutConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(background)
            .windowInsetsPadding(WindowInsets.systemBars)
            .imePadding()
    ) {
        ScreenTopBar(
            title = stringResource(Res.string.account_withdraw),
            onBackClick = onBackClick,
        )
        Column(modifier = Modifier.weight(1f).padding(horizontal = 8.dp)) {
            Text(
                stringResource(Res.string.account_withdraw_reason_title),
                style = MaterialTheme.typography.title,
                color = SleepTheme.textPrimary,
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
                            selectedReasonKey = option.key
                        },
                        minHeight = LargeSelectableCardHeight,
                    )
                }
                AnimatedContent(
                    targetState = selectedOption,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "withdrawSolution",
                ) { option ->
                    when {
                        option == null -> Spacer(Modifier.fillMaxWidth())
                        else -> WithdrawAlternativeCard(
                            alternative = option.alternative,
                            onClick = {
                                if (option.alternative == WithdrawAlternative.PAUSE) showLogoutConfirm = true
                                else onAlternativeSelected(option.alternative)
                            },
                        )
                    }
                }
            }
            WithdrawActionRow(
                confirmLabel = stringResource(Res.string.account_withdraw_continue),
                confirmEnabled = selectedReasonKey != null,
                onConfirm = {
                    selectedReasonKey?.let { onReasonSelected(it) }
                },
                containerColor = primary,
                contentColor = SleepTheme.onPrimary,
            )
        }
    }

    if (showLogoutConfirm) {
        CustomDialog(
            onDismissRequest = { showLogoutConfirm = false },
            title = stringResource(Res.string.account_logout_confirm_title),
            confirm = DialogAction(
                text = stringResource(Res.string.account_logout),
                onClick = {
                    showLogoutConfirm = false
                    onAlternativeSelected(WithdrawAlternative.PAUSE)
                },
            ),
            dismiss = DialogAction(
                text = stringResource(Res.string.common_cancel),
                onClick = { showLogoutConfirm = false },
            ),
        )
    }
}

/** 해결 방법 카드의 최소 높이. */
private val WITHDRAW_SOLUTION_CARD_MIN_HEIGHT = 120.dp

@Composable
private fun WithdrawAlternativeCard(
    alternative: WithdrawAlternative,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            // "기타" 입력 칸과 같은 높이라 이유를 바꿔도 아래 버튼 위치가 출렁이지 않는다.
            .heightIn(min = WITHDRAW_SOLUTION_CARD_MIN_HEIGHT)
            .background(
                color = surface,
                shape = RoundedCornerShape(16.dp)
            ),
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier
                .heightIn(min = WITHDRAW_SOLUTION_CARD_MIN_HEIGHT)
                .padding(8.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(alternative.titleRes),
                style = MaterialTheme.typography.body,
                color = SleepTheme.textPrimary,
            )
            TextButton(
                onClick = onClick,
                modifier = Modifier.align(Alignment.End)
            ) {
                Text(
                    stringResource(alternative.actionLabelRes),
                    style = MaterialTheme.typography.caption,
                    color = SleepTheme.primary,
                    fontWeight = FontWeight.Bold,
                )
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
    containerColor: Color = error,
    contentColor: Color = SleepTheme.textPrimary,
) {
    // 로그아웃 버튼과 같은 60dp. 예전엔 height(60) 안쪽에 padding(8)을 걸어 실제로는 44dp였다.
    Button(
        onClick = onConfirm,
        enabled = confirmEnabled,
        modifier = Modifier
            .padding(vertical = 8.dp)
            .fillMaxWidth()
            .height(60.dp),
        colors = ButtonDefaults.buttonColors(containerColor = containerColor, contentColor = contentColor),
        shape = RoundedCornerShape(50.dp)
    ) {
        // 처리 중 안내는 버튼 안 스피너 대신 화면 위 [LoadingDialog]가 맡는다.
        Text(
            text = confirmLabel,
            style = MaterialTheme.typography.title,
            color = contentColor
        )
    }
}

/** 탈퇴 버튼 위의 경고 상자(꼬리 없는 둥근 상자). */
@Composable
private fun WarningBubble(text: String, modifier: Modifier = Modifier) {
    val bubbleColor = error.copy(alpha = 0.12f)
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        // 아래 "탈퇴하기" 버튼과 같은 폭, 테두리 2dp.
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = bubbleColor,
            border = BorderStroke(2.dp, error),
        ) {
            Text(
                text = text,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                style = MaterialTheme.typography.caption,
                color = SleepTheme.textSecondary,
                textAlign = TextAlign.Center,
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
    onWithdrawComplete: () -> Unit = {},
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val withdrawSuccessMessage = stringResource(Res.string.account_withdraw_success_toast)
    var showFinalWithdrawalConfirm by remember { mutableStateOf(false) }

    // 탈퇴 API가 실패했을 때의 안내. 예전에는 버튼을 누르면 결과와 상관없이 곧바로
    // 다음 화면으로 넘어가 실패가 가려져 있었다.
    LaunchedEffect(authState.message) {
        authState.message?.let {
            if (authState.isMessageInfo) snackbarHostState.showInfo(it) else snackbarHostState.showError(it)
            onMessageShown()
        }
    }
    LaunchedEffect(authState.withdrawStep) {
        if (authState.withdrawStep == WithdrawStep.DONE) {
            snackbarHostState.showInfo(withdrawSuccessMessage)
            onWithdrawComplete()
        }
    }

    // 삭제되는 항목을 한눈에 보여 주고, "모두 확인했어요" 한 번으로 탈퇴 버튼이 켜진다.
    var lossConfirmed by remember { mutableStateOf(false) }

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
                        style = MaterialTheme.typography.title,
                        color = SleepTheme.textPrimary,
                    )
                    Text(
                        stringResource(Res.string.account_withdraw_confirm_subtitle),
                        style = MaterialTheme.typography.body,
                        color = SleepTheme.textSecondary,
                        modifier = Modifier.padding(bottom = 32.dp)
                    )

                    // 지워지는 데이터 4가지를 카드 한 장 안에 세로로(아이콘 + 이름·설명).
                    WithdrawLossCard(items = withdrawLossItems)
                    WithdrawLossConfirmRow(
                        checked = lossConfirmed,
                        onToggle = { lossConfirmed = !lossConfirmed },
                    )
                }
                Column {
                    WarningBubble(
                        text = stringResource(Res.string.account_withdraw_warning_message),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    )
                    WithdrawActionRow(
                        confirmLabel = stringResource(Res.string.account_withdraw_final),
                        confirmEnabled = lossConfirmed && !authState.isLoading,
                        onConfirm = { showFinalWithdrawalConfirm = true },
                    )
                    if (authState.isLoading) {
                        LoadingDialog(message = stringResource(Res.string.account_withdraw_loading))
                    }
                }
            }
        }

        SleepSnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 32.dp)
        )
        if (showFinalWithdrawalConfirm) {
            CustomDialog(
                onDismissRequest = { showFinalWithdrawalConfirm = false },
                title = stringResource(Res.string.account_withdraw_final_confirm_title),
                message = stringResource(Res.string.account_withdraw_final_confirm_message),
                confirm = DialogAction(
                    text = stringResource(Res.string.account_withdraw_final_confirm_action),
                    onClick = { showFinalWithdrawalConfirm = false; onWithdrawClick() },
                    isDestructive = true,
                ),
                dismiss = DialogAction(
                    text = stringResource(Res.string.common_cancel),
                    onClick = { showFinalWithdrawalConfirm = false },
                ),
            )
        }
    }
}

/** 탈퇴하면 지워지는 데이터 하나: 이름, 한 줄 설명. */
private data class WithdrawLossItem(
    val title: StringResource,
    val detail: StringResource,
)

/** 탈퇴하면 지워지는 데이터. */
private val withdrawLossItems: List<WithdrawLossItem> = listOf(
    WithdrawLossItem(Res.string.account_withdraw_loss_info_item_report, Res.string.account_withdraw_loss_detail_report),
    WithdrawLossItem(Res.string.account_withdraw_loss_info_item_music, Res.string.account_withdraw_loss_detail_music),
    WithdrawLossItem(Res.string.account_withdraw_loss_info_item_alarm, Res.string.account_withdraw_loss_detail_alarm),
    WithdrawLossItem(Res.string.account_withdraw_loss_info_item_account, Res.string.account_withdraw_loss_detail_account),
    WithdrawLossItem(Res.string.account_withdraw_loss_info_item_subscription, Res.string.account_withdraw_loss_detail_subscription),
    WithdrawLossItem(Res.string.account_withdraw_loss_info_item_inquiry, Res.string.account_withdraw_loss_detail_inquiry),
)

/** 삭제되는 데이터 카드: 한 장 안에 항목마다 불렛 기호(•) + 이름·설명 행을 세로로 쌓는다. */
@Composable
private fun WithdrawLossCard(items: List<WithdrawLossItem>, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = surface,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items.forEach { item ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.body,
                        color = SleepTheme.textSecondary,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(item.title),
                            style = MaterialTheme.typography.body,
                            color = SleepTheme.textPrimary,
                        )
                        Text(
                            text = stringResource(item.detail),
                            style = MaterialTheme.typography.caption,
                            color = SleepTheme.textSecondary,
                        )
                    }
                }
            }
        }
    }
}

/** "위 내용을 모두 확인했어요" 체크 한 줄. 줄 전체를 누르면 토글된다. */
@Composable
private fun WithdrawLossConfirmRow(
    checked: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .clip(RoundedCornerShape(12.dp))
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(Res.string.account_withdraw_loss_confirm),
            style = MaterialTheme.typography.body,
            color = SleepTheme.textSecondary,
            modifier = Modifier.weight(1f),
        )
        // 이유 선택 카드(SelectableCard)의 체크와 같은 크기, 오른쪽 끝.
        Icon(
            painter = painterResource(Res.drawable.ic_check),
            contentDescription = null,
            tint = if (checked) primary else SleepTheme.textTertiary,
            modifier = Modifier.size(IconSize.Default),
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
                    tint = if (displayMonth > oldestMonth) SleepTheme.iconPrimary else SleepTheme.textDisabled,
                    modifier = Modifier.size(IconSize.Default),
                )
            }
            Text(
                text = DateTimeUtil.formatCalendarMonth(displayMonth),
                style = MaterialTheme.typography.body,
                color = SleepTheme.textPrimary,
            )
            IconButton(
                onClick = { displayMonth = displayMonth.plus(1, DateTimeUnit.MONTH) },
                enabled = displayMonth < thisMonth,
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_caret_right),
                    contentDescription = stringResource(Res.string.report_calendar_next_month),
                    tint = if (displayMonth < thisMonth) SleepTheme.iconPrimary else SleepTheme.textDisabled,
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
            // 6주짜리 달에서 달력이 길어져 아래 로그아웃·회원탈퇴 버튼이 잘리지 않게 줄 간격을 줄인다.
            compact = true,
        )
    }
}

/** 계정 달력에서 거슬러 볼 수 있는 달 수(연속 측정 계산에 읽는 1년과 맞춘다). */
private const val CALENDAR_MONTHS_BACK = 11

@Composable
private fun providerName(provider: AuthProvider): String = stringResource(
    when (provider) {
        AuthProvider.KAKAO -> Res.string.auth_provider_kakao
        AuthProvider.GOOGLE -> Res.string.auth_provider_google
    }
)
