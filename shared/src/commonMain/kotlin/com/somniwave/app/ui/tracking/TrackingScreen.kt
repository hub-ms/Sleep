@file:OptIn(ExperimentalMaterial3Api::class)

package com.somniwave.app.ui.tracking

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.annotation.InternalVoyagerApi
import cafe.adriel.voyager.navigator.internal.BackHandler
import com.somniwave.app.domain.model.SeedMusic
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.alarm_time_setting_description
import com.somniwave.app.resources.common_back
import com.somniwave.app.resources.common_cancel
import com.somniwave.app.resources.common_confirm_short
import com.somniwave.app.resources.ic_alarm
import com.somniwave.app.resources.ic_music
import com.somniwave.app.resources.ic_caret_left
import com.somniwave.app.resources.ic_caret_up
import com.somniwave.app.resources.ic_pencil
import com.somniwave.app.resources.ic_close
import com.somniwave.app.resources.tracking_alarm_change_confirm_title
import com.somniwave.app.resources.tracking_alarm_disable_confirm_action
import com.somniwave.app.resources.tracking_alarm_disable_confirm_message
import com.somniwave.app.resources.tracking_alarm_disable_confirm_title
import com.somniwave.app.resources.tracking_alarm_disable_hold
import com.somniwave.app.resources.tracking_alarm_enable_badge
import com.somniwave.app.resources.tracking_alarm_enable_confirm
import com.somniwave.app.resources.tracking_alarm_enable_sheet_title
import com.somniwave.app.resources.tracking_alarm_icon_description
import com.somniwave.app.resources.tracking_alarm_off_label
import com.somniwave.app.resources.tracking_change_alarm_time
import com.somniwave.app.resources.tracking_close_alarm_picker
import com.somniwave.app.resources.tracking_elapsed_prefix
import com.somniwave.app.resources.tracking_elapsed_suffix
import com.somniwave.app.resources.tracking_finish_confirm
import com.somniwave.app.resources.tracking_finish_dialog_message_no_report
import com.somniwave.app.resources.tracking_finish_dialog_message_normal
import com.somniwave.app.resources.tracking_finish_dialog_title
import com.somniwave.app.resources.tracking_finish_dismiss
import com.somniwave.app.resources.tracking_hold_to_wake_title
import com.somniwave.app.resources.tracking_measuring_title
import com.somniwave.app.resources.tracking_music_page_title
import com.somniwave.app.resources.tracking_swipe_up_all_the_way
import com.somniwave.app.resources.tracking_swipe_up_hint
import com.somniwave.app.resources.tracking_wake_alarm_label
import com.somniwave.app.resources.tracking_wake_time_setting_description
import com.somniwave.app.ui.alarm.AlarmContract
import com.somniwave.app.ui.alarm.CommonTimeSection
import com.somniwave.app.ui.alarm.PickerStateIcon
import com.somniwave.app.ui.component.AlarmPillButton
import com.somniwave.app.ui.component.CurrentMusicCard
import com.somniwave.app.ui.component.CustomDialog
import com.somniwave.app.ui.component.DialogAction
import com.somniwave.app.ui.component.MockDataBanner
import com.somniwave.app.ui.component.SleepBottomSheet
import com.somniwave.app.ui.home.MusicBrowserSection
import com.somniwave.app.ui.music.MusicContract
import com.somniwave.app.ui.onboarding.OnboardingButton
import com.somniwave.app.ui.theme.IconSize
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.SleepTheme.primary
import com.somniwave.app.ui.theme.SleepTheme.secondary
import com.somniwave.app.ui.theme.SleepTheme.textTertiary
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.caption
import com.somniwave.app.ui.theme.title
import com.somniwave.app.util.DateTimeUtil.formatElapsedTimeFromMillis
import com.somniwave.app.util.DateTimeUtil.toAmPmTimeString
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@Composable
@ExperimentalTime
@InternalVoyagerApi
fun TrackingContent(
    trackingState: TrackingContract.State,
    alarmState: AlarmContract.State,
    musicState: MusicContract.State,
    pagerState: PagerState,
    onChangePage: (Int) -> Unit,
    elapsedSleepMusicSeconds: Int,
    elapsedSleepTimeMillis: Long,
    onFinishTracking: () -> Unit,
    onNavigateToWakeUp: () -> Unit = {},
    onTogglePlaying: () -> Unit,
    onMusicSelected: (SeedMusic?) -> Unit,
    onSendMusicIntent: (MusicContract.Intent) -> Unit = {},
    onToggleFavorite: (SeedMusic) -> Unit,
    isUserPremium: Boolean = false,
    onLockedTrackClicked: () -> Unit = {},
    onSetAlarmTime: (hour: Int, minute: Int, enable: Boolean) -> Unit,
    onDisableAlarm: () -> Unit,
) {
    val isAlarmTimePickerShow = remember { mutableStateOf(false) }
    var alarmSheetMode by remember { mutableStateOf<AlarmSheetMode?>(null) }
    var showDisableAlarmDialog by remember { mutableStateOf(false) }
    val isTrackingFinishDialogShow = remember { mutableStateOf(false) }

    val currentEndTime = trackingState.trackingEndTime
    val endInstant = currentEndTime.toInstant(TimeZone.currentSystemDefault())

    val sleepDurationMillis =
        (endInstant - trackingState.trackingStartTime.toInstant(TimeZone.currentSystemDefault())).inWholeMilliseconds
    val elapsedMinutes = elapsedSleepTimeMillis / (1000 * 60)

    val coroutineScope = rememberCoroutineScope()
    val offsetYAnim = remember { Animatable(0f) }
    val hasTriggeredFinish = remember { mutableStateOf(false) }
    val dragStartTime = remember { mutableLongStateOf(0L) }

    // 원 자체가 길게 누르는 동안 화면을 채운 뒤 기상 화면으로 이동한다.
    fun triggerGradientWakeExpansion() {
        onNavigateToWakeUp()
    }

    val dragDeltaChannel = remember { Channel<Float>(Channel.UNLIMITED) }
    LaunchedEffect(dragDeltaChannel) {
        for (dragAmount in dragDeltaChannel) {
            val current = offsetYAnim.value

            if (dragAmount < 0 || current < 0) {
                val resistanceFactor = 1f / (1f + abs(current) / 150f)
                val newOffset = current + (dragAmount * resistanceFactor)
                offsetYAnim.snapTo(newOffset)

                val dragDuration = Clock.System.now()
                    .toEpochMilliseconds() - dragStartTime.longValue

                if (!hasTriggeredFinish.value && newOffset <= -400f && dragDuration >= 250L) {
                    hasTriggeredFinish.value = true
                    isTrackingFinishDialogShow.value = true
                }
            } else {
                offsetYAnim.snapTo(current + dragAmount)
            }
        }
    }

    BackHandler(enabled = pagerState.currentPage == 0) {
        isTrackingFinishDialogShow.value = true
    }
    BackHandler(enabled = pagerState.currentPage == 1) {
        onChangePage(0)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SleepTheme.background)
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            userScrollEnabled = false,
        ) { page ->
            if (page == 1) {
                TrackingMusicPage(
                    musicState = musicState,
                    onChangePage = onChangePage,
                    isUserPremium = isUserPremium,
                    onMusicSelected = onMusicSelected,
                    onToggleFavorite = onToggleFavorite,
                    onLockedTrackClicked = onLockedTrackClicked,
                )
                return@HorizontalPager
            }
            Box(modifier = Modifier.fillMaxSize()) {
                if (trackingState.isMockData) {
                    MockDataBanner(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .windowInsetsPadding(WindowInsets.statusBars)
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .windowInsetsPadding(WindowInsets.statusBars),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                BreathingDot()
                                Text(
                                    text = stringResource(Res.string.tracking_measuring_title),
                                    style = MaterialTheme.typography.caption,
                                    color = SleepTheme.textSecondary,
                                )
                            }
                            Spacer(modifier = Modifier.weight(1f))
                        }
                        if (musicState.isMusicEnabled) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CurrentMusicCard(
                                    musicState = musicState,
                                    elapsedSleepMusicSeconds = elapsedSleepMusicSeconds,
                                    onTogglePlaying = onTogglePlaying,
                                    onToggleFavorite = onToggleFavorite,
                                    reduced = true,
                                    onSendIntent = onSendMusicIntent,
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(bottom = 68.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceAround,
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val alarmOn = alarmState.isAlarmEnabled
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                PickerStateIcon(
                                    painter = painterResource(Res.drawable.ic_alarm),
                                    contentDescription = stringResource(Res.string.tracking_alarm_icon_description),
                                    activeColor = secondary,
                                    isEnabled = alarmOn,
                                )
                                Text(
                                    text = if (!alarmOn) {
                                        stringResource(Res.string.tracking_alarm_off_label)
                                    } else if (trackingState.isTimeLoaded) {
                                        if (alarmState.isSmartAlarmEnabled && !alarmState.isSmartAlarmLocked) {
                                            smartAlarmWindowLabel(
                                                trackingState.trackingEndTime.hour,
                                                trackingState.trackingEndTime.minute,
                                                alarmState.selectedSmartAlarmRange,
                                            )
                                        } else {
                                            trackingState.trackingEndTime.toAmPmTimeString()
                                        }
                                    } else {
                                        ""
                                    },
                                    style = MaterialTheme.typography.body,
                                    color = if (alarmOn) SleepTheme.textPrimary else SleepTheme.textSecondary,
                                )
                            }
                            if (!alarmState.isAlarmEnabled) {
                                AlarmPillButton(
                                    text = stringResource(Res.string.tracking_alarm_enable_badge),
                                    color = primary,
                                    textColor = SleepTheme.textPrimary,
                                    trailingIcon = painterResource(Res.drawable.ic_alarm),
                                    trailingIconSize = IconSize.Default,
                                    onClick = { alarmSheetMode = AlarmSheetMode.Enable },
                                )
                            } else if (!trackingState.isAlarmTriggered) {
                                AlarmPillButton(
                                    text = stringResource(Res.string.tracking_alarm_disable_hold),
                                    color = primary,
                                    textColor = SleepTheme.textPrimary,
                                    trailingIcon = painterResource(Res.drawable.ic_close),
                                    trailingIconSize = IconSize.Default,
                                    onClick = { showDisableAlarmDialog = true },
                                )
                            }
                        }

                        TimeSection(
                            alarmState = alarmState.copy(
                                alarmHour = trackingState.trackingEndTime.hour,
                                alarmMinute = trackingState.trackingEndTime.minute,
                            ),
                            elapsedSleepTimeMillis = elapsedSleepTimeMillis,
                            sleepDurationMillis = sleepDurationMillis,
                            isTimeLoaded = trackingState.isTimeLoaded,
                            isAlarmTriggered = trackingState.isAlarmTriggered,
                            isAlarmTimePickerShow = isAlarmTimePickerShow,
                            onChangeAlarmTimeClick = {
                                if (isAlarmTimePickerShow.value) {
                                    isAlarmTimePickerShow.value = false
                                } else {
                                    alarmSheetMode = AlarmSheetMode.Change
                                }
                            },
                            onWakeUp = { triggerGradientWakeExpansion() },
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 8.dp)
                        .padding(bottom = 16.dp)
                        .wrapContentHeight()
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    hasTriggeredFinish.value = false
                                    dragStartTime.longValue = Clock.System.now().toEpochMilliseconds()
                                    coroutineScope.launch { offsetYAnim.snapTo(0f) }
                                },
                                onDragEnd = {
                                    coroutineScope.launch {
                                        offsetYAnim.animateTo(targetValue = 0f, animationSpec = spring())
                                    }
                                },
                                onDragCancel = {
                                    coroutineScope.launch { offsetYAnim.animateTo(0f) }
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    dragDeltaChannel.trySend(dragAmount)
                                }
                            )
                        },
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val dragProgress =
                        if (offsetYAnim.value < 0f) (-offsetYAnim.value / 400f).coerceIn(0f, 1f) else 0f
                    Icon(
                        modifier = Modifier.size(IconSize.Default),
                        painter = painterResource(Res.drawable.ic_caret_up),
                        tint = SleepTheme.iconSecondary,
                        contentDescription = null,
                    )
                    Text(
                        text = if (dragProgress == 0f) stringResource(Res.string.tracking_swipe_up_hint)
                        else stringResource(Res.string.tracking_swipe_up_all_the_way),
                        style = MaterialTheme.typography.body,
                        color = SleepTheme.textSecondary,
                    )
                    val textTertiary = textTertiary
                    val primary = primary
                    Canvas(modifier = Modifier.fillMaxWidth().height(8.dp)) {
                        drawRoundRect(
                            color = textTertiary,
                            cornerRadius = CornerRadius(8.dp.toPx()),
                            topLeft = Offset(0f, 0f),
                            size = Size(size.width, size.height),
                        )
                        drawRoundRect(
                            color = primary,
                            cornerRadius = CornerRadius(8.dp.toPx()),
                            topLeft = Offset(0f, 0f),
                            size = Size(size.width * dragProgress, size.height),
                        )
                    }
                }
            }
        }

        if (pagerState.currentPage == 0) {
            IconButton(
                onClick = { onChangePage(1) },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    // 하단 스와이프 진행률 UI와 겹치지 않도록 음악 화면 이동 버튼을 위로 올린다.
                    .padding(end = 16.dp, bottom = 64.dp)
                    .size(48.dp)
                    .background(primary, CircleShape),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_music),
                    contentDescription = stringResource(Res.string.tracking_music_page_title),
                    tint = SleepTheme.onPrimary,
                    modifier = Modifier.size(IconSize.Default),
                )
            }
        }

        if (showDisableAlarmDialog) {
            CustomDialog(
                onDismissRequest = { showDisableAlarmDialog = false },
                title = stringResource(Res.string.tracking_alarm_disable_confirm_title),
                message = stringResource(Res.string.tracking_alarm_disable_confirm_message),
                confirm = DialogAction(
                    text = stringResource(Res.string.tracking_alarm_disable_confirm_action),
                    isDestructive = true,
                    onClick = {
                        showDisableAlarmDialog = false
                        isAlarmTimePickerShow.value = false
                        onDisableAlarm()
                    },
                ),
                dismiss = DialogAction(
                    text = stringResource(Res.string.common_cancel),
                    onClick = { showDisableAlarmDialog = false },
                ),
            )
        }

        alarmSheetMode?.let { mode ->
            val initialHour = if (mode == AlarmSheetMode.Enable) alarmState.alarmHour else trackingState.trackingEndTime.hour
            val initialMinute = if (mode == AlarmSheetMode.Enable) alarmState.alarmMinute else trackingState.trackingEndTime.minute
            var sheetHour by remember(mode) { mutableIntStateOf(initialHour) }
            var sheetMinute by remember(mode) { mutableIntStateOf(initialMinute) }
            SleepBottomSheet(onDismissRequest = { alarmSheetMode = null }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 8.dp)
                        .padding(bottom = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(
                            if (mode == AlarmSheetMode.Enable) Res.string.tracking_alarm_enable_sheet_title
                            else Res.string.tracking_change_alarm_time
                        ),
                        style = MaterialTheme.typography.title,
                        color = SleepTheme.textPrimary,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        PickerStateIcon(
                            painter = painterResource(Res.drawable.ic_alarm),
                            contentDescription = stringResource(Res.string.alarm_time_setting_description),
                            activeColor = secondary,
                            isEnabled = true,
                        )
                        CommonTimeSection(
                            pickerKey = "alarm-sheet-$mode",
                            selectedHour = sheetHour,
                            selectedMinute = sheetMinute,
                            isEnabled = true,
                            shadowColor = secondary,
                            onChangeHour = { sheetHour = it },
                            onChangeMinute = { m, _ -> sheetMinute = m },
                            onLiveHour = { sheetHour = it },
                            onLiveMinute = { sheetMinute = it },
                        )
                    }
                    OnboardingButton(
                        text = if (mode == AlarmSheetMode.Enable) {
                            stringResource(Res.string.tracking_alarm_enable_confirm, amPmLabel(sheetHour, sheetMinute))
                        } else {
                            stringResource(Res.string.common_confirm_short)
                        },
                        onClick = {
                            alarmSheetMode = null
                            onSetAlarmTime(sheetHour, sheetMinute, mode == AlarmSheetMode.Enable)
                            isAlarmTimePickerShow.value = mode == AlarmSheetMode.Change
                        },
                    )
                }
            }
        }

        if (isTrackingFinishDialogShow.value) {
            val message = if (elapsedMinutes < 30) {
                stringResource(Res.string.tracking_finish_dialog_message_no_report)
            } else {
                stringResource(Res.string.tracking_finish_dialog_message_normal)
            }
            CustomDialog(
                onDismissRequest = { isTrackingFinishDialogShow.value = false },
                title = stringResource(Res.string.tracking_finish_dialog_title),
                message = message,
                confirm = DialogAction(
                    text = stringResource(Res.string.tracking_finish_confirm),
                    isDestructive = true,
                    onClick = {
                        isTrackingFinishDialogShow.value = false
                        onFinishTracking()
                    },
                ),
                dismiss = DialogAction(
                    text = stringResource(Res.string.tracking_finish_dismiss),
                    onClick = { isTrackingFinishDialogShow.value = false },
                ),
            )
        }
    }
}

