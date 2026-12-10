@file:OptIn(ExperimentalMaterial3Api::class)

package com.somniwave.app.ui.tracking

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import com.somniwave.app.ui.onboarding.OnboardingButton
import kotlinx.datetime.LocalDateTime
import com.somniwave.app.resources.common_confirm_short
import com.somniwave.app.resources.common_cancel
import com.somniwave.app.resources.tracking_alarm_enable_confirm
import com.somniwave.app.resources.tracking_alarm_enable_sheet_title
import com.somniwave.app.resources.tracking_alarm_disable_confirm_action
import com.somniwave.app.resources.tracking_alarm_disable_confirm_message
import com.somniwave.app.resources.tracking_alarm_disable_confirm_title
import com.somniwave.app.resources.tracking_alarm_disable_hold
import com.somniwave.app.resources.tracking_alarm_enable_badge
import kotlinx.coroutines.delay
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.draw.clip
import androidx.compose.material3.TextButton
import com.somniwave.app.ui.component.SleepBottomSheet
import com.somniwave.app.ui.component.SleepSnackbarKind
import com.somniwave.app.ui.component.SleepNoticeBar
import com.somniwave.app.ui.component.HoldToConfirmButton
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import com.somniwave.app.enum_.PredictionStageType
import com.somniwave.app.ui.alarm.PickerStateIcon
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.annotation.InternalVoyagerApi
import cafe.adriel.voyager.navigator.internal.BackHandler
import com.somniwave.app.domain.model.SeedMusic
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.tracking_measuring_title
import androidx.compose.foundation.BorderStroke
import com.somniwave.app.resources.ic_lock
import com.somniwave.app.resources.*
import com.somniwave.app.ui.alarm.AlarmContract
import com.somniwave.app.ui.alarm.CommonTimeSection
import com.somniwave.app.ui.component.CurrentMusicCard
import com.somniwave.app.ui.component.CustomDialog
import com.somniwave.app.resources.tracking_change_alarm_time
import com.somniwave.app.resources.tracking_change_alarm_time
import com.somniwave.app.ui.component.AlarmPillButton
import com.somniwave.app.ui.component.DialogAction
import com.somniwave.app.ui.component.MockDataBanner
import com.somniwave.app.ui.home.MusicBrowserSection
import com.somniwave.app.ui.music.MusicContract
import com.somniwave.app.ui.theme.IconSize
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.SleepTheme.primary
import com.somniwave.app.ui.theme.SleepTheme.secondary
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.caption
import com.somniwave.app.ui.theme.display
import com.somniwave.app.ui.theme.title
import com.somniwave.app.util.DateTimeUtil.formatElapsedTimeFromMillis
import com.somniwave.app.util.DateTimeUtil.toAmPmTimeString
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import com.somniwave.app.ui.theme.body

