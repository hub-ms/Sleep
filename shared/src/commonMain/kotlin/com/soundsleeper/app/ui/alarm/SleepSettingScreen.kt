package com.soundsleeper.app.ui.alarm

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.soundsleeper.app.resources.wake_alarm_reliability_action
import com.soundsleeper.app.resources.wake_alarm_reliability_hint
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.soundsleeper.app.domain.model.Alarm
import com.soundsleeper.app.enum_.PermissionType
import com.soundsleeper.app.platform.rememberPermissionHandler
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.alarm_sound_enable_first_hint
import com.soundsleeper.app.resources.alarm_sound_label
import com.soundsleeper.app.resources.alarm_time_setting_description
import com.soundsleeper.app.resources.bedtime_reminder_label
import com.soundsleeper.app.resources.bedtime_setting_description
import com.soundsleeper.app.resources.change_alarm_sound
import com.soundsleeper.app.resources.common_off
import com.soundsleeper.app.resources.ic_alarm
import com.soundsleeper.app.resources.ic_caret_right
import com.soundsleeper.app.resources.ic_music_note
import com.soundsleeper.app.resources.ic_sleep
import com.soundsleeper.app.resources.ic_volume_high
import com.soundsleeper.app.resources.ic_volume_low
import com.soundsleeper.app.resources.ic_volume_mute
import com.soundsleeper.app.resources.music_timer_minutes_format
import com.soundsleeper.app.resources.mypage_sleep_alarm_setting
import com.soundsleeper.app.resources.setting_alarm
import com.soundsleeper.app.resources.setting_smart_alarm
import com.soundsleeper.app.resources.sleep_reminder_off_message
import com.soundsleeper.app.resources.sleep_reminder_on_message
import com.soundsleeper.app.resources.smart_alarm_range_desc_15
import com.soundsleeper.app.resources.smart_alarm_range_desc_30
import com.soundsleeper.app.resources.smart_alarm_range_desc_60
import com.soundsleeper.app.resources.smart_alarm_range_desc_common
import com.soundsleeper.app.resources.smart_alarm_range_desc_default
import com.soundsleeper.app.resources.volume_level_label
import com.soundsleeper.app.resources.wake_label
import com.soundsleeper.app.ui.component.CircleCanvas
import com.soundsleeper.app.ui.component.DialTrack
import com.soundsleeper.app.ui.component.PillChipGroup
import com.soundsleeper.app.ui.component.ScreenTopBar
import com.soundsleeper.app.ui.component.SelectableCard
import com.soundsleeper.app.ui.component.ToggleSettingItem
import com.soundsleeper.app.ui.theme.IconSize
import com.soundsleeper.app.ui.theme.SleepTheme
import com.soundsleeper.app.ui.theme.SleepTheme.background
import com.soundsleeper.app.ui.theme.SleepTheme.onBackground
import com.soundsleeper.app.ui.theme.SleepTheme.primary
import com.soundsleeper.app.ui.theme.SleepTheme.warning
import com.soundsleeper.app.ui.theme.SleepTheme.secondary
import com.soundsleeper.app.ui.theme.SleepTheme.surface
import com.soundsleeper.app.ui.theme.SleepTheme.textSecondary
import com.soundsleeper.app.ui.theme.bodyHighlight
import com.soundsleeper.app.ui.theme.bodyText
import com.soundsleeper.app.ui.theme.caption
import com.soundsleeper.app.ui.theme.sectionTitle
import com.soundsleeper.app.util.DateTimeUtil.to24TimeString
import com.soundsleeper.app.util.DateTimeUtil.toLocalDateTime
import com.soundsleeper.app.util.ResourceMapper
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.roundToInt

/**
 * 꺼진 상태의 글자·아이콘 색.
 *
 * 이 화면에는 켜짐/꺼짐이 네 군데(취침 아이콘, 기상 아이콘, 숫자 피커, 알람음 줄) 있고
 * 전부 같은 흐림이어야 한 가지 상태로 읽힌다. 예전에는 `onBackground.copy(0.4f)` 가
 * 네 군데에 각각 적혀 있어서, 한 곳만 고치면 조용히 어긋났다.
 */