@Composable
private fun TrackingMusicPage(
    musicState: MusicContract.State,
    isUserPremium: Boolean,
    onMusicSelected: (SeedMusic?) -> Unit,
    onChangePage: (Int) -> Unit,
    onToggleFavorite: (SeedMusic) -> Unit,
    onLockedTrackClicked: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 8.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            IconButton(
                onClick = { onChangePage(0) },
                modifier = Modifier.align(Alignment.CenterStart),
            ) {
                Icon(
                    modifier = Modifier.size(IconSize.Default),
                    painter = painterResource(Res.drawable.ic_caret_left),
                    tint = SleepTheme.iconPrimary,
                    contentDescription = stringResource(Res.string.common_back)
                )
            }
            Text(
                text = stringResource(Res.string.tracking_music_page_title),
                style = MaterialTheme.typography.title,
                color = SleepTheme.textPrimary,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        val musicGridState = androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState()
        Box(
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            MusicBrowserSection(
                modifier = Modifier.fillMaxSize(),
                musicState = musicState,
                isUserPremium = isUserPremium,
                gridState = musicGridState,
                onMusicSelected = {
                    onMusicSelected(it)
                    onChangePage(0)
                },
                onToggleFavorite = onToggleFavorite,
                onLockedTrackClicked = onLockedTrackClicked,
            )
            // 하단 썸네일을 살짝 가려 아래로 더 스크롤할 수 있음을 자연스럽게 보여 준다.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(24.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, SleepTheme.background),
                        ),
                    ),
            )
        }
    }
}

