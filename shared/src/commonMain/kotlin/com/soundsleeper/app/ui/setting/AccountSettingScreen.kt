@file:OptIn(ExperimentalStdlibApi::class)

package com.soundsleeper.app.ui.setting

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.soundsleeper.app.domain.model.User
import com.soundsleeper.app.enum_.AuthProvider
import com.soundsleeper.app.resources.Res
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
import com.soundsleeper.app.resources.account_email_connected_title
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
import com.soundsleeper.app.resources.account_withdraw_loss_info
import com.soundsleeper.app.resources.account_withdraw_other_action
import com.soundsleeper.app.resources.account_withdraw_privacy_action
import com.soundsleeper.app.resources.account_withdraw_reason_accuracy
import com.soundsleeper.app.resources.account_withdraw_reason_content
import com.soundsleeper.app.resources.account_withdraw_reason_other
import com.soundsleeper.app.resources.account_withdraw_reason_privacy
import com.soundsleeper.app.resources.account_withdraw_reason_title
import com.soundsleeper.app.resources.account_withdraw_reason_usability
import com.soundsleeper.app.resources.account_withdraw_solution_accuracy
import com.soundsleeper.app.resources.account_withdraw_solution_content
import com.soundsleeper.app.resources.account_withdraw_solution_other
import com.soundsleeper.app.resources.account_withdraw_solution_privacy
import com.soundsleeper.app.resources.account_withdraw_solution_usability
import com.soundsleeper.app.resources.account_withdraw_usability_action
import com.soundsleeper.app.resources.auth_provider_google
import com.soundsleeper.app.resources.auth_provider_kakao
import com.soundsleeper.app.resources.common_close
import com.soundsleeper.app.resources.common_confirm_short
import com.soundsleeper.app.resources.ic_google
import com.soundsleeper.app.resources.ic_kakao
import com.soundsleeper.app.resources.ic_paper
import com.soundsleeper.app.ui.auth.AuthContract
import com.soundsleeper.app.ui.component.ScreenTopBar
import com.soundsleeper.app.ui.component.SelectableCard
import com.soundsleeper.app.ui.report.Calendar
import com.soundsleeper.app.ui.report.ReportContract
import com.soundsleeper.app.ui.theme.SleepTheme.background
import com.soundsleeper.app.ui.theme.SleepTheme.onBackground
import com.soundsleeper.app.ui.theme.SleepTheme.onPrimary
import com.soundsleeper.app.ui.theme.SleepTheme.primary
import com.soundsleeper.app.ui.theme.SleepTheme.surface
import com.soundsleeper.app.ui.theme.SleepTheme.warning
import com.soundsleeper.app.ui.theme.bodyText
import com.soundsleeper.app.ui.theme.caption
import com.soundsleeper.app.ui.theme.sectionTitle
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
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
    onWithdrawnAccountRestore: () -> Unit = {},
    onWithdrawnAccountDismiss: () -> Unit = {},
    reportState: ReportContract.State = ReportContract.State(),
    onReportDateSelected: (LocalDate) -> Unit = {},
    onReportPrevClicked: (DateTimeUnit.DateBased) -> Unit = {},
    onReportNextClicked: (DateTimeUnit.DateBased) -> Unit = {},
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
                Calendar(
                    reportState = reportState,
                    selectedDate = reportState.date,
                    onDateSelected = onReportDateSelected,
                    onPrevClicked = onReportPrevClicked,
                    onNextClicked = onReportNextClicked,
                    isExpanded = true,
                    onToggleExpanded = null,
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
            .padding(horizontal = 8.dp, vertical = 4.dp),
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
                    .size(36.dp)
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
    TIP(
        titleRes = Res.string.account_withdraw_solution_usability,
        actionLabelRes = Res.string.account_withdraw_usability_action
    ),
    GUIDE(
        titleRes = Res.string.account_withdraw_solution_accuracy,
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
 * 내용이 겹쳐서 목록에서 뺐다.
 */
data class WithdrawReasonOption(
    val key: String,
    val labelRes: StringResource,
    val alternative: WithdrawAlternative
)

private val withdrawReasons: List<WithdrawReasonOption> = listOf(
    WithdrawReasonOption(
        "usability",
        Res.string.account_withdraw_reason_usability,
        WithdrawAlternative.TIP
    ),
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

/**
 * 회원탈퇴 1단계. 이유를 고르면 그 자리에서 맞춤 대안이 아코디언으로 펼쳐진다.
 *
 * 예전에는 이유를 누르는 즉시 다음 단계로 넘어가서, 붙잡을 기회 없이 이탈이 그대로 진행됐다.
 * 그 다음엔 선택한 대안을 목록 맨 아래 따로 띄웠는데, 긴 목록에서는 방금 고른 항목과
 * 멀어져 둘이 관련 있다는 게 한눈에 안 보였다. 선택한 항목 바로 아래에서 펼쳐지게 한다.
 */
@Composable
fun WithdrawalReasonContent(
    authState: AuthContract.State,
    onReasonSelected: (String) -> Unit,
    onAlternativeSelected: (WithdrawAlternative) -> Unit,
    onBackClick: () -> Unit
) {
    var selectedReasonKey by remember { mutableStateOf<String?>(null) }
    // 닉네임이 없다고 화면 전체(뒤로가기 버튼 포함)를 안 그리면 탈출구 없는 막다른 화면이
    // 된다. 호칭만 일반화해서 화면은 항상 그린다.
    val nickname = authState.user?.nickname ?: "회원"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(background)
            .navigationBarsPadding()
            .windowInsetsPadding(WindowInsets.systemBars)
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
                    WithdrawReasonAccordionItem(
                        option = option,
                        isSelected = selectedReasonKey == option.key,
                        onSelect = {
                            selectedReasonKey =
                                if (selectedReasonKey == option.key) null else option.key
                        },
                        onAlternativeSelected = onAlternativeSelected,
                    )
                }
            }
            WithdrawActionRow(
                confirmLabel = stringResource(Res.string.account_withdraw_continue),
                confirmEnabled = selectedReasonKey != null,
                onConfirm = { selectedReasonKey?.let(onReasonSelected) }
            )
        }
    }
}

/**
 * 이유 하나 + 선택했을 때 그 자리에서 펼쳐지는 대안 카드. [AnimatedVisibility] 로 펼침/접힘을
 * 애니메이션한다 — 다른 항목을 고르면 이전 항목은 그 자리에서 접힌다.
 */
@Composable
private fun WithdrawReasonAccordionItem(
    option: WithdrawReasonOption,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onAlternativeSelected: (WithdrawAlternative) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SelectableCard(
            text = stringResource(option.labelRes),
            isSelected = isSelected,
            onClick = onSelect
        )
        AnimatedVisibility(visible = isSelected) {
            WithdrawAlternativeCard(
                alternative = option.alternative,
                onClick = { onAlternativeSelected(option.alternative) }
            )
        }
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
            modifier = Modifier.padding(8.dp),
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

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(background)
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
                        Text(
                            modifier = Modifier.padding(8.dp),
                            text = stringResource(Res.string.account_withdraw_loss_info),
                            style = MaterialTheme.typography.bodyText,
                            color = onBackground
                        )
                    }
                }
                Column {
                    WarningBubble(
                        text = stringResource(Res.string.account_withdraw_immediate_warning),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    )
                    WithdrawActionRow(
                        confirmLabel = stringResource(Res.string.account_withdraw_final),
                        confirmEnabled = !authState.isLoading,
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