/**
 * 측정 중 화면의 실제 UI. 경과 시간/진행 링/현재 수면 단계를 실시간으로 보여주고,
 * 위로 스와이프하거나 뒤로가기를 누르면 종료 확인 다이얼로그를 띄운다.
 * 다이얼로그에서 확인하면 [onFinishTracking] 으로 실제 종료 처리를 위로 전달한다.
 */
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
    onTogglePlaying: () -> Unit,
    onMusicSelected: (SeedMusic?) -> Unit,
    onSendMusicIntent: (MusicContract.Intent) -> Unit = {},
    onToggleFavorite: (SeedMusic) -> Unit,
    // 예전에는 측정 화면이 이 두 값을 받지 않아서, 음악 목록이 사용자의 구독 상태를 모르고
    // 유료곡을 전부 잠긴 것으로 그렸다.
    isUserPremium: Boolean = false,
    onLockedTrackClicked: () -> Unit = {},
    /** 알람 시각을 확정한다(확인 팝업·켜기 시트). enable=true 면 꺼져 있던 알람도 켠다. */
    onSetAlarmTime: (hour: Int, minute: Int, enable: Boolean) -> Unit,
    /** 길게 누르기 + 확인 팝업을 거친 뒤 기상 알람을 끈다. */
    onDisableAlarm: () -> Unit,
) {
    val isAlarmTimePickerShow = remember { mutableStateOf(false) }
    // 측정 중 알람 조작 상태.
    // 알람 시각 시트: 꺼진 알람을 켤 때(Enable)와 연필 → "알람 시각 변경"(Change)이 같은 시트를 쓴다.
    // 가운데 피커는 표시 전용이라 시각은 이 시트에서만 바꾼다(예전처럼 피커를 돌리고 확인 팝업을 거치지 않는다).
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

    // 🐛 버그 수정: 예전에는 onVerticalDrag가 호출될 때마다(포인터가 조금만 움직여도 연달아
    // 들어옴) coroutineScope.launch{}로 매번 새 코루틴을 띄워 offsetYAnim을 읽고-갱신했다.
    // 실제 손가락 스와이프처럼 이벤트가 촘촘히 들어오면 여러 코루틴이 동시에 같은 값을
    // 읽어 일부 갱신이 뒤엉켜 유실됐다(마지막에 끝난 코루틴만 반영) — 아무리 길게/세게 끌어도
    // 제스처가 거의 반응하지 않던 원인. 채널로 델타를 순서대로 큐잉하고 전용 코루틴
    // 하나에서만 순차 처리해 갱신이 섞이지 않게 한다.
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

    // 0 = 측정 화면, 1 = 음악 선택. 예전에는 showMusicList 로 바텀시트를 띄우게 되어
    // 있었지만 그 값을 true 로 바꾸는 코드가 어디에도 없어 영원히 닫힌 채였다. 잠들기 직전에
    // 곡을 바꾸려면 시트를 여는 버튼을 찾는 것보다 화면을 미는 쪽이 눈을 덜 쓴다.


    // 물음표 아이콘을 제거하고 수면 단계 인디케이터로 대체했다.

    BackHandler(enabled = pagerState.currentPage == 0) {
        isTrackingFinishDialogShow.value = true
    }
    // 음악 선택 페이지에서는 뒤로가기가 측정 중 화면으로 이동한다.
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
            // 🎨 UI/UX 개편: "스와이프 제스처를 모두 걷어내고 플로팅 버튼으로" — 상하/좌우
            // 스와이프 둘 다 발견하기 어렵다는 피드백에 따라 터치로는 페이지가 넘어가지 않게
            // 막고, 아래 플로팅 버튼으로만 음악 선택 페이지로 이동한다.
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
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // 왼쪽 "측정 중" / 가운데 경과 시간 / 오른쪽 도움말.
                // 좌우 블록에 같은 weight 를 줘야 가운데 시간이 **화면 정중앙**에 온다.
                // SpaceBetween 으로만 두면 양쪽 폭이 달라 시간이 한쪽으로 쏠린다.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        BreathingDot()
                        Text(
                            text = stringResource(Res.string.tracking_measuring_title),
                            style = MaterialTheme.typography.caption,
                            color = SleepTheme.textSecondary,
                        )
                    }
                    Text(
                        text = formatElapsedTimeFromMillis(elapsedSleepTimeMillis),
                        style = MaterialTheme.typography.display,
                        color = SleepTheme.textPrimary
                    )
                    // 오른쪽 수면 단계 텍스트는 제거됐지만, 왼쪽 weight(1f)와 균형을 맞춰
                    // 시간 텍스트를 계속 가운데에 두기 위해 빈 weight(1f) 공간은 남긴다.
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
                            // 낮은 카드: 240dp 카드가 작은 화면에서 아래 "수면 종료" 스와이프 바를 화면 밖으로 밀었다.
                            reduced = true,
                            onSendIntent = onSendMusicIntent,
                        )
                    }
                }
                // 기상 알람 줄과 그 바로 아래 "길게 눌러 끄기"(켜짐) / "기상 알람 켜기"(꺼짐)를 한 묶음으로 둔다.
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                // 켜져 있으면 알람 아이콘은 primary, 시각·연필은 흰색으로 또렷하게. 꺼져 있으면 흐리게.
                val alarmOn = alarmState.isAlarmEnabled
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // 홈 알람 카드의 기상 아이콘과 같은 secondary + 블러 그림자. 꺼져 있으면 흐린 색.
                    PickerStateIcon(
                        painter = painterResource(Res.drawable.ic_alarm),
                        contentDescription = stringResource(Res.string.tracking_alarm_icon_description),
                        activeColor = secondary,
                        isEnabled = alarmOn,
                    )
                    Text(
                        text = if (alarmState.isAlarmEnabled) {
                            if (trackingState.isTimeLoaded) {
                                stringResource(Res.string.tracking_wake_alarm_label, trackingState.trackingEndTime.toAmPmTimeString())
                            } else ""
                        } else {
                            stringResource(Res.string.tracking_alarm_off_label)
                        },
                        style = MaterialTheme.typography.body,
                        color = if (alarmOn) SleepTheme.textPrimary else SleepTheme.textSecondary,
                    )
                    // 🎨 UI/UX 개편: 알람이 꺼져 있으면 편집할 시간이 없으므로 수정 버튼도 숨긴다.
                    // 대신 아래 "기상 알람 켜기" 뱃지로 켤 수 있다.
                    if (alarmState.isAlarmEnabled) {
                        IconButton(
                            modifier = Modifier.size(IconSize.Default),
                            onClick = {
                                isAlarmTimePickerShow.value = !isAlarmTimePickerShow.value
                            }
                        ) {
                            Icon(
                                modifier = Modifier.size(IconSize.Default),
                                painter = painterResource(Res.drawable.ic_pencil),
                                tint = SleepTheme.primary,
                                contentDescription = stringResource(Res.string.tracking_change_alarm_time)
                            )
                        }
                    }
                }
                if (!alarmState.isAlarmEnabled) {
                    // "길게 눌러 끄기"와 같은 모양, 동작만 탭.
                    AlarmPillButton(
                        text = stringResource(Res.string.tracking_alarm_enable_badge),
                        color = primary,
                        textColor = SleepTheme.textPrimary,
                        onClick = { alarmSheetMode = AlarmSheetMode.Enable },
                    )
                }
                // 기상 알람 끄기 — 알람이 켜져 있으면 피커를 열지 않아도 늘 기상 시각 바로 아래에 둔다.
                // 실수로 끄지 않도록 길게 눌러야 하고, 다시 한 번 확인한다.
                if (alarmState.isAlarmEnabled) {
                    HoldToConfirmButton(
                        text = stringResource(Res.string.tracking_alarm_disable_hold),
                        // 안쪽·테두리·채워지는 색 모두 primary 계열, 글자는 읽기 쉽게 기본 글자색.
                        color = primary,
                        textColor = SleepTheme.textPrimary,
                        onConfirmed = { showDisableAlarmDialog = true },
                    )
                }
                }
                TimeSection(
                    // 🐛 버그 수정: 여기서 isAlarmEnabled=true로 하드코딩된 새 AlarmContract.State를
                    // 매번 새로 만들어서, 홈 화면에서 알람이 꺼져 있어도 측정 중 화면에는 항상 켜진
                    // 것처럼 보였다. 실제 알람 상태(alarmViewModel.state, 다른 화면들과 같은 소스)를
                    // 그대로 받아 쓴다 — 시각은 트래킹 시작 시점에 확정된 trackingEndTime을 그대로
                    // 쓰되(다음날로 넘어가는 보정이 이미 반영돼 있음), on/off만 실제 값으로 교체.
                    alarmState = alarmState.copy(
                        alarmHour = trackingState.trackingEndTime.hour,
                        alarmMinute = trackingState.trackingEndTime.minute,
                    ),
                    elapsedSleepTimeMillis = elapsedSleepTimeMillis,
                    sleepDurationMillis = sleepDurationMillis,
                    currentStage = trackingState.displaySleepStageType,
                    isTimeLoaded = trackingState.isTimeLoaded,
                    isAlarmTimePickerShow = isAlarmTimePickerShow,
                    onChangeAlarmTimeClick = { alarmSheetMode = AlarmSheetMode.Change },
                )
                Column(
                    // 아래 pointerInput: 위로 400px 이상, 250ms 이상 끌어올리면(스와이프 업)
                    // 종료 확인 다이얼로그를 띄우는 제스처. 드래그 중에는 저항감(resistanceFactor)을
                    // 줘서 끝까지 끌어야 트리거되는 느낌을 준다.
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentHeight()
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    hasTriggeredFinish.value = false
                                    dragStartTime.longValue =
                                        Clock.System.now().toEpochMilliseconds()
                                    coroutineScope.launch { offsetYAnim.snapTo(0f) }
                                },
                                onDragEnd = {
                                    coroutineScope.launch {
                                        offsetYAnim.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring()
                                        )
                                    }
                                },
                                onDragCancel = {
                                    coroutineScope.launch {
                                        offsetYAnim.animateTo(0f)
                                    }
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    // 순서를 보장하려고 직접 처리하지 않고 dragDeltaChannel의
                                    // 전용 소비자 코루틴 하나로 넘긴다(위 주석 참고).
                                    dragDeltaChannel.trySend(dragAmount)
                                }
                            )
                        },
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val primaryColor = primary
                    val trackColor = SleepTheme.textTertiary
                    val dragProgress = if (offsetYAnim.value < 0f) (-offsetYAnim.value / 400f).coerceIn(0f, 1f) else 0f
                    // 예전에는 IconButton(onClick = {}) 이라 눌러도 아무 일이 없었다. 누를 수
                    // 있어 보이는 모양이 반응하지 않으면 제스처를 못 찾은 사용자가 더 헤맨다.
                    Icon(
                        modifier = Modifier.size(IconSize.Default),
                        painter = painterResource(Res.drawable.ic_caret_up),
                        tint = SleepTheme.iconSecondary,
                        contentDescription = null
                    )
                    Text(
                        text = if (dragProgress == 0f) stringResource(Res.string.tracking_swipe_up_hint)
                            else stringResource(Res.string.tracking_swipe_up_all_the_way),
                        style = MaterialTheme.typography.body,
                        color = SleepTheme.textSecondary
                    )

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                    ) {
                        drawRoundRect(
                            color = trackColor,
                            cornerRadius = CornerRadius(8.dp.toPx()),
                            topLeft = Offset(0f, 0f),
                            size = Size(size.width, size.height)
                        )
                        drawRoundRect(
                            color = primaryColor,
                            cornerRadius = CornerRadius(8.dp.toPx()),
                            topLeft = Offset(0f, 0f),
                            size = Size(
                                width = size.width * dragProgress,
                                height = size.height
                            )
                        )
                    }
                }
            }
                // 🎨 UI/UX 개편: 제거한 스와이프 제스처 대신, 눌러서 음악 선택 페이지로
                // 이동하는 원형 버튼. 하단 종료-제스처 영역과 겹치지 않게 충분히 띄운다.
                FloatingActionButton(
                    onClick = { onChangePage(1) },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 24.dp, bottom = 100.dp),
                    containerColor = primary,
                    contentColor = SleepTheme.onPrimary,
                    shape = CircleShape,
                    elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_music),
                        contentDescription = stringResource(Res.string.tracking_music_fab_description),
                        modifier = Modifier.size(IconSize.Default)
                    )
                }
            }
        }
    }

    // 11: 길게 눌러 끄기 → 한 번 더 확인.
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
    // 10: 꺼진 알람 켜기 / 연필 → "알람 시각 변경". 피커가 있는 바텀시트에서 고르고 확인해야 반영된다.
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
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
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
                    },
                )
            }
        }
    }
    if (isTrackingFinishDialogShow.value) {
        // 30분을 넘기지 못하면 저장은 되지만 리포트가 만들어지지 않는다. 예전에는 5분 미만
        // 기록을 통째로 버리는 분기가 하나 더 있었는데, 짧게 잰 기록도 남겨 두기로 했다.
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

/**
 * 측정 중 화면에서 좌우로 밀면 나오는 음악 선택 페이지.
 *
 * 바텀시트가 아니라 같은 화면의 다른 장이다. 시트는 뜨고 지는 애니메이션과 스크림 때문에
 * 어두운 방에서 화면이 한 번 밝아지는데, 잠들려는 사람에게는 그게 가장 거슬린다.
 */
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
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {

        // 좌우 스와이프로 측정 화면에 되돌아갈 수 없게 된 뒤부터는, 버튼이 유일한 복귀 경로다.
        // 다른 화면(수면 및 알람 설정, 앱 정보)과 스타일을 통일한다.
        // 뒤로 버튼은 왼쪽, 제목은 가로 가운데.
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
        MusicBrowserSection(
            modifier = Modifier.weight(1f),
            musicState = musicState,
            isUserPremium = isUserPremium,
            onMusicSelected = {
                onMusicSelected(it)
                onChangePage(0)
            },
            onToggleFavorite = onToggleFavorite,
            onLockedTrackClicked = onLockedTrackClicked,
        )
    }
}

