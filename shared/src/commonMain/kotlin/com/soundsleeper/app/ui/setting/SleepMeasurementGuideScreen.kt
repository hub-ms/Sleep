package com.soundsleeper.app.ui.setting

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.soundsleeper.app.platform.rememberBatteryStatus
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.ic_check
import com.soundsleeper.app.resources.logo_moon
import com.soundsleeper.app.resources.sleep_guide_all_confirmed
import com.soundsleeper.app.resources.sleep_guide_battery_desc
import com.soundsleeper.app.resources.sleep_guide_battery_done
import com.soundsleeper.app.resources.sleep_guide_battery_pending
import com.soundsleeper.app.resources.sleep_guide_battery_title
import com.soundsleeper.app.resources.sleep_guide_charger_desc
import com.soundsleeper.app.resources.sleep_guide_charger_done
import com.soundsleeper.app.resources.sleep_guide_charger_low_desc
import com.soundsleeper.app.resources.sleep_guide_charger_pending
import com.soundsleeper.app.resources.sleep_guide_charger_title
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
import com.soundsleeper.app.ui.theme.SleepTheme.onPrimary
import com.soundsleeper.app.ui.theme.SleepTheme.primary
import com.soundsleeper.app.ui.theme.caption
import com.soundsleeper.app.ui.theme.sectionTitle
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** 잠들기 전에 해야 할 일. 이 순서대로 하나씩 나타난다. */
enum class GuideStep {
    /** 휴대폰을 베개 옆 매트리스 위에 둔다. 카드를 눌러 확인한다. */
    PHONE,

    /** 배터리 최적화에서 제외한다. 실제로 제외돼야 체크된다. */
    BATTERY,

    /**
     * 충전기 연결 권장. 배터리가 [LOW_BATTERY_THRESHOLD_PERCENT]% 미만일 때만 나타나는 **권장** 카드라
     * 측정 시작을 막지 않는다. 충전기를 연결하면 체크 표시만 바뀐다.
     */
    CHARGER,
}

/** 이 값 미만이면 충전기 연결을 권장한다. */
const val LOW_BATTERY_THRESHOLD_PERCENT = 30

/** 측정을 시작하려면 반드시 끝내야 하는 단계. 충전기는 권장일 뿐이라 빠진다. */
val requiredGuideSteps: List<GuideStep> = listOf(GuideStep.PHONE, GuideStep.BATTERY)

/** 배터리 잔량으로 충전 권장 카드를 띄울지. 잔량을 모르면(null) 띄우지 않는다. */
fun isChargerRecommended(batteryPercent: Int?): Boolean =
    batteryPercent != null && batteryPercent < LOW_BATTERY_THRESHOLD_PERCENT

/** [step] 이 끝났는지. 배터리·충전기는 사용자가 누른 것이 아니라 **실제 기기 상태**로 판정한다. */
fun isGuideStepDone(
    step: GuideStep,
    phoneChecked: Boolean,
    batteryIgnored: Boolean,
    charging: Boolean,
): Boolean = when (step) {
    GuideStep.PHONE -> phoneChecked
    GuideStep.BATTERY -> batteryIgnored
    GuideStep.CHARGER -> charging
}

/** 필수 단계(휴대폰 위치·배터리 최적화 제외)가 끝나면 "모두 확인했어요" 버튼이 켜진다. 충전은 요구하지 않는다. */
fun guideStepsDone(phoneChecked: Boolean, batteryIgnored: Boolean): Boolean =
    requiredGuideSteps.all { isGuideStepDone(it, phoneChecked, batteryIgnored, charging = false) }

/**
 * 앞 필수 단계가 모두 끝나야 그 단계 카드가 보인다. 첫 단계는 항상 보인다.
 * 충전 카드는 여기에 더해 배터리가 부족할 때([isChargerRecommended])만 보인다.
 */
fun isGuideStepVisible(
    step: GuideStep,
    phoneChecked: Boolean,
    batteryIgnored: Boolean,
    batteryPercent: Int?,
): Boolean {
    val previousDone = requiredGuideSteps
        .takeWhile { it != step }
        .all { isGuideStepDone(it, phoneChecked, batteryIgnored, charging = false) }
    return when (step) {
        GuideStep.CHARGER -> previousDone && isChargerRecommended(batteryPercent)
        else -> previousDone
    }
}

private data class GuideStepContent(
    val titleRes: StringResource,
    val descriptionRes: StringResource,
    /** 아직 안 끝났을 때 카드 아래에 보이는 안내("눌러서…", "연결하면 자동으로…"). */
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
    GuideStep.CHARGER -> GuideStepContent(
        titleRes = Res.string.sleep_guide_charger_title,
        descriptionRes = Res.string.sleep_guide_charger_desc,
        pendingRes = Res.string.sleep_guide_charger_pending,
        doneRes = Res.string.sleep_guide_charger_done,
    )
}

