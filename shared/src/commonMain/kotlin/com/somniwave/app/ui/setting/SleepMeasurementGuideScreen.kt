package com.somniwave.app.ui.setting

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.somniwave.app.platform.rememberBatteryStatus
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.ic_check
import com.somniwave.app.resources.permission_disclosure_mic_desc
import com.somniwave.app.resources.permission_disclosure_mic_title
import com.somniwave.app.resources.sleep_guide_charge_first
import com.somniwave.app.resources.sleep_guide_charger_connected
import com.somniwave.app.resources.sleep_guide_charger_desc
import com.somniwave.app.resources.sleep_guide_charger_tip
import com.somniwave.app.resources.sleep_guide_charger_title
import com.somniwave.app.resources.sleep_guide_dnd_desc
import com.somniwave.app.resources.sleep_guide_dnd_done
import com.somniwave.app.resources.sleep_guide_dnd_pending
import com.somniwave.app.resources.sleep_guide_dnd_title
import com.somniwave.app.resources.sleep_guide_low_battery_message
import com.somniwave.app.resources.sleep_guide_low_battery_title
import com.somniwave.app.resources.sleep_guide_mic_required
import com.somniwave.app.resources.sleep_guide_phone_desc
import com.somniwave.app.resources.sleep_guide_phone_done
import com.somniwave.app.resources.sleep_guide_phone_pending
import com.somniwave.app.resources.sleep_guide_phone_title
import com.somniwave.app.resources.sleep_guide_start_anyway
import com.somniwave.app.resources.sleep_guide_start_button
import com.somniwave.app.resources.sleep_guide_title
import com.somniwave.app.ui.component.CustomDialog
import com.somniwave.app.ui.component.DialogAction
import com.somniwave.app.ui.component.DialogEmphasis
import com.somniwave.app.ui.component.ScreenTopBar
import com.somniwave.app.ui.onboarding.OnboardingButton
import com.somniwave.app.ui.theme.IconSize
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.SleepTheme.background
import com.somniwave.app.ui.theme.SleepTheme.primary
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.caption
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

const val LOW_BATTERY_THRESHOLD_PERCENT = 20

enum class GuideStep { PHONE, CHARGER, DO_NOT_DISTURB }

fun isBatteryLow(batteryPercent: Int?): Boolean =
    batteryPercent != null && batteryPercent < LOW_BATTERY_THRESHOLD_PERCENT

fun guideStepsDone(phoneChecked: Boolean, chargerConnected: Boolean = false, doNotDisturbChecked: Boolean = false): Boolean = phoneChecked && chargerConnected && doNotDisturbChecked

fun isGuideStepDone(
    step: GuideStep,
    phoneChecked: Boolean,
    chargerConnected: Boolean = false,
    doNotDisturbChecked: Boolean = false,
): Boolean = when (step) {
    GuideStep.PHONE -> phoneChecked
    GuideStep.CHARGER -> chargerConnected
    GuideStep.DO_NOT_DISTURB -> doNotDisturbChecked
}

fun isGuideStepVisible(step: GuideStep, phoneChecked: Boolean): Boolean = true