/** 측정 화면의 경과 시간·기상 예정 시각 영역. */
@Composable
fun TimeSection(
    alarmState: AlarmContract.State,
    elapsedSleepTimeMillis: Long,
    sleepDurationMillis: Long,
    currentStage: PredictionStageType,
    /** 실제 측정 시각이 들어왔는지. 들어오기 전엔 링과 알람 시각을 그리지 않는다. */
    isTimeLoaded: Boolean,
    /** 연필을 눌렀을 때만 true — 그때만 가운데에 알람 시각을 보여 주고, 평소엔 현재 수면 단계를 보여 준다. */
    isAlarmTimePickerShow: MutableState<Boolean>,
    /** 피커 아래 "알람 시각 변경" 버튼. 시각은 바텀시트에서 바꾼다. */
    onChangeAlarmTimeClick: () -> Unit,
) {
    val gradientBrush = Brush.sweepGradient(
        0.0f to primary,
        0.5f to secondary,
        1.0f to primary
    )
    val trackColor = SleepTheme.textTertiary
    // 🎨 UI/UX 개편: "경과시간 링 크기 확대" — 240dp → 280dp. 선 굵기도 같은 비율(6dp → 8dp)로
    // 키워야 더 커진 링에 비해 얇아 보이지 않는다.
    //
    // 다만 알람이 활성화되면 아래에 기상 시각 피커까지 같이 떠서 화면이 빡빡해지므로,
    // 그때만 링 크기를 줄인다(알람이 꺼져 있으면 기존 280dp 그대로).
    val boxSize = if (alarmState.isAlarmEnabled) 220.dp else 280.dp
    Box(
        modifier = Modifier.size(boxSize),
        contentAlignment = Alignment.Center
    ) {
        // 경과 시간은 1초에 한 번만 갱신된다. 그 값을 그대로 그리면 트랙이 1초씩 계단처럼
        // 움직인다. 예전에는 1초짜리 tween 으로 틱 사이를 메웠는데, 틱이 조금이라도 늦게
        // 오면 애니메이션이 먼저 끝나 그 자리에 멈췄다가 다시 출발해 오히려 더 끊겨 보였다.
        //
        // 그래서 틱 사이를 보간하는 대신 매 프레임 실제 시계를 읽어 진행도를 직접 계산한다.
        // 이 값은 Canvas 의 그리기 람다 안에서만 읽으므로 컴포지션은 다시 돌지 않고
        // 그리기만 다시 일어난다.
        //
        // 다만 틱이 멈춘 채(앱이 잠시 멈춤 등) 시계만 흘러가면 링이 계속 차오르다 다음 틱에 뒤로 돌아갔다.
        // 마지막 틱 이후 보간은 최대 [MAX_ELAPSED_INTERPOLATION_MILLIS] 까지만 한다.
        val lastTickWallClock = remember(elapsedSleepTimeMillis) {
            Clock.System.now().toEpochMilliseconds()
        }
        val nowMillis = remember { mutableLongStateOf(Clock.System.now().toEpochMilliseconds()) }
        LaunchedEffect(Unit) {
            while (true) {
                withFrameMillis { nowMillis.longValue = Clock.System.now().toEpochMilliseconds() }
            }
        }

        // 기상 시각을 바꾸면 분모가 순간적으로 변해 바늘이 다른 자리로 튄다. 분자(경과)는
        // 매끄럽게 흐르게 두고 분모만 따로 애니메이션해야 둘이 서로를 방해하지 않는다.
        // 첫 실제 값은 애니메이션 없이 바로 넣는다(기본 8시간에서 실제 길이로 움직이며 링이 튀지 않게).
        // 그 뒤 알람 시각을 바꿀 때만 부드럽게 옮긴다.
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
                    animationSpec = spring(stiffness = Spring.StiffnessLow)
                )
            }
        }
        if (alarmState.isAlarmEnabled && isTimeLoaded && durationInitialized) {
            Canvas(
                modifier = Modifier.fillMaxSize()
            ) {
                val smoothElapsed =
                    (elapsedSleepTimeMillis +
                        (nowMillis.longValue - lastTickWallClock).coerceIn(0L, MAX_ELAPSED_INTERPOLATION_MILLIS)
                    ).coerceAtLeast(0L)
                val duration = animatedDuration.value
                val progress = if (duration > 0f) {
                    (smoothElapsed.toFloat() / duration).coerceIn(0f, 1f)
                } else {
                    0f
                }
                drawArc(
                    color = trackColor,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(8.dp.toPx()),
                )
                // sweepGradient 는 3시 방향에서 시작한다. 캔버스를 -90° 돌려 그라데이션 시작점을 12시(호의 시작)에 맞춘다.
                rotate(-90f) {
                    drawArc(
                        brush = gradientBrush,
                        startAngle = 0f,
                        sweepAngle = progress * 360f,
                        useCenter = false,
                        style = Stroke(8.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }
        }
        if (alarmState.isAlarmEnabled && isTimeLoaded && isAlarmTimePickerShow.value) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PickerStateIcon(
                        painter = painterResource(Res.drawable.ic_alarm),
                        contentDescription = stringResource(Res.string.tracking_wake_time_setting_description),
                        activeColor = secondary,
                        isEnabled = alarmState.isAlarmEnabled,
                    )
                    CommonTimeSection(
                        pickerKey = "alarm-display-${alarmState.alarmHour}-${alarmState.alarmMinute}",
                        selectedHour = alarmState.alarmHour,
                        selectedMinute = alarmState.alarmMinute,
                        isEnabled = alarmState.isAlarmEnabled,
                        shadowColor = secondary,
                        digitColor = SleepTheme.textPrimary,
                        scrollEnabled = false,
                        showNeighbors = false,
                        onChangeHour = {},
                        onChangeMinute = { _, _ -> },
                    )
                }
                AlarmPillButton(
                    text = stringResource(Res.string.tracking_change_alarm_time),
                    color = primary,
                    textColor = SleepTheme.textPrimary,
                    onClick = onChangeAlarmTimeClick,
                )
            }
        } else {
            MeasuringIndicator(currentStage = currentStage)
        }
    }
}

