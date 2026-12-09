package com.somniwave.app.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.caption

/** 앱 공통 스낵바·안내 바의 종류. 단순 안내는 primary, 경고·에러는 warning(error) 색으로 칠한다. */
enum class SleepSnackbarKind { Info, Error }

/** [SleepSnackbarHost] 가 종류에 맞는 색을 고를 수 있게 [kind] 를 함께 싣는 스낵바 내용. */
class SleepSnackbarVisuals(
    override val message: String,
    val kind: SleepSnackbarKind = SleepSnackbarKind.Info,
    override val actionLabel: String? = null,
    override val withDismissAction: Boolean = false,
    override val duration: SnackbarDuration = SnackbarDuration.Short,
) : SnackbarVisuals

/** 단순 안내 스낵바. 떠 있던 것은 닫고 새로 띄운다(연타해도 쌓이지 않게). */
suspend fun SnackbarHostState.showInfo(message: String) {
    currentSnackbarData?.dismiss()
    showSnackbar(SleepSnackbarVisuals(message, SleepSnackbarKind.Info))
}

/** 경고·에러 스낵바. */
suspend fun SnackbarHostState.showError(message: String) {
    currentSnackbarData?.dismiss()
    showSnackbar(SleepSnackbarVisuals(message, SleepSnackbarKind.Error))
}

/**
 * 앱 공통 스낵바 호스트.
 *
 * 예전에는 화면마다 기본 M3 스낵바(회색), 직접 만든 Card, SnackbarDefaults 색을 흉내 낸 배너가
 * 섞여 있어 같은 앱의 안내로 보이지 않았다. 모양(둥근 12dp, 그림자)과 색 규칙을 여기 한 곳에 둔다.
 * [SleepSnackbarVisuals] 가 아닌 일반 showSnackbar 도 안내 색으로 그린다.
 */
@Composable
fun SleepSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    SnackbarHost(hostState = hostState, modifier = modifier) { data: SnackbarData ->
        val kind = (data.visuals as? SleepSnackbarVisuals)?.kind ?: SleepSnackbarKind.Info
        SleepNoticeBar(
            message = data.visuals.message,
            kind = kind,
            actionLabel = data.visuals.actionLabel,
            onAction = { data.performAction() },
        )
    }
}

/**
 * 스낵바와 같은 모양의 고정 안내 바. 권한 요청처럼 사라지면 안 되는 안내에 쓴다
 * (예: 수면 설정 화면의 전체 화면 알림 권한 안내).
 */
@Composable
fun SleepNoticeBar(
    message: String,
    kind: SleepSnackbarKind,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
    /** 주면 바 전체를 눌러 실행한다(권한 안내처럼 "여기를 눌러" 하는 안내). */
    onClick: (() -> Unit)? = null,
) {
    // 안쪽은 종류 색을 옅게(알파 0.15), 테두리는 같은 색 2dp(대화상자와 같은 두께), 글자는 기본 글자색.
    val accent = when (kind) {
        SleepSnackbarKind.Info -> SleepTheme.primary
        SleepSnackbarKind.Error -> SleepTheme.warning
    }
    val content = SleepTheme.textSecondary
    Surface(
        onClick = onClick ?: {},
        enabled = onClick != null,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        // 반투명 안쪽 뒤로 화면이 비치지 않게 배경색을 먼저 깔고 그 위에 옅은 강조색을 얹는다.
        color = SleepTheme.background,
        contentColor = content,
        border = BorderStroke(2.dp, accent),
    ) {
        Row(
            modifier = Modifier
                .background(accent.copy(alpha = 0.15f))
                .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // 토스트 문구는 가운데 정렬한다(여러 줄 안내도 좌우 균형이 맞게).
            Text(
                text = message,
                style = MaterialTheme.typography.body,
                color = content,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 8.dp),
            )
            if (actionLabel != null) {
                TextButton(onClick = onAction) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.caption,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                    )
                }
            }
        }
    }
}
