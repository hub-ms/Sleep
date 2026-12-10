package com.somniwave.app.ui.alarm

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.alpha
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.somniwave.app.domain.model.Alarm
import com.somniwave.app.enum_.PermissionType
import com.somniwave.app.platform.rememberPermissionHandler
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.alarm_sound_label
import com.somniwave.app.resources.alarm_sound_enable_first_hint
import com.somniwave.app.resources.alarm_volume_hint_vibration_off
import com.somniwave.app.resources.alarm_volume_hint_vibration_on
import com.somniwave.app.resources.alarm_vibration_label
import com.somniwave.app.resources.common_allow
import com.somniwave.app.resources.alarm_time_setting_description
import com.somniwave.app.resources.alarm_volume_hint_high
import com.somniwave.app.resources.alarm_volume_hint_max
import com.somniwave.app.resources.alarm_volume_hint_mid
import com.somniwave.app.resources.alarm_volume_hint_very_low
import com.somniwave.app.resources.bedtime_reminder_label
import com.somniwave.app.resources.bedtime_setting_description
import com.somniwave.app.resources.change_alarm_sound
import com.somniwave.app.resources.common_off
import com.somniwave.app.resources.home_sleep_setting_short
import com.somniwave.app.resources.ic_caret_right
import com.somniwave.app.resources.ic_alarm
import com.somniwave.app.resources.ic_moon
import com.somniwave.app.resources.ic_music
import com.somniwave.app.resources.ic_pencil
import com.somniwave.app.resources.ic_volume_high
import com.somniwave.app.resources.ic_volume_low
import com.somniwave.app.resources.ic_volume_mute
import com.somniwave.app.resources.music_timer_minutes_format
import com.somniwave.app.resources.mypage_sleep_alarm_setting
import com.somniwave.app.resources.setting_alarm
import com.somniwave.app.resources.setting_smart_alarm
import com.somniwave.app.resources.sleep_reminder_off_message
import com.somniwave.app.resources.sleep_reminder_on_message
import com.somniwave.app.resources.smart_alarm_premium_hint
import com.somniwave.app.resources.smart_alarm_try_hint
import com.somniwave.app.resources.smart_alarm_range_desc_common
import com.somniwave.app.resources.volume_level_label
import com.somniwave.app.resources.wake_alarm_reliability_hint
import com.somniwave.app.resources.wake_label
import com.somniwave.app.ui.component.CircleCanvas
import com.somniwave.app.ui.component.DialTrack
import com.somniwave.app.ui.component.PillChipGroup
import com.somniwave.app.ui.component.ScreenTopBar
import com.somniwave.app.ui.component.SelectableCard
import com.somniwave.app.ui.component.SleepBottomSheet
import com.somniwave.app.ui.component.SleepNoticeBar
import com.somniwave.app.ui.component.SleepSnackbarHost
import com.somniwave.app.ui.component.SleepSnackbarKind
import com.somniwave.app.ui.component.ToggleSettingItem
import com.somniwave.app.ui.component.showInfo
import com.somniwave.app.ui.theme.IconSize
import com.somniwave.app.ui.theme.SleepTheme.background
import com.somniwave.app.ui.theme.SleepTheme.primary
import com.somniwave.app.ui.theme.SleepTheme.secondary
import com.somniwave.app.ui.theme.SleepTheme.surface
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.SleepTheme.textSecondary
import com.somniwave.app.ui.theme.SleepTheme.textPrimary
import com.somniwave.app.ui.theme.SleepTheme.warning
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.caption
import com.somniwave.app.ui.theme.title
import com.somniwave.app.util.DateTimeUtil.to24TimeString
import com.somniwave.app.util.DateTimeUtil.toLocalDateTime
import com.somniwave.app.util.ResourceMapper
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