@Composable
fun SleepMeasurementGuideContent(
    onBackClick: () -> Unit,
    onConfirm: () -> Unit = onBackClick,
    showStartButton: Boolean = false,
    showGuideCards: Boolean = true,
    micGranted: Boolean = true,
) {
    var phoneChecked by remember { mutableStateOf(false) }
    var visibleGuideStep by remember { mutableStateOf(0) }
    var doNotDisturbChecked by remember { mutableStateOf(false) }
    var showLowBatteryDialog by remember { mutableStateOf(false) }
    val batteryStatus by rememberBatteryStatus()
    val batteryLow = !batteryStatus.isCharging && isBatteryLow(batteryStatus.levelPercent)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(background)
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top))
            .navigationBarsPadding(),
    ) {
        ScreenTopBar(title = stringResource(Res.string.sleep_guide_title), onBackClick = onBackClick)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showGuideCards) {
                GuideCheckCard(
                    number = "01",
                    title = stringResource(Res.string.sleep_guide_phone_title),
                    description = stringResource(Res.string.sleep_guide_phone_desc),
                    status = stringResource(if (phoneChecked) Res.string.sleep_guide_phone_done else Res.string.sleep_guide_phone_pending),
                    checked = phoneChecked,
                    onClick = {
                        phoneChecked = true
                        visibleGuideStep = maxOf(visibleGuideStep, 1)
                    },
                )
                AnimatedVisibility(
                    visible = visibleGuideStep >= 1,
                    enter = fadeIn() + slideInVertically(initialOffsetY = { it / 3 }),
                ) {
                    GuideCheckCard(
                        number = "02",
                        title = stringResource(Res.string.sleep_guide_charger_title),
                        description = stringResource(Res.string.sleep_guide_charger_desc),
                        status = if (batteryStatus.isCharging) stringResource(Res.string.sleep_guide_charger_connected)
                        else stringResource(Res.string.sleep_guide_charger_tip),
                        checked = batteryStatus.isCharging,
                        onClick = { visibleGuideStep = maxOf(visibleGuideStep, 2) },
                    )
                }
                AnimatedVisibility(
                    visible = visibleGuideStep >= 2,
                    enter = fadeIn() + slideInVertically(initialOffsetY = { it / 3 }),
                ) {
                    GuideCheckCard(
                        number = "03",
                        title = stringResource(Res.string.sleep_guide_dnd_title),
                        description = stringResource(Res.string.sleep_guide_dnd_desc),
                        status = stringResource(if (doNotDisturbChecked) Res.string.sleep_guide_dnd_done else Res.string.sleep_guide_dnd_pending),
                        checked = doNotDisturbChecked,
                        onClick = { doNotDisturbChecked = true },
                    )
                }
            } else if (!micGranted) {
                GuideCheckCard(
                    number = "MIC",
                    title = stringResource(Res.string.permission_disclosure_mic_title),
                    description = stringResource(Res.string.permission_disclosure_mic_desc),
                    status = stringResource(Res.string.sleep_guide_mic_required),
                    checked = false,
                    onClick = {},
                )
            }
            Spacer(Modifier.height(8.dp))
        }

        if (showStartButton) {
            Box(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                OnboardingButton(
                    text = stringResource(Res.string.sleep_guide_start_button),
                    enabled = true,
                    onClick = {
                        if (batteryLow) showLowBatteryDialog = true else onConfirm()
                    },
                )
            }
        }
    }

    if (showLowBatteryDialog) {
        CustomDialog(
            onDismissRequest = { showLowBatteryDialog = false },
            title = stringResource(Res.string.sleep_guide_low_battery_title),
            message = stringResource(Res.string.sleep_guide_low_battery_message),
            confirm = DialogAction(
                text = stringResource(Res.string.sleep_guide_start_anyway),
                emphasis = DialogEmphasis.Filled,
                onClick = {
                    showLowBatteryDialog = false
                    onConfirm()
                },
            ),
            dismiss = DialogAction(
                text = stringResource(Res.string.sleep_guide_charge_first),
                onClick = { showLowBatteryDialog = false },
            ),
        )
    }
}

@Composable
private fun GuideCheckCard(
    number: String,
    title: String,
    description: String,
    status: String,
    checked: Boolean,
    onClick: (() -> Unit)?,
) {
    val borderColor = if (checked) primary else SleepTheme.textTertiary
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(enabled = onClick != null) { onClick?.invoke() },
        shape = RoundedCornerShape(16.dp),
        color = SleepTheme.surface,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(shape = CircleShape, color = SleepTheme.primaryContainer, modifier = Modifier.size(36.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Text(number, style = MaterialTheme.typography.caption, color = primary, fontWeight = FontWeight.Bold)
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(title, style = MaterialTheme.typography.body, color = SleepTheme.textPrimary)
                Text(description, style = MaterialTheme.typography.caption, color = SleepTheme.textSecondary)
                Text(
                    status,
                    style = MaterialTheme.typography.caption,
                    fontWeight = if (checked) FontWeight.Bold else FontWeight.Normal,
                    color = if (checked) primary else SleepTheme.textSecondary,
                )
            }
            if (checked) {
                Icon(
                    painter = painterResource(Res.drawable.ic_check),
                    contentDescription = null,
                    tint = primary,
                    modifier = Modifier.size(IconSize.Default),
                )
            }
        }
    }
}
