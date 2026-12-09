package com.somniwave.app.ui.setting

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.somniwave.app.ui.component.SleepNoticeBar
import com.somniwave.app.ui.component.SleepSnackbarKind
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.somniwave.app.platform.rememberBatteryStatus
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.ic_check
import com.somniwave.app.resources.sleep_guide_all_confirmed
import com.somniwave.app.resources.sleep_guide_charger_connected
import com.somniwave.app.resources.sleep_guide_charger_tip
import androidx.compose.ui.text.font.FontWeight
import com.somniwave.app.resources.sleep_guide_charger_tip_low
import com.somniwave.app.resources.sleep_guide_phone_desc
import com.somniwave.app.resources.sleep_guide_phone_done
import com.somniwave.app.resources.sleep_guide_phone_pending
import com.somniwave.app.resources.sleep_guide_phone_title
import com.somniwave.app.resources.sleep_guide_title
import com.somniwave.app.ui.component.ScreenTopBar
import com.somniwave.app.ui.onboarding.OnboardingButton
import com.somniwave.app.ui.theme.IconSize
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.SleepTheme.background
import com.somniwave.app.ui.theme.SleepTheme.primary
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.caption
import com.somniwave.app.ui.theme.title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** 잠들기 전에 해야 할 일. 이 순서대로 하나씩 나타난다. */
enum class GuideStep {
    /** 휴대폰을 베개 옆 매트리스 위에 둔다. 카드를 눌러 확인한다(한 번 확인하면 해제되지 않는다). */
    PHONE,
}

/** 이 값 미만이면 충전기 팁 문구에 배터리 잔량을 함께 보여 준다. */
const val LOW_BATTERY_THRESHOLD_PERCENT = 30

/** 측정을 시작하려면 끝내야 하는 단계. 충전기 연결은 카드가 아니라 아래 팁 문구로만 권한다. */
val requiredGuideSteps: List<GuideStep> = listOf(GuideStep.PHONE)

/** 배터리 잔량이 부족한지. 잔량을 모르면(null) 부족하지 않은 것으로 본다. */
fun isBatteryLow(batteryPercent: Int?): Boolean =
    batteryPercent != null && batteryPercent < LOW_BATTERY_THRESHOLD_PERCENT

/** [step] 이 끝났는지. 배터리는 사용자가 누른 것이 아니라 **실제 기기 상태**로 판정한다. */
fun isGuideStepDone(step: GuideStep, phoneChecked: Boolean): Boolean =
    step == GuideStep.PHONE && phoneChecked

/** 필수 단계(휴대폰 위치·배터리 제한 없음)가 끝나면 "모두 확인했어요" 버튼이 켜진다. */
fun guideStepsDone(phoneChecked: Boolean): Boolean =
    requiredGuideSteps.all { isGuideStepDone(it, phoneChecked) }

/** 앞 단계가 모두 끝나야 그 단계 카드가 보인다. 첫 단계는 항상 보인다. */
fun isGuideStepVisible(
    step: GuideStep,
    phoneChecked: Boolean,
): Boolean = requiredGuideSteps
    .takeWhile { it != step }
    .all { isGuideStepDone(it, phoneChecked) }

private data class GuideStepContent(
    val titleRes: StringResource,
    /** 왜 해야 하는지 한 문장. */
    val descriptionRes: StringResource,
    /** 아직 안 끝났을 때 카드 아래에 보이는 안내. */
    val pendingRes: StringResource,
    val doneRes: StringResource,
)

private fun GuideStep.content(): GuideStepContent = GuideStepContent(
        titleRes = Res.string.sleep_guide_phone_title,
        descriptionRes = Res.string.sleep_guide_phone_desc,
        pendingRes = Res.string.sleep_guide_phone_pending,
        doneRes = Res.string.sleep_guide_phone_done,
    )

/**
 * 수면 측정 가이드 — 측정 중 휴대폰을 침대 가까이에 두도록 안내한다.
 * 충전기 연결은 강제하지 않고, 버튼 위에 짧은 팁 문구로만 권한다.
 */
@Composable
fun SleepMeasurementGuideContent(
    onBackClick: () -> Unit,
    onConfirm: () -> Unit = onBackClick,
    showStartButton: Boolean = false,
) {
    var phoneChecked by remember { mutableStateOf(false) }
    val batteryStatus by rememberBatteryStatus()

    val allDone = guideStepsDone(phoneChecked)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(background)
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top))
            .navigationBarsPadding(),
    ) {
        ScreenTopBar(
            title = stringResource(Res.string.sleep_guide_title),
            onBackClick = onBackClick,
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GuideCheckCard(
                content = GuideStep.PHONE.content(),
                checked = phoneChecked,
                onClick = { phoneChecked = true },
            )

            Spacer(Modifier.height(16.dp))
        }

        // 충전기 연결은 강하게 권하되 강제하지는 않는다(체크 카드가 아니라 버튼 위 고정 안내 바).
        // 하단 토스트(SleepSnackbar)와 같은 모양으로 눈에 띄게 하고, 배터리가 부족하면 경고색으로 바꾼다.
        // 충전 중이면 잔량과 상관없이 "연결되었어요"로 안심시킨다.
        val batteryLow = !batteryStatus.isCharging && isBatteryLow(batteryStatus.levelPercent)
        SleepNoticeBar(
            message = when {
                batteryStatus.isCharging -> stringResource(Res.string.sleep_guide_charger_connected)
                batteryLow -> stringResource(Res.string.sleep_guide_charger_tip_low)
                else -> stringResource(Res.string.sleep_guide_charger_tip)
            },
            kind = if (batteryLow) SleepSnackbarKind.Error else SleepSnackbarKind.Info,
        )

        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            OnboardingButton(
                text = stringResource(Res.string.sleep_guide_all_confirmed),
                enabled = allDone,
                onClick = {
                    if (showStartButton) onConfirm() else onBackClick()
                },
            )
        }
    }
}

/**
 * 할 일 카드 한 장: 제목, 한 문장 설명, 아래 상태 줄(아직이면 할 일 안내, 끝나면 완료 문구), 오른쪽 체크.
 */
@Composable
private fun GuideCheckCard(
    content: GuideStepContent,
    checked: Boolean,
    onClick: () -> Unit,
) {
    val borderColor = if (checked) primary else SleepTheme.textTertiary
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = SleepTheme.surface,
        border = BorderStroke(2.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(content.titleRes),
                    style = MaterialTheme.typography.body,
                    color = SleepTheme.textPrimary,
                )
                Text(
                    text = stringResource(content.descriptionRes),
                    style = MaterialTheme.typography.caption,
                    color = SleepTheme.textSecondary,
                )
                Text(
                    text = stringResource(if (checked) content.doneRes else content.pendingRes),
                    style = MaterialTheme.typography.caption,
                    fontWeight = if (checked) FontWeight.Bold else null,
                    color = if (checked) primary else SleepTheme.textSecondary,
                )
            }
            CheckMark(checked = checked)
        }
    }
}

/** 카드 오른쪽 체크. 배경 없이 아이콘만 그리고, 체크되면 강조색으로 바꾼다. */
@Composable
private fun CheckMark(checked: Boolean) {
    Icon(
        painter = painterResource(Res.drawable.ic_check),
        contentDescription = null,
        tint = if (checked) primary else SleepTheme.textTertiary,
        modifier = Modifier.size(IconSize.Default),
    )
}

/** 다음 카드가 나타나는 애니메이션 길이. */
private const val CARD_ENTER_MILLIS = 300
