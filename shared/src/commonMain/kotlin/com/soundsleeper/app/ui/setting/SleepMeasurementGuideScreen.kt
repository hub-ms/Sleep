package com.soundsleeper.app.ui.setting

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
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
import com.soundsleeper.app.ui.component.SleepNoticeBar
import com.soundsleeper.app.ui.component.SleepSnackbarKind
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.soundsleeper.app.platform.rememberBatteryStatus
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.ic_check
import com.soundsleeper.app.resources.sleep_guide_all_confirmed
import com.soundsleeper.app.resources.sleep_guide_charger_tip
import com.soundsleeper.app.resources.sleep_guide_charger_tip_low
import com.soundsleeper.app.resources.sleep_guide_battery_desc
import com.soundsleeper.app.resources.sleep_guide_battery_done
import com.soundsleeper.app.resources.sleep_guide_battery_pending
import com.soundsleeper.app.resources.sleep_guide_battery_title
import com.soundsleeper.app.resources.sleep_guide_phone_desc
import com.soundsleeper.app.resources.sleep_guide_phone_done
import com.soundsleeper.app.resources.sleep_guide_phone_pending
import com.soundsleeper.app.resources.sleep_guide_phone_title
import com.soundsleeper.app.resources.sleep_guide_title
import com.soundsleeper.app.ui.component.ScreenTopBar
import com.soundsleeper.app.ui.onboarding.OnboardingButton
import com.soundsleeper.app.ui.theme.IconSize
import com.soundsleeper.app.ui.theme.SleepTheme
import com.soundsleeper.app.ui.theme.SleepTheme.background
import com.soundsleeper.app.ui.theme.SleepTheme.onBackground
import com.soundsleeper.app.ui.theme.SleepTheme.primary
import com.soundsleeper.app.ui.theme.bodyHighlight
import com.soundsleeper.app.ui.theme.caption
import com.soundsleeper.app.ui.theme.sectionTitle
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** 잠들기 전에 해야 할 일. 이 순서대로 하나씩 나타난다. */
enum class GuideStep {
    /** 휴대폰을 베개 옆 매트리스 위에 둔다. 카드를 눌러 확인한다(한 번 확인하면 해제되지 않는다). */
    PHONE,

    /** 배터리 사용을 "제한 없음"으로 둔다. 실제로 제외돼야 체크된다. */
    BATTERY,
}

/** 이 값 미만이면 충전기 팁 문구에 배터리 잔량을 함께 보여 준다. */
const val LOW_BATTERY_THRESHOLD_PERCENT = 30

/** 측정을 시작하려면 끝내야 하는 단계. 충전기 연결은 카드가 아니라 아래 팁 문구로만 권한다. */
val requiredGuideSteps: List<GuideStep> = GuideStep.entries

/** 배터리 잔량이 부족한지. 잔량을 모르면(null) 부족하지 않은 것으로 본다. */
fun isBatteryLow(batteryPercent: Int?): Boolean =
    batteryPercent != null && batteryPercent < LOW_BATTERY_THRESHOLD_PERCENT

/** [step] 이 끝났는지. 배터리는 사용자가 누른 것이 아니라 **실제 기기 상태**로 판정한다. */
fun isGuideStepDone(
    step: GuideStep,
    phoneChecked: Boolean,
    batteryIgnored: Boolean,
): Boolean = when (step) {
    GuideStep.PHONE -> phoneChecked
    GuideStep.BATTERY -> batteryIgnored
}

/** 필수 단계(휴대폰 위치·배터리 제한 없음)가 끝나면 "모두 확인했어요" 버튼이 켜진다. */
fun guideStepsDone(phoneChecked: Boolean, batteryIgnored: Boolean): Boolean =
    requiredGuideSteps.all { isGuideStepDone(it, phoneChecked, batteryIgnored) }

/** 앞 단계가 모두 끝나야 그 단계 카드가 보인다. 첫 단계는 항상 보인다. */
fun isGuideStepVisible(
    step: GuideStep,
    phoneChecked: Boolean,
    batteryIgnored: Boolean,
): Boolean = requiredGuideSteps
    .takeWhile { it != step }
    .all { isGuideStepDone(it, phoneChecked, batteryIgnored) }

private data class GuideStepContent(
    val titleRes: StringResource,
    /** 왜 해야 하는지 한 문장. */
    val descriptionRes: StringResource,
    /** 아직 안 끝났을 때 카드 아래에 보이는 안내. */
    val pendingRes: StringResource,
    val doneRes: StringResource,
)