/** 경과 시간 틱 사이를 벽시계로 메우는 최대 폭. */
private const val MAX_ELAPSED_INTERPOLATION_MILLIS = 30_000L

/** 수면 단계 코드를 사용자가 읽는 말로. 모델의 N1/N2/N3 는 그대로 보여줄 이름이 아니다. */
@Composable
private fun PredictionStageType.toDisplayLabel(): String = when (this) {
    PredictionStageType.AWAKE -> stringResource(Res.string.tracking_stage_awake)
    PredictionStageType.N1 -> stringResource(Res.string.tracking_stage_light)
    PredictionStageType.N2 -> stringResource(Res.string.tracking_stage_n2)
    PredictionStageType.N3 -> stringResource(Res.string.tracking_stage_deep)
    PredictionStageType.REM -> stringResource(Res.string.tracking_stage_rem)
}

/**
 * 측정이 살아 있음을 보여주는 링 중앙 표시.
 *
 * 숨 쉬듯 느리게 밝아졌다 어두워지는 점 하나와 현재 수면 단계. 1초마다 바뀌는 숫자를 더 넣으면
 * 어두운 방에서 눈에 거슬리므로 움직임은 최소로 둔다.
 */
@Composable
private fun MeasuringIndicator(currentStage: PredictionStageType) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = currentStage.toDisplayLabel(),
            style = MaterialTheme.typography.body,
            color = SleepTheme.textPrimary
        )
    }
}

/**
 * 숨 쉬듯 느리게 밝아졌다 어두워지며 살짝 커졌다 작아지는 점.
 *
 * 측정이 살아 있다는 신호다. 1초마다 바뀌는 숫자를 하나 더 넣으면 어두운 방에서 눈에
 * 거슬리므로 움직임은 최소로 둔다. 예전에는 alpha 만 움직였다.
 */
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
            // 0.4~1.0 을 그대로 크기에 쓰면 점이 사라졌다 나타나는 것처럼 보인다.
            // 0.8~1.0 범위로 좁혀 숨쉬는 느낌에 가깝게 한다.
            .scale(0.8f + breath * 0.2f)
            .alpha(breath)
            .background(primary, CircleShape)
    )
}

/** 측정 중 알람 시각 바텀시트의 용도: 꺼진 알람 켜기, 켜진 알람 시각 바꾸기. */
private enum class AlarmSheetMode { Enable, Change }

/** 시·분을 "오전 7:30" 형식으로. */
private fun amPmLabel(hour: Int, minute: Int): String =
    LocalDateTime(2000, 1, 1, hour, minute).toAmPmTimeString()

