package com.soundsleeper.app.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.soundsleeper.app.ui.onboarding.OnboardingButton
import com.soundsleeper.app.ui.theme.SleepTheme.primary
import com.soundsleeper.app.ui.theme.SleepTheme.surface
import com.soundsleeper.app.ui.theme.SleepTheme.warning
import com.soundsleeper.app.ui.theme.bodyHighlight
import com.soundsleeper.app.ui.theme.bodyText
import com.soundsleeper.app.ui.theme.caption
import com.soundsleeper.app.ui.theme.sectionTitle
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import com.soundsleeper.app.ui.theme.SleepTheme.onBackground

private val DIALOG_SHAPE = RoundedCornerShape(24.dp)

/** 버튼의 시각적 무게. [Filled] 은 화면을 채우는 기본 행동, [Text] 는 그 외. */
enum class DialogEmphasis { Filled, Text }

/**
 * 버튼 배치.
 *
 * [Auto] 는 [DialogEmphasis.Filled] 가 하나라도 있으면 [Stacked], 아니면 [Row] 다.
 * 채워진 버튼은 가로폭을 다 쓰는 알약 모양이라 옆에 다른 버튼을 둘 자리가 없다.
 */
enum class DialogButtonLayout { Auto, Row, Stacked }

/** 대화상자 버튼 하나(문구, 동작, 강조, 위험 동작 여부). */
data class DialogAction(
    val text: String,
    val onClick: () -> Unit,
    val emphasis: DialogEmphasis = DialogEmphasis.Text,
    val isDestructive: Boolean = false,
)

/**
 * 앱 공통 팝업 대화상자.
 *
 * 전에는 같은 모양을 여러 군데에서 각자 그렸다. `SleepAlertDialog` 을 쓰는 곳이 셋, 생
 * `AlertDialog` 가 셋(그중 리포트 삭제는 `containerColor` 를 아예 빼먹어 혼자 머티리얼
 * 기본 배경이었다), 커스텀 `Dialog` 가 셋이었다. 모서리 반경과 배경색, 버튼 강조가 제각각이라
 * 같은 앱의 대화상자로 보이지 않았다.
 *
 * 불투명 면 + 얇은 테두리 + 하나의 반경이라는 선택은 옛 `SleepAlertDialog` 에서 그대로
 * 가져왔다. 측정 화면의 검은 배경 위에서 반투명 그래디언트의 아래쪽이 배경에 녹아 경계가
 * 사라졌던 문제를 그때 이렇게 풀었다.
 *
 * @param message 본문 한 덩어리. 더 복잡한 본문은 [content] 를 쓴다(둘 다 줄 수도 있다).
 * @param icon 제목 위에 띄울 원형 배지 아이콘.
 * @param dismiss null 이면 버튼이 하나뿐인 대화상자가 된다.
 * @param useFullWidth 플랫폼 기본 폭 제한을 풀어 화면을 거의 다 쓴다(긴 문서용).
 * @param scrollableBody 본문이 길어질 수 있을 때. 최대 높이를 걸고 스크롤을 붙인다.
 */
@Composable
fun CustomDialog(
    onDismissRequest: () -> Unit,
    title: String? = null,
    message: String? = null,
    icon: DrawableResource? = null,
    confirm: DialogAction? = null,
    dismiss: DialogAction? = null,
    buttonLayout: DialogButtonLayout = DialogButtonLayout.Auto,
    useFullWidth: Boolean = false,
    scrollableBody: Boolean = false,
    /** false 면 뒤로가기·바깥 터치로 닫히지 않는다(진행 중 안내처럼 사용자가 조작할 게 없는 대화상자). */
    dismissible: Boolean = true,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = !useFullWidth,
            dismissOnBackPress = dismissible,
            dismissOnClickOutside = dismissible,
        ),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (useFullWidth) Modifier.padding(horizontal = 24.dp) else Modifier)
                .border(width = 2.dp, color = primary.copy(alpha = 0.2f), shape = DIALOG_SHAPE),
            shape = DIALOG_SHAPE,
            color = surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (icon != null) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .background(primary.copy(alpha = 0.12f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(icon),
                            contentDescription = null,
                            tint = primary,
                            modifier = Modifier.size(40.dp),
                        )
                    }
                }

                if (title != null) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.sectionTitle,
                        color = onBackground,
                        textAlign = TextAlign.Center,
                    )
                }

                // 본문만 스크롤한다. 제목과 버튼은 늘 보여야 길어진 글 속에서 길을 잃지 않는다.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (scrollableBody) {
                                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())
                            } else {
                                Modifier
                            }
                        ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (message != null) {
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodyText.copy(lineBreak = LineBreak.Paragraph),
                            color = onBackground.copy(alpha = 0.7f),
                            textAlign = TextAlign.Center,
                        )
                    }
                    content?.invoke(this)
                }

                DialogButtons(
                    confirm = confirm,
                    dismiss = dismiss,
                    layout = buttonLayout,
                )
            }
        }
    }
}

/**
 * 대화상자 본문에 넣는 설명 한 항목(굵은 제목 + 설명). [CustomDialog] 의 content 슬롯에서
 * 권한처럼 여러 가지를 나눠 설명할 때 쓴다.
 */
@Composable
fun DialogInfoItem(title: String, description: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(primary.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyHighlight,
            fontWeight = FontWeight.Bold,
            color = primary,
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodyText.copy(lineBreak = LineBreak.Paragraph),
            color = onBackground.copy(alpha = 0.7f),
        )
    }
}

/** 확인·취소 버튼을 배치 규칙(가로·세로)에 맞게 놓는다. */
@Composable
private fun DialogButtons(
    confirm: DialogAction?,
    dismiss: DialogAction?,
    layout: DialogButtonLayout,
) {
    if (confirm == null && dismiss == null) return

    val resolved = when (layout) {
        DialogButtonLayout.Auto ->
            if (confirm?.emphasis == DialogEmphasis.Filled || dismiss?.emphasis == DialogEmphasis.Filled) {
                DialogButtonLayout.Stacked
            } else {
                DialogButtonLayout.Row
            }

        else -> layout
    }

    if (resolved == DialogButtonLayout.Stacked) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            confirm?.let { DialogButton(it) }
            dismiss?.let { DialogButton(it) }
        }
    } else {
        // 머티리얼과 같은 순서로 둔다 - 되돌리는 쪽이 왼쪽, 진행하는 쪽이 오른쪽.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            dismiss?.let { DialogButton(it) }
            confirm?.let { DialogButton(it) }
        }
    }
}

/** 버튼 하나를 강조 수준에 맞는 모양으로 그린다. */
@Composable
private fun DialogButton(action: DialogAction) {
    when (action.emphasis) {
        DialogEmphasis.Filled -> OnboardingButton(
            text = action.text,
            onClick = action.onClick,
        )

        DialogEmphasis.Text -> TextButton(onClick = action.onClick) {
            Text(
                text = action.text,
                style = MaterialTheme.typography.caption,
                color = if (action.isDestructive) warning else primary,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/**
 * 결제·탈퇴처럼 서버 응답을 기다리는 동안 띄우는 안내. 버튼이 없고 닫을 수도 없다 — 처리가 끝나면
 * 호출부가 표시 조건을 내려서 사라진다.
 */
@Composable
fun LoadingDialog(message: String) {
    CustomDialog(
        onDismissRequest = {},
        dismissible = false,
    ) {
        LoadingIndicator(size = 40.dp)
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = onBackground,
            textAlign = TextAlign.Center,
        )
    }
}