/**
 * 수면 측정 가이드 — 잠들기 전에 할 일을 카드 한 장씩 보여준다. 카드가 체크되면 다음 카드가
 * 아래에 나타난다. 휴대폰 위치 → 배터리 최적화 제외를 마치면 아래 버튼이 켜진다.
 *
 * 충전기 연결은 강제하지 않는다. 배터리가 [LOW_BATTERY_THRESHOLD_PERCENT]% 미만일 때만 권장 카드로
 * 보여주고, 연결하지 않아도 측정을 시작할 수 있다.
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
    val isCharging = batteryStatus.isCharging

    fun done(step: GuideStep) =
        isGuideStepDone(step, phoneChecked, isBatteryOptimizationIgnored, isCharging)

    fun visible(step: GuideStep) =
        isGuideStepVisible(step, phoneChecked, isBatteryOptimizationIgnored, batteryStatus.levelPercent)

    val allDone = guideStepsDone(phoneChecked, isBatteryOptimizationIgnored)
    val visibleCount = GuideStep.entries.count { visible(it) }

    // 위쪽 일러스트는 필수 단계가 모두 끝났는지를 보여준다.
    val activeDone = allDone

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
            GuideIllustration(isDone = activeDone)

            GuideStep.entries.forEach { step ->
                AnimatedVisibility(
                    visible = visible(step),
                    enter = fadeIn(tween(CARD_ENTER_MILLIS)) + expandVertically(tween(CARD_ENTER_MILLIS)),
                ) {
                    GuideCheckCard(
                        content = step.content(),
                        description = if (step == GuideStep.CHARGER) {
                            stringResource(
                                Res.string.sleep_guide_charger_low_desc,
                                batteryStatus.levelPercent ?: 0,
                            )
                        } else {
                            null
                        },
                        checked = done(step),
                        onClick = when (step) {
                            GuideStep.PHONE -> ({ phoneChecked = !phoneChecked })
                            // 실제로 제외돼야만 체크된다. 이미 제외돼 있으면 누를 일이 없다.
                            GuideStep.BATTERY -> ({ if (!isBatteryOptimizationIgnored) onOpenBatterySettings() })
                            // 누르는 것으로는 체크되지 않는다 — 충전기를 연결하면 자동으로 체크된다.
                            GuideStep.CHARGER -> null
                        },
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
        }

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
 * 할 일 카드 한 장: 제목, 설명, 아래 상태 줄(아직이면 할 일 안내, 끝나면 완료 문구), 오른쪽 체크.
 * [onClick]이 null 이면 누를 수 없는 카드다(기기 상태로만 체크되는 단계).
 */
@Composable
private fun GuideCheckCard(
    content: GuideStepContent,
    checked: Boolean,
    onClick: (() -> Unit)?,
    /** 설명을 문자열 리소스 대신 직접 넣을 때(배터리 잔량처럼 값이 들어가는 경우). */
    description: String? = null,
) {
    val shape = RoundedCornerShape(16.dp)
    val borderColor = if (checked) primary else onBackground.copy(alpha = 0.2f)
    val cardModifier = Modifier.fillMaxWidth()
    val body: @Composable () -> Unit = {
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
                    style = MaterialTheme.typography.sectionTitle,
                    color = onBackground,
                )
                Text(
                    text = description ?: stringResource(content.descriptionRes),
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
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = cardModifier,
            shape = shape,
            color = SleepTheme.cardFill,
            border = BorderStroke(if (checked) 2.dp else 1.dp, borderColor),
        ) { body() }
    } else {
        Surface(
            modifier = cardModifier,
            shape = shape,
            color = SleepTheme.cardFill,
            border = BorderStroke(if (checked) 2.dp else 1.dp, borderColor),
        ) { body() }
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

@Composable
private fun GuideIllustration(isDone: Boolean) {
    Box(
        modifier = Modifier.fillMaxWidth().height(180.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Image(
                painter = painterResource(Res.drawable.logo_moon),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(140.dp)
                    .aspectRatio(1f)
                    .alpha(if (isDone) 1f else 0.7f),
            )
            if (isDone) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 80.dp, bottom = 12.dp)
                        .size(32.dp)
                        .background(primary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_check),
                        contentDescription = null,
                        tint = onPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

/** 다음 카드가 나타나는 애니메이션 길이. */
private const val CARD_ENTER_MILLIS = 300