@Composable
fun TimeSection(
    alarmState: AlarmContract.State,
    elapsedSleepTimeMillis: Long,
    sleepDurationMillis: Long,
    isTimeLoaded: Boolean,
    isAlarmTriggered: Boolean = false,
    isAlarmTimePickerShow: MutableState<Boolean>,
    onChangeAlarmTimeClick: () -> Unit,
    onWakeUp: () -> Unit,
) {
    val trackColor = SleepTheme.textTertiary
    val outerDiameter = 220.dp
    val innerDiameter = 212.dp
    val isAlarmOn = alarmState.isAlarmEnabled
    val wakeHoldProgress = remember { Animatable(0f) }

    Box(
        // 알람 ON/OFF와 무관하게 같은 크기의 영역을 유지해 경과 시간의 세로 위치를 고정한다.
        modifier = Modifier.size(outerDiameter),
        contentAlignment = Alignment.Center,
    ) {
        val animatedDuration = remember { Animatable(sleepDurationMillis.toFloat()) }
        var durationInitialized by remember { mutableStateOf(false) }
        LaunchedEffect(sleepDurationMillis, isTimeLoaded) {
            if (!isTimeLoaded) return@LaunchedEffect
            if (!durationInitialized) {
                animatedDuration.snapTo(sleepDurationMillis.toFloat())
                durationInitialized = true
            } else {
                animatedDuration.animateTo(
                    targetValue = sleepDurationMillis.toFloat(),
                    animationSpec = spring(stiffness = Spring.StiffnessLow),
                )
            }
        }
        LaunchedEffect(isAlarmTriggered) {
            if (!isAlarmTriggered) wakeHoldProgress.snapTo(0f)
            if (isAlarmTriggered) isAlarmTimePickerShow.value = false
        }

        if (isAlarmOn) {
            Box(
                modifier = Modifier
                    .size(innerDiameter)
                    .pointerInput(isAlarmTimePickerShow.value, isAlarmTriggered) {
                        if (!isAlarmTimePickerShow.value && isAlarmTriggered) {
                            detectTapGestures(
                                onPress = {
                                    val completed = coroutineScope {
                                        val progressJob = launch {
                                            wakeHoldProgress.animateTo(
                                                targetValue = 1f,
                                                animationSpec = tween(durationMillis = 900, easing = LinearEasing),
                                            )
                                        }
                                        tryAwaitRelease()
                                        progressJob.cancel()
                                        wakeHoldProgress.value >= 0.98f
                                    }
                                    if (completed) {
                                        // 화면을 이미 채운 상태를 유지한 채 기상 화면으로 이동한다.
                                        onWakeUp()
                                    } else {
                                        wakeHoldProgress.snapTo(0f)
                                    }
                                }
                            )
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                // 피커를 띄운 상태에서는 그라데이션 원 배경을 완전히 숨긴다.
                Box(
                    modifier = Modifier
                        .size(innerDiameter)
                        .scale(if (isAlarmTriggered) 1f + 7f * wakeHoldProgress.value else 1f)
                        .clip(CircleShape)
                        .background(
                            brush = Brush.verticalGradient(colors = listOf(secondary, primary)),
                            shape = CircleShape,
                        )
                        .then(if (isAlarmTriggered) Modifier else Modifier.background(SleepTheme.background, CircleShape))
                        .then(if (isAlarmTimePickerShow.value || !isAlarmTriggered) Modifier.background(SleepTheme.background, CircleShape) else Modifier),
                )
                if (isAlarmTimePickerShow.value && isTimeLoaded && !isAlarmTriggered) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        CommonTimeSection(
                            pickerKey = "alarm-display-${alarmState.alarmHour}-${alarmState.alarmMinute}",
                            selectedHour = alarmState.alarmHour,
                            selectedMinute = alarmState.alarmMinute,
                            isEnabled = true,
                            shadowColor = secondary,
                            digitColor = SleepTheme.textPrimary,
                            scrollEnabled = false,
                            showNeighbors = false,
                            onChangeHour = {},
                            onChangeMinute = { _, _ -> },
                        )
                        AlarmPillButton(
                            text = stringResource(Res.string.tracking_close_alarm_picker),
                            color = primary,
                            textColor = SleepTheme.textPrimary,
                            trailingIcon = painterResource(Res.drawable.ic_close),
                            onClick = onChangeAlarmTimeClick,
                        )
                    }
                } else {
                    // 시간 텍스트는 항상 원의 정중앙에 두고, 알람 조작 버튼은 아래에 별도 배치한다.
                    // 버튼이 나타나거나 사라져도 분·초 텍스트의 기준 좌표가 바뀌지 않는다.
                    Box(modifier = Modifier.fillMaxSize()) {
                        ElapsedSleepTimeContent(
                            elapsedSleepTimeMillis = elapsedSleepTimeMillis,
                            modifier = Modifier.align(Alignment.Center),
                        )
                        if (isAlarmTriggered) {
                            Text(
                                text = "길게 눌러 기상 알람 해제",
                                style = MaterialTheme.typography.body,
                                color = SleepTheme.textPrimary,
                                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp),
                            )
                        } else if (isTimeLoaded && isAlarmOn) {
                            AlarmPillButton(
                                text = stringResource(Res.string.tracking_change_alarm_time),
                                color = SleepTheme.primary,
                                textColor = SleepTheme.textPrimary,
                                trailingIcon = painterResource(Res.drawable.ic_pencil),
                                trailingIconTint = primary,
                                trailingIconSize = IconSize.Default,
                                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp),
                                onClick = onChangeAlarmTimeClick,
                            )
                        }
                    }
                }
            }

            if (isTimeLoaded && durationInitialized && !isAlarmTriggered) {
                val primary = primary
                val secondary = secondary
                val smoothElapsed = elapsedSleepTimeMillis.coerceAtLeast(0L)
                val duration = animatedDuration.value
                val rawProgress = if (duration > 0f) (smoothElapsed.toFloat() / duration).coerceIn(0f, 1f) else 0f
                val progress by animateFloatAsState(
                    targetValue = rawProgress,
                    animationSpec = tween(durationMillis = 950, easing = LinearEasing),
                    label = "wakeAlarmClockwiseProgress",
                )
                Canvas(modifier = Modifier.size(outerDiameter)) {
                    drawArc(
                        color = trackColor,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(8.dp.toPx()),
                    )
                    drawArc(
                        brush = Brush.verticalGradient(colors = listOf(secondary, primary)),
                        startAngle = -90f,
                        sweepAngle = progress * 360f,
                        useCenter = false,
                        style = Stroke(8.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }
        } else {
            ElapsedSleepTimeContent(
                elapsedSleepTimeMillis = elapsedSleepTimeMillis,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}

@Composable
private fun ElapsedSleepTimeContent(
    elapsedSleepTimeMillis: Long,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = stringResource(Res.string.tracking_elapsed_prefix),
            style = MaterialTheme.typography.caption,
            color = SleepTheme.textSecondary,
        )
        Text(
            text = formatElapsedTimeFromMillis(elapsedSleepTimeMillis),
            style = MaterialTheme.typography.title,
            color = SleepTheme.textPrimary,
        )
        Text(
            text = stringResource(Res.string.tracking_elapsed_suffix),
            style = MaterialTheme.typography.caption,
            color = SleepTheme.textSecondary,
        )
    }
}

private fun smartAlarmWindowLabel(hour: Int, minute: Int, rangeMinutes: Int): String {
    val end = (hour * 60 + minute).coerceIn(0, 1439)
    val start = (end - rangeMinutes + 1440) % 1440
    fun label(total: Int): String = LocalDateTime(2000, 1, 1, total / 60, total % 60).toAmPmTimeString()
    return "${label(start)}~${label(end)}"
}


@Composable
private fun BreathingDot() {
    val transition = rememberInfiniteTransition(label = "measuring")
    val breath by transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath"
    )
    Box(
        modifier = Modifier
            .size(10.dp)
            .scale(0.8f + breath * 0.2f)
            .alpha(breath)
            .background(primary, CircleShape)
    )
}

private enum class AlarmSheetMode { Enable, Change }

private fun amPmLabel(hour: Int, minute: Int): String =
    LocalDateTime(2000, 1, 1, hour, minute).toAmPmTimeString()
