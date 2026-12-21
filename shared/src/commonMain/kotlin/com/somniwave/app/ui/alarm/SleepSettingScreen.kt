package com.somniwave.app.ui.alarm

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.somniwave.app.domain.model.Alarm
import com.somniwave.app.enum_.PermissionType
import com.somniwave.app.platform.OnAppResumed
import com.somniwave.app.platform.PlatformBackHandler
import com.somniwave.app.platform.rememberPermissionHandler
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.alarm_sound_enable_first_hint
import com.somniwave.app.resources.alarm_sound_label
import com.somniwave.app.resources.alarm_sound_settings_title
import com.somniwave.app.resources.alarm_time_setting_description
import com.somniwave.app.resources.alarm_vibration_label
import com.somniwave.app.resources.alarm_volume_hint_high
import com.somniwave.app.resources.alarm_volume_hint_max
import com.somniwave.app.resources.alarm_volume_hint_mid
import com.somniwave.app.resources.alarm_volume_hint_very_low
import com.somniwave.app.resources.alarm_volume_hint_vibration_off
import com.somniwave.app.resources.alarm_volume_hint_vibration_on
import com.somniwave.app.resources.bedtime_reminder_delay_hint
import com.somniwave.app.resources.bedtime_reminder_label
import com.somniwave.app.resources.bedtime_reminder_permission_message
import com.somniwave.app.resources.bedtime_reminder_permission_open_settings
import com.somniwave.app.resources.bedtime_reminder_permission_title
import com.somniwave.app.resources.bedtime_setting_description
import com.somniwave.app.resources.change_alarm_sound
import com.somniwave.app.resources.common_cancel
import com.somniwave.app.resources.common_later
import com.somniwave.app.resources.common_off
import com.somniwave.app.resources.exact_alarm_permission_message
import com.somniwave.app.resources.exact_alarm_permission_open_settings
import com.somniwave.app.resources.exact_alarm_permission_title
import com.somniwave.app.resources.ic_alarm
import com.somniwave.app.resources.ic_caret_right
import com.somniwave.app.resources.ic_moon
import com.somniwave.app.resources.ic_music
import com.somniwave.app.resources.ic_volume_high
import com.somniwave.app.resources.ic_volume_low
import com.somniwave.app.resources.ic_volume_mute
import com.somniwave.app.resources.music_timer_minutes_format
import com.somniwave.app.resources.mypage_sleep_alarm_setting
import com.somniwave.app.resources.setting_alarm
import com.somniwave.app.resources.setting_smart_alarm
import com.somniwave.app.resources.smart_alarm_premium_hint
import com.somniwave.app.resources.smart_alarm_range_desc_common
import com.somniwave.app.resources.volume_level_label
import com.somniwave.app.resources.wake_label
import com.somniwave.app.ui.component.CircleCanvas
import com.somniwave.app.ui.component.PillBadge
import com.somniwave.app.ui.component.CustomDialog
import com.somniwave.app.ui.component.DialTrack
import com.somniwave.app.ui.component.DialogAction
import com.somniwave.app.ui.component.DialogEmphasis
import com.somniwave.app.ui.component.PillChipGroup
import com.somniwave.app.ui.component.ScreenTopBar
import com.somniwave.app.ui.component.SelectableCard
import com.somniwave.app.ui.component.SleepSnackbarHost
import com.somniwave.app.ui.component.ToggleSettingItem
import com.somniwave.app.ui.theme.IconSize
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.SleepTheme.background
import com.somniwave.app.ui.theme.SleepTheme.primary
import com.somniwave.app.ui.theme.SleepTheme.secondary
import com.somniwave.app.ui.theme.SleepTheme.surface
import com.somniwave.app.ui.theme.SleepTheme.textPrimary
import com.somniwave.app.ui.theme.SleepTheme.textSecondary
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.caption
import com.somniwave.app.ui.theme.title
import com.somniwave.app.util.DateTimeUtil.to24TimeString
import com.somniwave.app.util.DateTimeUtil.toLocalDateTime
import com.somniwave.app.util.ResourceMapper
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

private val DISABLED_TINT: Color
    @Composable get() = SleepTheme.textDisabled