private fun GuideStep.content(): GuideStepContent = when (this) {
    GuideStep.PHONE -> GuideStepContent(
        titleRes = Res.string.sleep_guide_phone_title,
        descriptionRes = Res.string.sleep_guide_phone_desc,
        pendingRes = Res.string.sleep_guide_phone_pending,
        doneRes = Res.string.sleep_guide_phone_done,
    )
    GuideStep.BATTERY -> GuideStepContent(
        titleRes = Res.string.sleep_guide_battery_title,
        descriptionRes = Res.string.sleep_guide_battery_desc,
        pendingRes = Res.string.sleep_guide_battery_pending,
        doneRes = Res.string.sleep_guide_battery_done,
    )
}

/**
 * 수면 측정 가이드 — 잠들기 전에 할 일을 카드 한 장씩 보여준다. 카드가 체크되면 다음 카드가
 * 아래에 나타난다. 휴대폰 위치 → 배터리 제한 없음을 마치면 아래 버튼이 켜진다.
 * 충전기 연결은 강제하지 않고, 버튼 위에 짧은 팁 문구로만 권한다.
 */
@Composable
fun SleepMeasurementGuideContent(
    onBackClick: () -> Unit,
    onConfirm: () -> Unit = onBackClick,
    showStartButton: Boolean = false,
    isBatteryOptimizationIgnored: Boolean = false,
    onOpenBatterySettings: () -> Unit = {},
) {
    var phoneChecked by remember { mutableStateOf(false) }
    val batteryStatus by rememberBatteryStatus()

    fun done(step: GuideStep) = isGuideStepDone(step, phoneChecked, isBatteryOptimizationIgnored)

    fun visible(step: GuideStep) = isGuideStepVisible(step, phoneChecked, isBatteryOptimizationIgnored)

    val allDone = guideStepsDone(phoneChecked, isBatteryOptimizationIgnored)
    val visibleCount = GuideStep.entries.count { visible(it) }

    val scrollState = rememberScrollState()
    // 새 카드가 나타나면 그 카드가 보이도록 아래로 내린다. 펼침 애니메이션이 끝난 뒤 높이가 정해진다.
    LaunchedEffect(visibleCount) {
        if (visibleCount > 1) {
            delay(CARD_ENTER_MILLIS.toLong())
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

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
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GuideStep.entries.forEach { step ->
                AnimatedVisibility(
                    visible = visible(step),
                    enter = fadeIn(tween(CARD_ENTER_MILLIS)) + expandVertically(tween(CARD_ENTER_MILLIS)),
                ) {
                    GuideCheckCard(
                        content = step.content(),
                        checked = done(step),
                        onClick = when (step) {
                            // 한 번 확인하면 다시 눌러도 해제되지 않는다.
                            GuideStep.PHONE -> ({ phoneChecked = true })
                            // 실제로 제외돼야만 체크된다. 이미 제외돼 있으면 누를 일이 없다.
                            GuideStep.BATTERY -> ({ if (!isBatteryOptimizationIgnored) onOpenBatterySettings() })
                        },
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
        }

        // 충전기 연결은 강하게 권하되 강제하지는 않는다(체크 카드가 아니라 버튼 위 고정 안내 바).
        // 하단 토스트(SleepSnackbar)와 같은 모양으로 눈에 띄게 하고, 배터리가 부족하면 경고색으로 바꾼다.
        val batteryLow = isBatteryLow(batteryStatus.levelPercent)
        SleepNoticeBar(
            message = if (batteryLow) {
                stringResource(Res.string.sleep_guide_charger_tip_low, batteryStatus.levelPercent ?: 0)
            } else {
                stringResource(Res.string.sleep_guide_charger_tip)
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
    val borderColor = if (checked) primary else onBackground.copy(alpha = 0.2f)
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = SleepTheme.cardFill,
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
                    style = MaterialTheme.typography.bodyHighlight,
                    color = onBackground,
                )
                Text(
                    text = stringResource(content.descriptionRes),
                    style = MaterialTheme.typography.caption,
                    color = onBackground.copy(alpha = 0.75f),
                )
                Text(
                    text = stringResource(if (checked) content.doneRes else content.pendingRes),
                    style = MaterialTheme.typography.caption,
                    fontWeight = FontWeight.Bold,
                    color = if (checked) primary else onBackground.copy(alpha = 0.6f),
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
        tint = if (checked) primary else onBackground.copy(alpha = 0.3f),
        modifier = Modifier.size(IconSize.Default),
    )
}

/** 다음 카드가 나타나는 애니메이션 길이. */
private const val CARD_ENTER_MILLIS = 300