/**
 * 꺼진 상태의 글자·아이콘 색.
 *
 * 이 화면에는 켜짐/꺼짐이 네 군데(취침 아이콘, 기상 아이콘, 숫자 피커, 알람음 줄) 있고
 * 전부 같은 흐림이어야 한 가지 상태로 읽힌다. 예전에는 `onBackground.copy(0.4f)` 가
 * 네 군데에 각각 적혀 있어서, 한 곳만 고치면 조용히 어긋났다.
 */
private val DISABLED_TINT: Color
    @Composable get() = SleepTheme.textDisabled

/** 수면 설정 화면의 섹션 종류와 라벨. */
enum class Setting(val labelRes: StringResource) {
    BEDTIME_REMINDER(Res.string.bedtime_reminder_label), ALARM(Res.string.setting_alarm), SMART_ALARM(
        Res.string.setting_smart_alarm
    )
}

/** 수면 설정 화면: 취침 알림, 기상 알람(시각·소리·음량), 스마트 알람. */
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
    /** 기상 알람 백업 예약에 필요한 권한(정확한 알람/전체화면 알림)이 이미 다 있으면 안내를 숨긴다. */
    showWakeAlarmReliabilityHint: Boolean = false,
    onRequestWakeAlarmReliability: () -> Unit = {},
) {
    var showSoundSelection by remember { mutableStateOf(false) }
    val soundSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // 취침 알림 켜고 끔 안내 스낵바. 예전에는 상태만 만들고 SnackbarHost 를 그리지 않아 보이지 않았다.
    val snackbarHostState = remember { SnackbarHostState() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(background)
            .systemBarsPadding()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 예전에는 상단바가 아예 없어서 시스템 뒤로가기 말고는 나갈 길이 없었다.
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
            if (showSoundSelection) {
                SleepBottomSheet(
                    onDismissRequest = {
                        showSoundSelection = false
                        onStopAlarmPreview()
                    },
                    sheetState = soundSheetState,
                    handleAlpha = 1f,
                ) {
                    var currentVolume by remember(alarmState.appVolume) {
                        mutableFloatStateOf(snapVolume(alarmState.appVolume))
                    }
                    var selectedVolume by remember { mutableFloatStateOf(snapVolume(currentVolume)) }
                    LaunchedEffect(currentVolume) { selectedVolume = snapVolume(currentVolume) }
                    val accentColor = primary
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(Res.string.alarm_sound_label),
                            style = MaterialTheme.typography.title,
                            color = textPrimary,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Start
                        )
                        alarmState.alarmSounds.forEach { sound ->
                            SelectableCard(
                                text = stringResource(ResourceMapper.getAlarmTitleRes(sound.id)),
                                isSelected = sound.id == alarmState.selectedAlarmSound.id,
                                onClick = { onSelectAlarmSound(sound) },
                            )
                        }
                        ToggleSettingItem(
                            title = stringResource(Res.string.alarm_vibration_label),
                            checked = alarmState.isVibrationEnabled,
                            onCheckedChange = { onToggleVibration() },
                            titleStyle = MaterialTheme.typography.title,
                        )
                        // 진동을 켜면 슬라이더가 0으로 미끄러져 내려가고 잠긴다.
                        val vibrating = alarmState.isVibrationEnabled
                        val shownVolume by animateFloatAsState(
                            targetValue = if (vibrating) 0f else currentVolume,
                            label = "alarmVolume",
                        )
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            horizontalAlignment = Alignment.Start
                        ) {
                            Text(
                                text = stringResource(Res.string.volume_level_label),
                                style = MaterialTheme.typography.title,
                                color = textPrimary,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Start
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "${if (vibrating) 0 else (selectedVolume * 100).roundToInt()}",
                                    style = MaterialTheme.typography.body,
                                    color = SleepTheme.textPrimary,
                                    modifier = Modifier.width(VOLUME_VALUE_TEXT_WIDTH),
                                    textAlign = TextAlign.Center
                                )
                                DialTrack(
                                    modifier = Modifier.alpha(if (vibrating) 0.4f else 1f),
                                    fraction = shownVolume, // 볼륨은 0f..1f 자체가 분할 비율이 됨
                                    dotCount = (1f / 0.1f).roundToInt(),
                                    progressBrush = Brush.horizontalGradient(
                                        listOf(
                                            primary,
                                            secondary
                                        )
                                    ),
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
                                    fractionToItem = { inputFraction ->
                                        // [핵심] 터치 비율을 받아서 볼륨 스냅 함수(snapVolume)를 적용하여 Float 반환
                                        snapVolume(inputFraction)
                                    }
                                ) {
                                    Surface(
                                        modifier = Modifier.size(32.dp),
                                        shape = RoundedCornerShape(16.dp),
                                        color = SleepTheme.textPrimary,
                                    ) {
                                        Box(
                                            modifier = Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                modifier = Modifier.size(IconSize.Default),
                                                painter = volumeIconFor(shownVolume),
                                                contentDescription = null,
                                                tint = primary
                                            )
                                        }
                                    }
                                }
                            }
                            // 안내는 슬라이더 바로 아래. 1줄은 음량 크기, 2줄은 진동 안내.
                            val (levelHint, vibrationHint) = alarmVolumeHints(
                                volumePercent = (selectedVolume * 100).roundToInt(),
                                vibrationEnabled = vibrating,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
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
                                    style = MaterialTheme.typography.caption,
                                    color = SleepTheme.textTertiary,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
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
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PickerStateIcon(
                        painter = painterResource(Res.drawable.ic_moon),
                        contentDescription = stringResource(Res.string.bedtime_setting_description),
                        activeColor = primary,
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
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PickerStateIcon(
                        painter = painterResource(Res.drawable.ic_alarm),
                        contentDescription = stringResource(Res.string.alarm_time_setting_description),
                        activeColor = secondary,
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
            if (showWakeAlarmReliabilityHint && alarmState.isAlarmEnabled) {
                WakeAlarmReliabilityBanner(onRequest = onRequestWakeAlarmReliability)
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
    }
}

/** 화면 위쪽의 취침·기상 시각과 예상 수면 시간 요약. */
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

    val scope = rememberCoroutineScope()
    val permissionHandler = rememberPermissionHandler(onResult = { _, _ -> })
    val sleepReminderOnMessage = stringResource(Res.string.sleep_reminder_on_message)
    val sleepReminderOffMessage = stringResource(Res.string.sleep_reminder_off_message)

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
                onCheckedChange = {
                    if (it) {
                        permissionHandler.request(PermissionType.NOTIFICATION)
                    }
                    onToggleSleepReminder(it)
                    scope.launch {
                        snackbarHostState.showInfo(if (it) sleepReminderOnMessage else sleepReminderOffMessage)
                    }
                }
            )
            ToggleSettingItem(
                title = stringResource(Setting.ALARM.labelRes),
                checked = alarmState.isAlarmEnabled,
                onCheckedChange = {
                    onToggleAlarm()
                }
            )

            if (alarmState.isAlarmEnabled && alarmState.isSmartAlarmAvailable) {
                // 무료 사용자는 꺼짐 고정 + 안내. 줄을 누르면 페이월(ToggleSmartAlarm 이 NavigateToPaywall 효과를 낸다).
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
                // 프리미엄(체험 포함)인데 꺼 두었으면, 켜면 무엇을 볼 수 있는지 한 줄로 알려 준다.
                if (!alarmState.isSmartAlarmLocked && !alarmState.isSmartAlarmEnabled) {
                    Text(
                        text = stringResource(Res.string.smart_alarm_try_hint),
                        style = MaterialTheme.typography.caption,
                        color = SleepTheme.textSecondary,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }

                if (alarmState.isSmartAlarmEnabled && !alarmState.isSmartAlarmLocked) {
                    val sortedRanges =
                        remember(alarmState.smartAlarmRangeList) { alarmState.smartAlarmRangeList.sorted() }

                    if (sortedRanges.isNotEmpty()) {
                        // 저장된 값이 목록에 없으면(옛 버전에서 다른 범위를 저장한 경우) 첫 값으로 본다.
                        val selectedMinutes = alarmState.selectedSmartAlarmRange
                            .takeIf { it in sortedRanges } ?: sortedRanges.first()

                        // 종료 타이머·페이드아웃과 같은 칩 UI. 예전 슬라이더(DialTrack)는 걷어냈다 —
                        // 값이 3개뿐이라 끌어서 고르는 것보다 바로 누르는 쪽이 빠르다.
                        // ⚠️ selectedItem 은 **분 값**이어야 한다. 예전에 인덱스(0/1/2)를 넘겨서
                        // 15/30/60 과 한 번도 일치하지 않아 아무 칩도 선택 표시가 안 됐다.
                        PillChipGroup(
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                            items = sortedRanges,
                            selectedItem = selectedMinutes,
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
                            style = MaterialTheme.typography.caption,
                            color = textSecondary,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 시각 피커 옆 아이콘.
 *
 * 예전에는 피커가 꺼져 있어도 아이콘만 원래 색으로 남아 켜진 것처럼 보였다.
 * 꺼지면 숫자와 같이 흐려지고, 켜지면 하단 탭바의 선택 아이콘과 같은 방식
 * (흐린 복제본을 아래 깔아 번지게 하는 것)으로 주위를 빛나게 한다.
 */
/**
 * 기상 알람 신뢰성(권한) 안내 — 화면 아래 토스트 자리에 뜨는 고정 바. 바 아무 곳이나 누르면
 * 알람 및 리마인더 권한 설정 화면으로 간다. primary 계열 색으로 강조한다.
 */
@Composable
private fun WakeAlarmReliabilityBanner(onRequest: () -> Unit) {
    SleepNoticeBar(
        message = stringResource(Res.string.wake_alarm_reliability_hint),
        kind = SleepSnackbarKind.Info,
        onClick = onRequest,
        actionLabel = stringResource(Res.string.common_allow),
        onAction = onRequest,
    )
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

/**
 * 취침과 기상 상태를 나란히 보여 주는 카드.
 *
 * 예전에는 한 카드가 기상 시각과 알람 설정만 담고, 취침 시각은 화면 아래 시간 피커와
 * "취침 시각 알림" 토글에만 흩어져 있었다. 그래서 카드만 보면 몇 시에 자기로 했는지 알 수
 * 없었다. 수면은 취침과 기상 두 끝이 한 쌍이므로 둘을 같은 높이에 나란히 놓는다.
 *
 * 홈에서 수면 설정으로 가는 버튼은 카드 밖, 카드 바로 아래의 [SleepSettingBadge] 다.
 */
@Composable
fun AlarmStatusCard(
    alarmState: AlarmContract.State,
    onChangeAlarmSound: (() -> Unit)? = null,
    /** 카드 바깥 여백. 홈은 아래 뱃지와 붙이려고 아래 여백을 뺀다. */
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
                horizontalArrangement = Arrangement.spacedBy(8.dp)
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

/** 취침 쪽. 시각과 취침 알림 여부만 담는다. */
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

/** 기상 시각 요약 칸. */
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

/** 라벨과 시각을 세로로 보여주는 요약 칸. */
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

/**
 * 선택된 알람음 한 줄.
 *
 * 기상 알람이 꺼져 있으면 고를 알람음도 없다. 그렇다고 줄을 지우는 대신 음표 아이콘을
 * 비활성 색으로 두고 제목 자리에 먼저 알람을 켜라는 안내를 넣는다. 비활성 색은 같은
 * 화면의 취침·기상 아이콘(PickerStateIcon / BedtimeStatusColumn / WakeStatusColumn)이
 * 쓰는 `White 40%` 와 **같은 값**이어야 "꺼져 있다"가 한 가지 모양으로 읽힌다.
 */
@Composable
private fun AlarmSoundRow(
    alarmState: AlarmContract.State,
    selectedAlarm: Alarm.Sound,
    onChangeAlarmSound: (() -> Unit)? = null,
) {
    // 줄 어디를 눌러도 알람음 시트가 열리게 한다(예전엔 오른쪽 화살표만 눌렸다).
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
        horizontalArrangement = Arrangement.spacedBy(8.dp)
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

/**
 * 홈의 "취침 및 기상 설정 ✎" 알약 버튼. [AlarmStatusCard] 바로 아래에 두고 수면 설정 화면으로 보낸다.
 * 눈에 띄도록 primary 3dp 테두리를 두른다.
 */
@Composable
fun SleepSettingBadge(onClick: () -> Unit, modifier: Modifier = Modifier) {
    PillBadge(
        text = stringResource(Res.string.home_sleep_setting_short),
        icon = painterResource(Res.drawable.ic_pencil),
        onClick = onClick,
        modifier = modifier,
    )
}

/** 홈의 알약 모양 버튼(취침 및 기상 설정, 수면 유도 음악 켜기/끄기 공용). */
@Composable
fun PillBadge(
    text: String,
    icon: Painter,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(50.dp)
    Surface(
        onClick = onClick, // clickable 대신 Surface의 onClick 사용 시 리플이 shape에 딱 맞음
        modifier = modifier,
        shape = shape,
        color = SleepTheme.primaryContainer,
        border = BorderStroke(2.dp, primary),
    ) {
        Row(
            modifier = Modifier
                .background(SleepTheme.primaryContainer)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.caption,
                color = SleepTheme.onPrimaryContainer,
            )
            Icon(
                painter = icon,
                contentDescription = null,
                tint = primary,
                modifier = Modifier.size(IconSize.Default),
            )
        }
    }
}

/** 켜기/끄기 토글과 시각 피커를 묶은 섹션(알람·취침 알림 공용). */
@Composable
fun CommonTimeSection(
    pickerKey: String,
    selectedHour: Int,
    selectedMinute: Int,
    isEnabled: Boolean,
    shadowColor: Color,
    onChangeHour: (Int) -> Unit,
    onChangeMinute: (Int, Int) -> Unit,
    /** 숫자·콜론 색. 측정 화면은 secondary 를 쓴다. */
    digitColor: Color = textPrimary,
    /** false 면 손으로 돌릴 수 없는 표시 전용 피커가 된다. */
    scrollEnabled: Boolean = true,
    /** false 면 가운데 값 위아래 숫자를 숨긴다(돌릴 수 없다는 걸 보여 주려고). */
    showNeighbors: Boolean = true,
    /** 스크롤이 멈추기 전에도 화면 가운데 시·분을 바로 알린다. 확인 버튼이 있는 시트용. */
    onLiveHour: ((Int) -> Unit)? = null,
    onLiveMinute: ((Int) -> Unit)? = null,
) {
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
        // 콜론도 숫자와 같은 색으로 빛나야 시/분이 한 덩어리로 읽힌다.
        CircleCanvas(isEnabled = isEnabled, shadowColor = shadowColor, color = digitColor)
        CommonTimePicker(
            pickerKey = pickerKey,
            isEnabled = isEnabled,
            items = (0..59).toList(),
            selectedValue = selectedMinute,
            shadowColor = shadowColor,
            onValueChanged = { value, index -> onChangeMinute(value, index) },
            digitColor = digitColor,
            scrollEnabled = scrollEnabled,
            showNeighbors = showNeighbors,
            onLiveValue = onLiveMinute,
        )
    }
}

/** 시·분 무한 스크롤 피커. 분이 한 바퀴 돌면 시도 따라 넘어간다. */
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
    // 처음 위치를 상태 생성 시점에 넣는다. 예전엔 LaunchedEffect(Unit) 으로 한 번만 스크롤해서,
    // pickerKey 가 바뀌어(측정 화면에서 변경 취소 시) 상태가 새로 만들어지면 맨 위(00)에 놓였다.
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
    // 사용자가 직접 끌었을 때만 값 변경을 알린다. 처음 자리 잡기·되돌리기 같은 코드 스크롤로
    // 멈춘 칸은 알리지 않는다(측정 화면이 손대지 않았는데 "알람 시각을 바꿀까요?" 를 묻지 않게).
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
    // 🐛 버그 수정: onValueChanged 는 스크롤이 멈추고 보정까지 끝나야 온다. 빠르게 튕긴 뒤 바로 확인을
    // 누르면 예전 값이 제출됐다(시트가 닫히며 대기 중이던 알림도 취소됨). 가운데 칸을 실시간으로도 알린다.
    val latestOnLiveValue by rememberUpdatedState(onLiveValue)
    LaunchedEffect(listState) {
        snapshotFlow { currentCenterIndex }
            .collect { index ->
                if (index != null && userScrolled) latestOnLiveValue?.invoke(items[index % items.size])
            }
    }
    LaunchedEffect(listState) {
        // 보정 스크롤 중에는 "움직이는 중"으로 치지 않는다. 그래야 보정 애니메이션이 자기 자신 때문에
        // 취소되지 않는다. 사용자가 다시 잡으면(isDragged) 곧바로 취소되고 새로 시작한다.
        var correcting = false
        snapshotFlow { (listState.isScrollInProgress && !correcting) || isDragged }
            .collectLatest { moving ->
                if (moving) return@collectLatest
                // 손을 뗀 뒤 스냅 플링이 시작되기까지 한두 프레임 틈이 있다. 그 사이에 보정을 시작하면
                // 플링과 서로를 취소해 칸 사이에 멈췄다. 잠깐 기다려 정말 멈췄는지 본다.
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
                                // 표시 전용: 가운데 칸만 보이고 위아래는 숨긴다.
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

/**
 * [index] 항목의 중심이 뷰포트 중심보다 몇 px 아래에 있는지(위면 음수). 화면에 없으면 0.
 * 이만큼 animateScrollBy 하면 항목이 정확히 가운데에 온다.
 */
private fun signedCenterOffsetPx(listState: LazyListState, index: Int): Float {
    val layoutInfo = listState.layoutInfo
    val item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return 0f
    val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
    return (item.offset + item.size / 2f) - viewportCenter
}

/** 손을 뗀 뒤 스냅 플링이 이어지는지 기다리는 시간. */
private const val PICKER_SETTLE_DELAY_MS = 120L

/** 한 번에 너무 많이 넘어가지 않도록 플링 속도를 제한한 스냅 동작. */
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

/** 볼륨 조절 단계. 10단계면 대충 끌어도 원하는 값 근처에 정확히 붙는다. */
/**
 * 볼륨 크기에 맞는 스피커 아이콘.
 *
 * 중간 볼륨 전용 에셋이 없어(ic_volume_off / low / high 세 종뿐) 중간 구간은 low 를 쓴다.
 * 구간은 0~20 / 21~79 / 80~100 으로 전 범위를 덮는다 — 경계 사이에 빈 구간이 생기면
 * 그 값에서 아이콘이 무엇이 될지 정의되지 않는다.
 */
@Composable
private fun volumeIconFor(volume: Float) = when ((volume * 100).roundToInt()) {
    in 0..20 -> painterResource(Res.drawable.ic_volume_mute)
    in 21..79 -> painterResource(Res.drawable.ic_volume_low)
    else -> painterResource(Res.drawable.ic_volume_high)
}

private const val VOLUME_STEP = 0.1f

private val VOLUME_VALUE_TEXT_WIDTH = 64.dp

/** 음량을 0.1 단위로 맞춘다. */
/**
 * 알람음 시트의 음량 안내 두 줄. 1줄은 음량 크기(진동 중이면 없음), 2줄은 진동 안내다.
 * 진동이 꺼져 있으면 10~100 전 구간에서 "진동을 켜라", 켜져 있으면 "진동을 꺼라"를 보여 준다.
 */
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