enum class Setting(val labelRes: StringResource) {
    BEDTIME_REMINDER(Res.string.bedtime_reminder_label),
    ALARM(Res.string.setting_alarm),
    SMART_ALARM(Res.string.setting_smart_alarm)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepSettingContent(
    alarmState: AlarmContract.State,
    onChangeAlarmHour: (Int) -> Unit,
    onChangeAlarmMinute: (Int, Int) -> Unit,
    onChangeReminderHour: (Int) -> Unit,
    onChangeReminderMinute: (Int, Int) -> Unit,
    onToggleAlarm: () -> Unit,
    onSelectAlarmSound: (Alarm.Sound) -> Unit,
    onChangeVolume: (Float) -> Unit,
    onToggleSmartAlarm: () -> Unit,
    onSelectSmartAlarmRange: (Int) -> Unit,
    onToggleSleepReminder: (Boolean) -> Unit,
    onStopAlarmPreview: () -> Unit = {},
    onToggleVibration: () -> Unit = {},
    onBackClick: () -> Unit = {},
) {
    var showSoundSelection by remember { mutableStateOf(false) }
    PlatformBackHandler(enabled = showSoundSelection) {
        showSoundSelection = false
        onStopAlarmPreview()
    }
    val snackbarHostState = remember { SnackbarHostState() }
    fun adjustWakeTime(deltaMinutes: Int) {
        val total = (alarmState.alarmHour * 60 + alarmState.alarmMinute + deltaMinutes + 1440) % 1440
        onChangeAlarmHour(total / 60)
        onChangeAlarmMinute(total % 60, 0)
    }

    fun adjustBedtimeReminder(deltaMinutes: Int) {
        val total = (alarmState.reminderHour * 60 + alarmState.reminderMinute + deltaMinutes + 1440) % 1440
        onChangeReminderHour(total / 60)
        onChangeReminderMinute(total % 60, 0)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(background)
            .systemBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ScreenTopBar(
                title = stringResource(Res.string.mypage_sleep_alarm_setting),
                onBackClick = onBackClick,
            )
            AlarmStatusCard(
                alarmState = alarmState,
                onChangeAlarmSound = {
                    showSoundSelection = true
                }
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    PickerStateIcon(
                        painter = painterResource(Res.drawable.ic_moon),
                        contentDescription = stringResource(Res.string.bedtime_setting_description),
                        activeColor = primary,
                        isEnabled = alarmState.isReminderEnabled,
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        QuickTimeAdjustmentControls(
                            onAdjust = ::adjustBedtimeReminder,
                            isEnabled = alarmState.isReminderEnabled,
                        )
                        CommonTimeSection(
                            pickerKey = "reminder",
                            selectedHour = alarmState.reminderHour,
                            selectedMinute = alarmState.reminderMinute,
                            isEnabled = alarmState.isReminderEnabled,
                            shadowColor = primary,
                            onChangeHour = onChangeReminderHour,
                            onChangeMinute = onChangeReminderMinute,
                            minuteStep = 5,
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    PickerStateIcon(
                        painter = painterResource(Res.drawable.ic_alarm),
                        contentDescription = stringResource(Res.string.alarm_time_setting_description),
                        activeColor = secondary,
                        isEnabled = alarmState.isAlarmEnabled,
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        QuickTimeAdjustmentControls(
                            onAdjust = ::adjustWakeTime,
                            isEnabled = alarmState.isAlarmEnabled,
                        )
                        CommonTimeSection(
                            pickerKey = "alarm",
                            selectedHour = alarmState.alarmHour,
                            selectedMinute = alarmState.alarmMinute,
                            isEnabled = alarmState.isAlarmEnabled,
                            shadowColor = secondary,
                            onChangeHour = onChangeAlarmHour,
                            onChangeMinute = onChangeAlarmMinute,
                        )
                    }
                }
            }
            AlarmTopStatusSection(
                alarmState = alarmState,
                onToggleAlarm = onToggleAlarm,
                onToggleSmartAlarm = onToggleSmartAlarm,
                onSelectSmartAlarmRange = onSelectSmartAlarmRange,
                onToggleSleepReminder = onToggleSleepReminder,
                snackbarHostState = snackbarHostState,
            )
            SleepSnackbarHost(hostState = snackbarHostState)
        }
        if (showSoundSelection) {
            AlarmSoundSettingsPage(
                alarmState = alarmState,
                onSelectAlarmSound = onSelectAlarmSound,
                onChangeVolume = onChangeVolume,
                onToggleVibration = onToggleVibration,
                onBackClick = {
                    showSoundSelection = false
                    onStopAlarmPreview()
                },
            )
        }
    }
}

@Composable
private fun QuickTimeAdjustmentControls(
    onAdjust: (Int) -> Unit,
    isEnabled: Boolean,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(-30, -10).forEach { delta ->
                PillBadge(
                    text = if (delta < 0) "−${-delta}분" else "+${delta}분",
                    onClick = { if (isEnabled) onAdjust(delta) },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
                    containerColor = if (isEnabled) SleepTheme.primaryContainer else SleepTheme.surface,
                    contentColor = if (isEnabled) SleepTheme.onPrimaryContainer else SleepTheme.textDisabled,
                    borderColor = if (isEnabled) SleepTheme.primary else SleepTheme.textDisabled,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(10, 30).forEach { delta ->
                PillBadge(
                    text = "+${delta}분",
                    onClick = { if (isEnabled) onAdjust(delta) },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
                    containerColor = if (isEnabled) SleepTheme.primaryContainer else SleepTheme.surface,
                    contentColor = if (isEnabled) SleepTheme.onPrimaryContainer else SleepTheme.textDisabled,
                    borderColor = if (isEnabled) SleepTheme.primary else SleepTheme.textDisabled,
                )
            }
        }
    }
}

@Composable
private fun AlarmSoundSettingsPage(
    alarmState: AlarmContract.State,
    onSelectAlarmSound: (Alarm.Sound) -> Unit,
    onChangeVolume: (Float) -> Unit,
    onToggleVibration: () -> Unit,
    onBackClick: () -> Unit,
) {
    var currentVolume by remember(alarmState.appVolume) {
        mutableFloatStateOf(snapVolume(alarmState.appVolume))
    }
    var selectedVolume by remember { mutableFloatStateOf(snapVolume(currentVolume)) }
    LaunchedEffect(currentVolume) { selectedVolume = snapVolume(currentVolume) }
    val vibrating = alarmState.isVibrationEnabled
    val shownVolume by animateFloatAsState(
        targetValue = if (vibrating) 0f else currentVolume,
        label = "alarmVolume",
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(background),
    ) {
        ScreenTopBar(
            title = stringResource(Res.string.alarm_sound_settings_title),
            onBackClick = onBackClick,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(Res.string.alarm_sound_label),
                style = MaterialTheme.typography.title,
                color = textPrimary,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            )
            alarmState.alarmSounds.forEach { sound ->
                SelectableCard(
                    text = stringResource(ResourceMapper.getAlarmTitleRes(sound.id)),
                    isSelected = sound.id == alarmState.selectedAlarmSound.id,
                    onClick = { onSelectAlarmSound(sound) },
                )
            }
            Box(modifier = Modifier.fillMaxWidth()) {
                ToggleSettingItem(
                    title = stringResource(Res.string.alarm_vibration_label),
                    checked = vibrating,
                    onCheckedChange = { onToggleVibration() },
                    titleStyle = MaterialTheme.typography.title,
                )
            }
            Text(
                text = stringResource(Res.string.volume_level_label),
                style = MaterialTheme.typography.title,
                color = textPrimary,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "${if (vibrating) 0 else (selectedVolume * 100).roundToInt()}",
                    style = MaterialTheme.typography.body,
                    color = SleepTheme.textPrimary,
                    modifier = Modifier.width(VOLUME_VALUE_TEXT_WIDTH),
                    textAlign = TextAlign.Center,
                )
                DialTrack(
                    modifier = Modifier.alpha(if (vibrating) 0.4f else 1f),
                    fraction = shownVolume,
                    dotCount = 10,
                    progressBrush = Brush.horizontalGradient(listOf(primary, secondary)),
                    trackColor = SleepTheme.textTertiary,
                    dotColor = SleepTheme.textTertiary,
                    selectedItem = shownVolume,
                    fillFromEnd = false,
                    onSelectItem = { targetVolume ->
                        if (!vibrating) {
                            currentVolume = targetVolume
                            onChangeVolume(targetVolume)
                        }
                    },
                    fractionToItem = ::snapVolume,
                ) {
                    Surface(
                        modifier = Modifier.size(32.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = SleepTheme.textPrimary,
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                modifier = Modifier.size(IconSize.Default),
                                painter = volumeIconFor(shownVolume),
                                contentDescription = null,
                                tint = primary,
                            )
                        }
                    }
                }
            }
            val (levelHint, vibrationHint) = alarmVolumeHints(
                volumePercent = (selectedVolume * 100).roundToInt(),
                vibrationEnabled = vibrating,
            )
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                levelHint?.let {
                    Text(
                        text = stringResource(it),
                        style = MaterialTheme.typography.body,
                        color = textSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
                Text(
                    text = stringResource(vibrationHint),
                    style = MaterialTheme.typography.body,
                    color = textSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
@ExperimentalMaterial3Api
fun AlarmTopStatusSection(
    alarmState: AlarmContract.State,
    onToggleAlarm: () -> Unit,
    onToggleSmartAlarm: () -> Unit,
    onSelectSmartAlarmRange: (Int) -> Unit,
    onToggleSleepReminder: (Boolean) -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val scrollState = rememberScrollState()

    var reminderPermissionRequested by rememberSaveable { mutableStateOf(false) }
    var reminderPermissionRequestPending by remember { mutableStateOf(false) }
    var reminderSettingsPending by remember { mutableStateOf(false) }
    var exactAlarmSettingsPending by remember { mutableStateOf(false) }
    var showReminderPermissionDialog by remember { mutableStateOf(false) }
    val permissionHandler = rememberPermissionHandler { type, granted ->
        if (type == PermissionType.NOTIFICATION && reminderPermissionRequestPending) {
            reminderPermissionRequestPending = false
            if (granted) {
                onToggleSleepReminder(true)
            } else {
                showReminderPermissionDialog = true
            }
        }
    }
    var showExactAlarmPermissionDialog by remember { mutableStateOf(false) }

    OnAppResumed {
        val exactAlarmAllowed = permissionHandler.isExactAlarmAllowed()
        if (exactAlarmSettingsPending) {
            exactAlarmSettingsPending = false
            if (exactAlarmAllowed && !alarmState.isAlarmEnabled) onToggleAlarm()
        }
        if (alarmState.isAlarmEnabled && !exactAlarmAllowed) {
            onToggleAlarm()
        }
        val notificationAllowed = permissionHandler.checkPermissionState().notification
        if (reminderSettingsPending) {
            reminderSettingsPending = false
            onToggleSleepReminder(notificationAllowed)
        } else if (alarmState.isReminderEnabled && !notificationAllowed) {
            // 사용자가 앱 설정 화면에서 알림 권한을 직접 끄고 돌아온 경우에도
            // 예약 토글과 실제 OS 권한 상태가 어긋나지 않도록 즉시 해제한다.
            onToggleSleepReminder(false)
        }
    }

    if (showExactAlarmPermissionDialog) {
        CustomDialog(
            onDismissRequest = { showExactAlarmPermissionDialog = false },
            title = stringResource(Res.string.exact_alarm_permission_title),
            message = stringResource(Res.string.exact_alarm_permission_message),
            confirm = DialogAction(
                text = stringResource(Res.string.exact_alarm_permission_open_settings),
                emphasis = DialogEmphasis.Filled,
                onClick = {
                    showExactAlarmPermissionDialog = false
                    exactAlarmSettingsPending = true
                    permissionHandler.openExactAlarmSettings()
                },
            ),
            dismiss = DialogAction(
                text = stringResource(Res.string.common_cancel),
                onClick = { showExactAlarmPermissionDialog = false },
            ),
        )
    }
    if (showReminderPermissionDialog) {
        CustomDialog(
            onDismissRequest = { showReminderPermissionDialog = false },
            title = stringResource(Res.string.bedtime_reminder_permission_title),
            message = stringResource(Res.string.bedtime_reminder_permission_message),
            confirm = DialogAction(
                text = stringResource(Res.string.bedtime_reminder_permission_open_settings),
                emphasis = DialogEmphasis.Filled,
                onClick = {
                    showReminderPermissionDialog = false
                    reminderSettingsPending = true
                    permissionHandler.openNotificationSettings()
                },
            ),
            dismiss = DialogAction(
                text = stringResource(Res.string.common_later),
                onClick = {
                    showReminderPermissionDialog = false
                    onToggleSleepReminder(false)
                },
            ),
        )
    }

    Surface(
        modifier = Modifier
            .padding(8.dp)
            .fillMaxWidth()
            .wrapContentHeight()
            .background(
                color = surface,
                shape = RoundedCornerShape(16.dp)
            ),
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier
                .padding(8.dp)
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ToggleSettingItem(
                title = stringResource(Setting.BEDTIME_REMINDER.labelRes),
                checked = alarmState.isReminderEnabled,
                onCheckedChange = { enabled ->
                    if (!enabled) {
                        reminderPermissionRequestPending = false
                        onToggleSleepReminder(false)
                    } else {
                        val current = permissionHandler.checkPermissionState()
                        if (current.notification) {
                            onToggleSleepReminder(true)
                        } else if (reminderPermissionRequested) {
                            showReminderPermissionDialog = true
                        } else {
                            reminderPermissionRequested = true
                            reminderPermissionRequestPending = true
                            permissionHandler.request(PermissionType.NOTIFICATION)
                        }
                    }
                }
            )
            Text(
                text = stringResource(Res.string.bedtime_reminder_delay_hint),
                style = MaterialTheme.typography.caption,
                color = SleepTheme.textSecondary,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            )
            ToggleSettingItem(
                title = stringResource(Setting.ALARM.labelRes),
                checked = alarmState.isAlarmEnabled,
                onCheckedChange = { enabled ->
                    if (!enabled) {
                        onToggleAlarm()
                    } else if (permissionHandler.isExactAlarmAllowed()) {
                        onToggleAlarm()
                    } else {
                        showExactAlarmPermissionDialog = true
                    }
                }
            )

            if (alarmState.isAlarmEnabled && alarmState.isSmartAlarmAvailable) {
                ToggleSettingItem(
                    title = stringResource(Setting.SMART_ALARM.labelRes),
                    checked = alarmState.isSmartAlarmEnabled && !alarmState.isSmartAlarmLocked,
                    onCheckedChange = {
                        onToggleSmartAlarm()
                    },
                    trailingHint = if (alarmState.isSmartAlarmLocked) stringResource(Res.string.smart_alarm_premium_hint) else null,
                    enabled = !alarmState.isSmartAlarmLocked,
                    onLockedClick = onToggleSmartAlarm,
                )
                if (alarmState.isSmartAlarmEnabled && !alarmState.isSmartAlarmLocked) {
                    val sortedRanges =
                        remember(alarmState.smartAlarmRangeList) { alarmState.smartAlarmRangeList.sorted() }

                    if (sortedRanges.isNotEmpty()) {
                        val selectedMinutes = alarmState.selectedSmartAlarmRange
                            .takeIf { it in sortedRanges } ?: sortedRanges.first()

                        PillChipGroup(
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                            items = sortedRanges,
                            selectedItem = selectedMinutes,
                            selectedTextBold = true,
                            onSelectItem = { option ->
                                onSelectSmartAlarmRange(option)
                            },
                        ) { option ->
                            stringResource(Res.string.music_timer_minutes_format, option)
                        }
                        val alarmMinutesOfDay = alarmState.alarmHour * 60 + alarmState.alarmMinute
                        Text(
                            text = stringResource(
                                Res.string.smart_alarm_range_desc_common,
                                (alarmMinutesOfDay - selectedMinutes).toLocalDateTime().to24TimeString(),
                                alarmMinutesOfDay.toLocalDateTime().to24TimeString(),
                            ),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.caption,
                            color = textSecondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PickerStateIcon(
    painter: Painter,
    contentDescription: String,
    activeColor: Color,
    isEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val tint by animateColorAsState(
        targetValue = if (isEnabled) activeColor else DISABLED_TINT,
        label = "pickerIconTint"
    )
    Box(
        modifier = modifier.size(IconSize.Large),
        contentAlignment = Alignment.Center
    ) {
        if (isEnabled) {
            Icon(
                painter = painter,
                contentDescription = null,
                tint = activeColor,
                modifier = Modifier.size(IconSize.Large).blur(4.dp)
            )
        }
        Icon(
            painter = painter,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(IconSize.Large)
        )
    }
}

@Composable
fun AlarmStatusCard(
    alarmState: AlarmContract.State,
    onChangeAlarmSound: (() -> Unit)? = null,
    outerPadding: PaddingValues = PaddingValues(8.dp),
) {
    Surface(
        modifier = Modifier
            .padding(outerPadding)
            .fillMaxWidth()
            .wrapContentHeight(),
        shape = RoundedCornerShape(16.dp),
        color = surface,
        border = BorderStroke(2.dp, primary),
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                BedtimeStatusColumn(
                    modifier = Modifier.weight(1f),
                    alarmState = alarmState,
                )
                WakeStatusColumn(
                    modifier = Modifier.weight(2f),
                    alarmState = alarmState,
                )
            }
            AlarmSoundRow(
                alarmState = alarmState,
                selectedAlarm = alarmState.selectedAlarmSound,
                onChangeAlarmSound = onChangeAlarmSound,
            )
        }
    }
}

@Composable
private fun BedtimeStatusColumn(
    alarmState: AlarmContract.State,
    modifier: Modifier = Modifier,
) {
    val reminderMinutes =
        (alarmState.reminderHour * 60 + alarmState.reminderMinute).toLocalDateTime()
    val offText = stringResource(Res.string.common_off)
    val reminderString =
        if (!alarmState.isReminderEnabled) offText else reminderMinutes.to24TimeString()
    StatusColumn(
        modifier = modifier,
        isEnabled = alarmState.isReminderEnabled,
        icon = painterResource(Res.drawable.ic_moon),
        iconTint = if (alarmState.isReminderEnabled) primary else DISABLED_TINT,
        label = stringResource(Res.string.bedtime_reminder_label),
        value = reminderString,
    )
}

@Composable
private fun WakeStatusColumn(
    alarmState: AlarmContract.State,
    modifier: Modifier = Modifier,
) {
    val alarmMinutes = alarmState.alarmHour * 60 + alarmState.alarmMinute
    val offText = stringResource(Res.string.common_off)
    val alarmString = if (!alarmState.isAlarmEnabled) offText
    else {
        val smartStart = (alarmMinutes - alarmState.selectedSmartAlarmRange).toLocalDateTime()
        val smartEnd = alarmMinutes.toLocalDateTime()
        if (alarmState.isSmartAlarmEnabled) "${smartStart.to24TimeString()}~${smartEnd.to24TimeString()}" else smartEnd.to24TimeString()
    }
    StatusColumn(
        modifier = modifier,
        isEnabled = alarmState.isAlarmEnabled,
        icon = painterResource(Res.drawable.ic_alarm),
        iconTint = if (alarmState.isAlarmEnabled) secondary else DISABLED_TINT,
        label = stringResource(Res.string.wake_label),
        value = alarmString,
    )
}

@Composable
private fun StatusColumn(
    icon: Painter,
    isEnabled: Boolean,
    iconTint: Color,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier.size(IconSize.Default),
                contentAlignment = Alignment.Center
            ) {
                if (isEnabled) {
                    Icon(
                        painter = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(IconSize.Default).blur(4.dp)
                    )
                }
                Icon(
                    painter = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(IconSize.Default)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.caption,
                color = textSecondary
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.title,
            color = textPrimary,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun AlarmSoundRow(
    alarmState: AlarmContract.State,
    selectedAlarm: Alarm.Sound,
    onChangeAlarmSound: (() -> Unit)? = null,
) {
    val canChange = onChangeAlarmSound != null && alarmState.isAlarmEnabled
    val changeLabel = stringResource(Res.string.change_alarm_sound)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (canChange) Modifier.clickable(onClickLabel = changeLabel, role = Role.Button) { onChangeAlarmSound?.invoke() }
                else Modifier
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier.size(IconSize.Default),
            contentAlignment = Alignment.Center
        ) {
            if (alarmState.isAlarmEnabled) {
                Icon(
                    painter = painterResource(Res.drawable.ic_music),
                    contentDescription = null,
                    tint = primary,
                    modifier = Modifier.size(IconSize.Default).blur(4.dp)
                )
            }
            Icon(
                modifier = Modifier.size(IconSize.Default),
                painter = painterResource(Res.drawable.ic_music),
                contentDescription = null,
                tint = if (alarmState.isAlarmEnabled) primary else DISABLED_TINT
            )
        }
        Text(
            text = if (alarmState.isAlarmEnabled) {
                stringResource(ResourceMapper.getAlarmTitleRes(selectedAlarm.id))
            } else {
                stringResource(Res.string.alarm_sound_enable_first_hint)
            },
            style = MaterialTheme.typography.body,
            color = textSecondary,
            maxLines = if (alarmState.isAlarmEnabled) 1 else 2,
            modifier = Modifier
                .weight(1f)
                .then(if (alarmState.isAlarmEnabled) Modifier.basicMarquee() else Modifier),
        )
        if (canChange) {
            Icon(
                modifier = Modifier.size(IconSize.Default),
                painter = painterResource(Res.drawable.ic_caret_right),
                contentDescription = null,
                tint = SleepTheme.iconPrimary
            )
        }
    }
}

@Composable
fun CommonTimeSection(
    pickerKey: String,
    selectedHour: Int,
    selectedMinute: Int,
    isEnabled: Boolean,
    shadowColor: Color,
    onChangeHour: (Int) -> Unit,
    onChangeMinute: (Int, Int) -> Unit,
    digitColor: Color = textPrimary,
    scrollEnabled: Boolean = true,
    showNeighbors: Boolean = true,
    onLiveHour: ((Int) -> Unit)? = null,
    onLiveMinute: ((Int) -> Unit)? = null,
    minuteStep: Int = 1,
    unitLabels: Boolean = false,
) {
    val safeMinuteStep = minuteStep.coerceIn(1, 60)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        CommonTimePicker(
            pickerKey = pickerKey,
            isEnabled = isEnabled,
            items = (0..23).toList(),
            selectedValue = selectedHour,
            shadowColor = shadowColor,
            onValueChanged = { value, _ -> onChangeHour(value) },
            digitColor = digitColor,
            scrollEnabled = scrollEnabled,
            showNeighbors = showNeighbors,
            onLiveValue = onLiveHour,
        )
        if (unitLabels) {
            Text("시간", style = MaterialTheme.typography.body, color = digitColor)
        } else {
            CircleCanvas(isEnabled = isEnabled, shadowColor = shadowColor, color = digitColor)
        }
        CommonTimePicker(
            pickerKey = pickerKey,
            isEnabled = isEnabled,
            items = (0..59 step safeMinuteStep).toList(),
            selectedValue = ((selectedMinute / safeMinuteStep) * safeMinuteStep).coerceIn(0, 59),
            shadowColor = shadowColor,
            onValueChanged = { value, index -> onChangeMinute(value, index) },
            digitColor = digitColor,
            scrollEnabled = scrollEnabled,
            showNeighbors = showNeighbors,
            onLiveValue = onLiveMinute,
        )
        if (unitLabels) {
            Text("분", style = MaterialTheme.typography.body, color = digitColor)
        }
    }
}

@Composable
fun CommonTimePicker(
    pickerKey: String,
    isEnabled: Boolean,
    items: List<Int>,
    selectedValue: Int,
    shadowColor: Color,
    onValueChanged: (value: Int, globalIndex: Int) -> Unit,
    digitColor: Color = textPrimary,
    scrollEnabled: Boolean = true,
    showNeighbors: Boolean = true,
    onLiveValue: ((Int) -> Unit)? = null,
) {
    val itemHeight = 40.dp
    val itemHeightPx = with(LocalDensity.current) { itemHeight.toPx() }
    val visibleCount = 3
    val centerIndexOffset = visibleCount / 2

    val totalCount = Int.MAX_VALUE
    val middle = totalCount / 2
    val listState = remember(pickerKey) {
        val baseIndex = items.indexOf(selectedValue).coerceAtLeast(0)
        val startIndex = middle - (middle % items.size) + baseIndex
        LazyListState(firstVisibleItemIndex = (startIndex - centerIndexOffset).coerceAtLeast(0))
    }
    val flingBehavior = rememberLimitedSnapFlingBehavior(listState)

    val isDragged by listState.interactionSource.collectIsDraggedAsState()

    var lastEmittedIndex by remember { mutableStateOf<Int?>(null) }
    val latestOnValueChanged by rememberUpdatedState(onValueChanged)

    val currentCenterIndex by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val visibleItems = layoutInfo.visibleItemsInfo
            if (visibleItems.isEmpty()) null
            else {
                val viewportCenter =
                    (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                val centerItem =
                    visibleItems.minByOrNull { abs((it.offset + it.size / 2) - viewportCenter) }
                centerItem?.index
            }
        }
    }

    val isUserInteracting by remember {
        derivedStateOf { isDragged || listState.isScrollInProgress }
    }
    var userScrolled by remember(pickerKey) { mutableStateOf(false) }
    LaunchedEffect(isDragged) { if (isDragged) userScrolled = true }
    LaunchedEffect(listState, selectedValue) {
        if (isUserInteracting) return@LaunchedEffect

        val centerIndex = currentCenterIndex
        val currentCenterValue = centerIndex?.let { items[it % items.size] }

        if (currentCenterValue != selectedValue) {
            val baseIndex = items.indexOf(selectedValue).coerceAtLeast(0)
            val targetIndex = middle - (middle % items.size) + baseIndex
            listState.animateScrollToItem((targetIndex - centerIndexOffset).coerceAtLeast(0))
        }
    }
    val latestOnLiveValue by rememberUpdatedState(onLiveValue)
    LaunchedEffect(listState) {
        snapshotFlow { currentCenterIndex }
            .collect { index ->
                if (index != null && userScrolled) latestOnLiveValue?.invoke(items[index % items.size])
            }
    }
    LaunchedEffect(listState) {
        var correcting = false
        snapshotFlow { (listState.isScrollInProgress && !correcting) || isDragged }
            .collectLatest { moving ->
                if (moving) return@collectLatest
                delay(PICKER_SETTLE_DELAY_MS.milliseconds)
                val index = currentCenterIndex ?: return@collectLatest
                val delta = signedCenterOffsetPx(listState, index)
                if (abs(delta) > 0.5f) {
                    correcting = true
                    try {
                        listState.animateScrollBy(delta)
                    } finally {
                        correcting = false
                    }
                }
                if (listState.isScrollInProgress || isDragged) return@collectLatest
                val centerIndex = currentCenterIndex ?: return@collectLatest
                if (lastEmittedIndex != centerIndex) {
                    lastEmittedIndex = centerIndex
                    if (userScrolled) latestOnValueChanged(
                        items[centerIndex % items.size],
                        centerIndex
                    )
                }
            }
    }

    Box(
        modifier = Modifier
            .height(itemHeight * visibleCount)
            .width(48.dp),
        contentAlignment = Alignment.Center
    ) {
        LazyColumn(
            userScrollEnabled = isEnabled && scrollEnabled,
            state = listState,
            flingBehavior = flingBehavior,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            items(
                count = totalCount,
                key = { it }
            ) { index ->
                val value = items[index % items.size]

                Box(
                    modifier = Modifier
                        .height(itemHeight)
                        .fillMaxWidth()
                        .graphicsLayer {
                            val itemInfo =
                                listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }

                            val distance = if (itemInfo != null) {
                                val viewportCenter =
                                    (listState.layoutInfo.viewportStartOffset + listState.layoutInfo.viewportEndOffset) / 2
                                abs((itemInfo.offset + itemInfo.size / 2) - viewportCenter).toFloat()
                            } else {
                                Float.MAX_VALUE
                            }

                            val normalized = (distance / itemHeightPx).coerceIn(0f, 1f)
                            val curved = (1f - normalized).let { it * it }

                            scaleX = 1.2f + 0.6f * curved
                            scaleY = 1.2f + 0.6f * curved
                            alpha = when {
                                !showNeighbors -> if (normalized < 0.5f) 1f else 0f
                                isEnabled -> 0.2f + 0.8f * curved
                                else -> 1f
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = value.toString().padStart(2, '0'),
                        style = MaterialTheme.typography.body.copy(
                            shadow = if (isEnabled) Shadow(
                                color = shadowColor,
                                blurRadius = 16f
                            ) else Shadow.None
                        ),
                        color = if (isEnabled) digitColor else DISABLED_TINT,
                    )
                }
            }
        }
    }
}

private fun signedCenterOffsetPx(listState: LazyListState, index: Int): Float {
    val layoutInfo = listState.layoutInfo
    val item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return 0f
    val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
    return (item.offset + item.size / 2f) - viewportCenter
}

private const val PICKER_SETTLE_DELAY_MS = 120L

@Composable
fun rememberLimitedSnapFlingBehavior(listState: LazyListState): FlingBehavior {
    val snapFling =
        rememberSnapFlingBehavior(lazyListState = listState, snapPosition = SnapPosition.Center)
    return remember {
        object : FlingBehavior {
            override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
                val maxVelocity = 3000f
                return with(snapFling) {
                    performFling(
                        initialVelocity.coerceIn(
                            -maxVelocity,
                            maxVelocity
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun volumeIconFor(volume: Float) = when ((volume * 100).roundToInt()) {
    0 -> painterResource(Res.drawable.ic_volume_mute)
    in 10..30 -> painterResource(Res.drawable.ic_volume_low)
    in 40..100 -> painterResource(Res.drawable.ic_volume_high)
    else -> painterResource(Res.drawable.ic_volume_high)
}

private const val VOLUME_STEP = 0.1f
private val VOLUME_VALUE_TEXT_WIDTH = 64.dp

internal fun alarmVolumeHints(volumePercent: Int, vibrationEnabled: Boolean): Pair<StringResource?, StringResource> {
    if (vibrationEnabled) return null to Res.string.alarm_volume_hint_vibration_on
    val level = when {
        volumePercent <= 20 -> Res.string.alarm_volume_hint_very_low
        volumePercent <= 50 -> Res.string.alarm_volume_hint_mid
        volumePercent <= 80 -> Res.string.alarm_volume_hint_high
        else -> Res.string.alarm_volume_hint_max
    }
    return level to Res.string.alarm_volume_hint_vibration_off
}

private fun snapVolume(raw: Float): Float =
    (round(raw / VOLUME_STEP) * VOLUME_STEP).coerceIn(AlarmContract.MIN_ALARM_VOLUME, 1f)