private val DISABLED_TINT: Color
    @Composable get() = onBackground.copy(alpha = 0.4f)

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
    onBackClick: () -> Unit = {},
    /** 기상 알람 백업 예약에 필요한 권한(정확한 알람/전체화면 알림)이 이미 다 있으면 안내를 숨긴다. */
    showWakeAlarmReliabilityHint: Boolean = false,
    onRequestWakeAlarmReliability: () -> Unit = {},
) {
    var showSoundSelection by remember { mutableStateOf(false) }
    val soundSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
            // 정확한 알람·전체화면 알림 권한이 없으면(안드로이드 14+ 에서 기본 거부되기도 한다)
            // 기상 알람이 늦게 울리거나 잠금화면 위로 뜨지 않는다. 계산만 되고 그려지지 않던 안내.
            if (showWakeAlarmReliabilityHint && alarmState.isAlarmEnabled) {
                WakeAlarmReliabilityBanner(onRequest = onRequestWakeAlarmReliability)
            }
            if (showSoundSelection) {
                ModalBottomSheet(
                    onDismissRequest = {
                        showSoundSelection = false
                        onStopAlarmPreview()
                    },
                    sheetState = soundSheetState,
                    containerColor = surface,
                    contentColor = onBackground,
                    dragHandle = {
                        Box(
                            modifier = Modifier
                                .padding(vertical = 12.dp)
                                .width(40.dp)
                                .height(4.dp)
                                .background(
                                    onBackground,
                                    RoundedCornerShape(2.dp)
                                )
                        )
                    }
                ) {
                    var currentVolume by remember { mutableFloatStateOf(alarmState.appVolume) }
                    var selectedVolume by remember { mutableFloatStateOf(snapVolume(currentVolume)) }
                    LaunchedEffect(currentVolume) { selectedVolume = snapVolume(currentVolume) }
                    val accentColor = when (selectedVolume) {
                        in 0f..0.2f, in 0.8f..1.0f -> warning
                        else -> primary
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(Res.string.alarm_sound_label),
                            style = MaterialTheme.typography.bodyText,
                            color = onBackground,
                            fontWeight = FontWeight.Bold
                        )
                        alarmState.alarmSounds.forEach { sound ->
                            SelectableCard(
                                text = stringResource(ResourceMapper.getAlarmTitleRes(sound.id)),
                                isSelected = sound.id == alarmState.selectedAlarmSound.id,
                                onClick = { onSelectAlarmSound(sound) },
                            )
                        }
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = stringResource(Res.string.volume_level_label),
                                style = MaterialTheme.typography.bodyText,
                                color = onBackground,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "${(selectedVolume * 100).roundToInt()}",
                                    style = MaterialTheme.typography.bodyHighlight,
                                    fontWeight = FontWeight.Bold,
                                    color = accentColor,
                                    modifier = Modifier.width(VOLUME_VALUE_TEXT_WIDTH),
                                    textAlign = TextAlign.Center
                                )
                                DialTrack(
                                    fraction = currentVolume, // 볼륨은 0f..1f 자체가 분할 비율이 됨
                                    dotCount = (1f / 0.1f).roundToInt(),
                                    progressBrush = Brush.horizontalGradient(listOf(primary, secondary)),
                                    trackColor = onBackground.copy(0.1f),
                                    dotColor = onBackground.copy(0.4f),
                                    selectedItem = currentVolume,
                                    fillFromEnd = false,
                                    onSelectItem = { targetVolume ->
                                        currentVolume = targetVolume
                                        onChangeVolume(targetVolume)
                                    },
                                    fractionToItem = { inputFraction ->
                                        // [핵심] 터치 비율을 받아서 볼륨 스냅 함수(snapVolume)를 적용하여 Float 반환
                                        snapVolume(inputFraction)
                                    }
                                ) {
                                    Surface(
                                        modifier = Modifier.size(32.dp),
                                        shape = RoundedCornerShape(16.dp),
                                        color = onBackground,
                                        shadowElevation = 4.dp
                                    ) {
                                        Box(
                                            modifier = Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                modifier = Modifier.size(32.dp).padding(4.dp),
                                                painter = volumeIconFor(currentVolume),
                                                contentDescription = null,
                                                tint = accentColor
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        val volumePercent = (selectedVolume * 100).roundToInt()
                        val volumeHint = when {
                            volumePercent == 0 -> "볼륨이 꺼져 있어 알람을 들을 수 없어요"
                            volumePercent <= 20 -> "볼륨이 매우 낮아요. 알람을 놓칠 수 있어요"
                            volumePercent <= 50 -> "볼륨이 중간이에요. 조용한 환경에서는 충분할 수 있어요"
                            volumePercent <= 80 -> "볼륨이 높아요. 대부분의 환경에서 알람을 들을 수 있어요"
                            else -> "볼륨이 최대예요. 확실히 알람을 들을 수 있어요"
                        }
                        Text(
                            text = volumeHint,
                            style = MaterialTheme.typography.caption,
                            color = SleepTheme.textSecondary,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )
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
                        painter = painterResource(Res.drawable.ic_sleep),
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
            AlarmTopStatusSection(
                alarmState = alarmState,
                onToggleAlarm = onToggleAlarm,
                onToggleSmartAlarm = onToggleSmartAlarm,
                onSelectSmartAlarmRange = onSelectSmartAlarmRange,
                onToggleSleepReminder = onToggleSleepReminder,
            )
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
) {
    val scrollState = rememberScrollState()


    val snackbarHostState = remember { SnackbarHostState() }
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
                        snackbarHostState.showSnackbar(
                            if (it) sleepReminderOnMessage else sleepReminderOffMessage,
                            duration = SnackbarDuration.Short
                        )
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
                ToggleSettingItem(
                    title = stringResource(Setting.SMART_ALARM.labelRes),
                    checked = alarmState.isSmartAlarmEnabled,
                    onCheckedChange = {
                        onToggleSmartAlarm()
                    }
                )

                if (alarmState.isSmartAlarmEnabled) {
                    val sortedRanges = remember(alarmState.smartAlarmRangeList) { alarmState.smartAlarmRangeList.sorted() }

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
                        Text(
                            text = stringResource(
                                Res.string.smart_alarm_range_desc_common,
                                selectedMinutes
                            ),
                            style = MaterialTheme.typography.caption,
                            color = textSecondary,
                        )
                        Text(
                            text = smartAlarmRangeDescription(selectedMinutes),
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
/** 기상 알람 신뢰성(권한) 안내 한 줄 배너 — 문구 + "허용하기" 버튼. */
@Composable
private fun WakeAlarmReliabilityBanner(onRequest: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = RoundedCornerShape(12.dp),
        color = warning.copy(alpha = 0.12f),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.wake_alarm_reliability_hint),
                style = MaterialTheme.typography.caption,
                color = onBackground,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRequest) {
                Text(
                    text = stringResource(Res.string.wake_alarm_reliability_action),
                    style = MaterialTheme.typography.caption,
                    color = primary,
                    fontWeight = FontWeight.Bold,
                )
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
        modifier = modifier.size(IconSize.Default),
        contentAlignment = Alignment.Center
    ) {
        if (isEnabled) {
            Icon(
                painter = painter,
                contentDescription = null,
                tint = activeColor,
                modifier = Modifier.size(IconSize.Default).blur(4.dp)
            )
        }
        Icon(
            painter = painter,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(IconSize.Default)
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
 * [onClick] 은 홈에서 쓴다. 홈에서는 이 카드가 수면 설정으로 가는 진입점이고, 설정 화면
 * 안에서는 이미 그 화면이라 null 로 두어 클릭되지 않게 한다.
 */
@Composable
fun AlarmStatusCard(
    alarmState: AlarmContract.State,
    onChangeAlarmSound: (() -> Unit)? = null,
) {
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
                onChangeAlarmSound = onChangeAlarmSound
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
        icon = painterResource(Res.drawable.ic_sleep),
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
                color = onBackground
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.sectionTitle,
            color = onBackground,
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
 *
 * [onEditClick]은 [AlarmStatusCard]가 받은 것과 같은 콜백이다(수면 및 알람 설정 화면으로
 * 이동) — 카드 전체를 눌러도 같은 곳으로 가지만, 연필 아이콘이 "여기서 바꿀 수 있다"는
 * 걸 더 뚜렷하게 보여준다. 이미 설정 화면 안(onEditClick == null)이면 숨긴다.
 */
@Composable
private fun AlarmSoundRow(
    alarmState: AlarmContract.State,
    selectedAlarm: Alarm.Sound,
    onChangeAlarmSound: (() -> Unit)? = null,
) {
    val isEnabled = alarmState.isAlarmEnabled
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier.size(IconSize.Default),
            contentAlignment = Alignment.Center
        ) {
            if (alarmState.isAlarmEnabled) {
                Icon(
                    painter = painterResource(Res.drawable.ic_music_note),
                    contentDescription = null,
                    tint = primary,
                    modifier = Modifier.size(IconSize.Default).blur(4.dp)
                )
            }
            Icon(
                modifier = Modifier.size(IconSize.Default),
                painter = painterResource(Res.drawable.ic_music_note),
                contentDescription = null,
                tint = if (isEnabled) primary else DISABLED_TINT
            )
        }
        Text(
            text = if (isEnabled) stringResource(ResourceMapper.getAlarmTitleRes(selectedAlarm.id))
            else stringResource(Res.string.alarm_sound_enable_first_hint),
            style = MaterialTheme.typography.bodyText,
            color = if (isEnabled) onBackground else DISABLED_TINT,
        )
        if (onChangeAlarmSound != null && alarmState.isAlarmEnabled) {
            Icon(
                modifier = Modifier
                    .size(IconSize.Default)
                    .clickable { onChangeAlarmSound() },
                painter = painterResource(Res.drawable.ic_caret_right),
                contentDescription = stringResource(Res.string.change_alarm_sound),
                tint = onBackground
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
            onValueChanged = { value, _ -> onChangeHour(value) }
        )
        // 콜론도 숫자와 같은 색으로 빛나야 시/분이 한 덩어리로 읽힌다.
        CircleCanvas(isEnabled = isEnabled, shadowColor = shadowColor)
        CommonTimePicker(
            pickerKey = pickerKey,
            isEnabled = isEnabled,
            items = (0..59).toList(),
            selectedValue = selectedMinute,
            shadowColor = shadowColor,
            onValueChanged = { value, index -> onChangeMinute(value, index) }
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
) {
    val itemHeight = 40.dp
    val itemHeightPx = with(LocalDensity.current) { itemHeight.toPx() }
    val visibleCount = 3
    val centerIndexOffset = visibleCount / 2

    val listState = remember(pickerKey) {
        LazyListState()
    }
    val flingBehavior = rememberLimitedSnapFlingBehavior(listState)
    val totalCount = Int.MAX_VALUE
    val middle = totalCount / 2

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
    LaunchedEffect(Unit) {
        val baseIndex = items.indexOf(selectedValue).coerceAtLeast(0)
        val startIndex = middle - (middle % items.size) + baseIndex
        listState.scrollToItem((startIndex - centerIndexOffset))
    }
    LaunchedEffect(selectedValue) {
        if (isUserInteracting) return@LaunchedEffect

        val centerIndex = currentCenterIndex
        val currentCenterValue = centerIndex?.let { items[it % items.size] }

        if (currentCenterValue != selectedValue) {
            val baseIndex = items.indexOf(selectedValue).coerceAtLeast(0)
            val targetIndex = middle - (middle % items.size) + baseIndex
            listState.animateScrollToItem((targetIndex - centerIndexOffset).coerceAtLeast(0))
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow {
            val isStopped = !listState.isScrollInProgress && !isDragged
            isStopped to currentCenterIndex
        }.collect { (isStopped, centerIndex) ->
            if (isStopped && centerIndex != null) {
                val newSelectedValue = items[centerIndex % items.size]
                if (lastEmittedIndex != centerIndex) {
                    lastEmittedIndex = centerIndex
                    latestOnValueChanged(newSelectedValue, centerIndex)
                }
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
            userScrollEnabled = isEnabled,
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
                            alpha = if (isEnabled) 0.2f + 0.8f * curved else 1f
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = value.toString().padStart(2, '0'),
                        style = TextStyle(
                            shadow = if (isEnabled) Shadow(
                                color = shadowColor,
                                blurRadius = 16f
                            ) else Shadow.None
                        ),
                        color = if (isEnabled) onBackground else DISABLED_TINT,
                    )
                }
            }
        }
    }
}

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
private fun snapVolume(raw: Float): Float =
    (round(raw / VOLUME_STEP) * VOLUME_STEP).coerceIn(0f, 1f)

/** 스마트 알람 범위별 설명 문구. */
@Composable
private fun smartAlarmRangeDescription(minutes: Int): String = when (minutes) {
    15 -> stringResource(Res.string.smart_alarm_range_desc_15)
    30 -> stringResource(Res.string.smart_alarm_range_desc_30)
    60 -> stringResource(Res.string.smart_alarm_range_desc_60)
    else -> stringResource(Res.string.smart_alarm_range_desc_default)
}
