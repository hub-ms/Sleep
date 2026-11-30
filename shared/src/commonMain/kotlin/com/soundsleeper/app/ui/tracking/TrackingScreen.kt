@file:OptIn(ExperimentalMaterial3Api::class)

package com.soundsleeper.app.ui.tracking

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Color
import com.soundsleeper.app.domain.brainwave.AdaptiveBrainwaveSelector
import com.soundsleeper.app.resources.ic_lock
import com.soundsleeper.app.resources.tracking_brainwave_band_alpha
import com.soundsleeper.app.resources.tracking_brainwave_band_theta
import com.soundsleeper.app.resources.tracking_brainwave_band_delta
import com.soundsleeper.app.resources.tracking_brainwave_locked
import com.soundsleeper.app.resources.tracking_brainwave_off
import com.soundsleeper.app.resources.tracking_brainwave_on
import com.soundsleeper.app.resources.tracking_brainwave_on_band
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
import com.soundsleeper.app.enum_.PredictionStageType
import com.soundsleeper.app.ui.alarm.PickerStateIcon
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.annotation.InternalVoyagerApi
import cafe.adriel.voyager.navigator.internal.BackHandler
import com.soundsleeper.app.domain.model.SleepMusic
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.*
import com.soundsleeper.app.ui.alarm.AlarmContract
import com.soundsleeper.app.ui.alarm.CommonTimeSection
import com.soundsleeper.app.ui.component.CurrentMusicCard
import com.soundsleeper.app.ui.component.CustomDialog
import com.soundsleeper.app.ui.component.DialogAction
import com.soundsleeper.app.ui.component.MockDataBanner
import com.soundsleeper.app.ui.home.MusicBrowserSection
import com.soundsleeper.app.ui.music.MusicContract
import com.soundsleeper.app.ui.theme.IconSize
import com.soundsleeper.app.ui.theme.SleepTheme
import com.soundsleeper.app.ui.theme.SleepTheme.primary
import com.soundsleeper.app.ui.theme.SleepTheme.secondary
import com.soundsleeper.app.ui.theme.bodyText
import com.soundsleeper.app.ui.theme.caption
import com.soundsleeper.app.ui.theme.sectionTitle
import com.soundsleeper.app.util.DateTimeUtil.formatElapsedTimeFromMillis
import com.soundsleeper.app.util.DateTimeUtil.toAmPmTimeString
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import com.soundsleeper.app.ui.theme.SleepTheme.onBackground
import com.soundsleeper.app.ui.theme.bodyHighlight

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
    onMusicSelected: (SleepMusic?) -> Unit,
    onWaveOverlayToggled: (SleepMusic) -> Unit,
    onSendMusicIntent: (MusicContract.Intent) -> Unit = {},
    onToggleFavorite: (SleepMusic) -> Unit,
    // 예전에는 측정 화면이 이 두 값을 받지 않아서, 음악 목록이 사용자의 구독 상태를 모르고
    // 유료곡을 전부 잠긴 것으로 그렸다.
    isUserPremium: Boolean = false,
    onLockedTrackClicked: () -> Unit = {},
    onChangeAlarmHour: (Int) -> Unit,
    onChangeAlarmMinute: (Int, Int) -> Unit,
) {
    val isAlarmTimePickerShow = remember { mutableStateOf(false) }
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
                    onWaveOverlayToggled = onWaveOverlayToggled,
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
                            text = stringResource(Res.string.tracking_measuring_label),
                            style = MaterialTheme.typography.caption,
                            color = SleepTheme.textSecondary,
                        )
                    }
                    Text(
                        text = formatElapsedTimeFromMillis(elapsedSleepTimeMillis),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = onBackground
                    )
                    // 오른쪽 수면 단계 텍스트는 제거됐지만, 왼쪽 weight(1f)와 균형을 맞춰
                    // 시간 텍스트를 계속 가운데에 두기 위해 빈 weight(1f) 공간은 남긴다.
                    Spacer(modifier = Modifier.weight(1f))
                }
                if (musicState.selectedMusic != null) {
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
                            isUserPremium = isUserPremium,
                            onSendIntent = onSendMusicIntent,
                        )
                        // 직접 고른 뇌파 트랙이 겹쳐 재생 중이면 맞춤 뇌파음은 쉬므로 칩도 숨긴다.
                        if (musicState.isAdaptiveBrainwaveAvailable && musicState.selectedWaveMusic == null) {
                            AdaptiveBrainwaveChip(
                                isUserPremium = isUserPremium,
                                isEnabled = musicState.isAdaptiveBrainwaveEnabled,
                                band = musicState.adaptiveBrainwaveBand,
                                onClick = {
                                    if (isUserPremium) onSendMusicIntent(MusicContract.Intent.ToggleAdaptiveBrainwave)
                                    else onLockedTrackClicked()
                                },
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        modifier = Modifier.size(IconSize.Default),
                        painter = painterResource(Res.drawable.ic_alarm),
                        tint = onBackground.copy(0.4f),
                        contentDescription = stringResource(Res.string.tracking_alarm_icon_description)
                    )
                    Text(
                        text = if (alarmState.isAlarmEnabled) {
                            stringResource(Res.string.tracking_wake_alarm_label, trackingState.trackingEndTime.toAmPmTimeString())
                        } else {
                            stringResource(Res.string.tracking_alarm_off_label)
                        },
                        style = MaterialTheme.typography.bodyHighlight,
                        color = onBackground.copy(0.4f),
                    )
                    // 🎨 UI/UX 개편: 알람이 꺼져 있으면 편집할 시간이 없으므로 수정 버튼도 숨긴다.
                    if (alarmState.isAlarmEnabled) {
                        IconButton(
                            modifier = Modifier.size(24.dp),
                            onClick = {
                                isAlarmTimePickerShow.value = !isAlarmTimePickerShow.value
                            }
                        ) {
                            Icon(
                                modifier = Modifier.size(IconSize.Default),
                                painter = painterResource(Res.drawable.ic_edit),
                                tint = onBackground.copy(0.4f),
                                contentDescription = stringResource(Res.string.tracking_change_alarm_time)
                            )
                        }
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
                    currentStage = trackingState.currentSleepStageType,
                    isAlarmTimePickerShow = isAlarmTimePickerShow,
                    onChangeAlarmHour = onChangeAlarmHour,
                    onChangeAlarmMinute = onChangeAlarmMinute,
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
                    val onBackgroundColor = onBackground
                    val dragProgress = if (offsetYAnim.value < 0f) (-offsetYAnim.value / 400f).coerceIn(0f, 1f) else 0f
                    // 예전에는 IconButton(onClick = {}) 이라 눌러도 아무 일이 없었다. 누를 수
                    // 있어 보이는 모양이 반응하지 않으면 제스처를 못 찾은 사용자가 더 헤맨다.
                    Icon(
                        modifier = Modifier.size(IconSize.Default),
                        painter = painterResource(Res.drawable.ic_caret_up),
                        tint = onBackground.copy(0.4f),
                        contentDescription = null
                    )
                    Text(
                        text = if (dragProgress == 0f) stringResource(Res.string.tracking_swipe_up_hint)
                            else stringResource(Res.string.tracking_swipe_up_all_the_way),
                        style = MaterialTheme.typography.bodyText,
                        color = onBackground
                    )

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                    ) {
                        drawRoundRect(
                            color = onBackgroundColor.copy(0.4f),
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
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_music_note),
                        contentDescription = stringResource(Res.string.tracking_music_fab_description),
                        modifier = Modifier.size(IconSize.Default)
                    )
                }
            }
        }
    }

    // 도움말 바텀시트를 제거했다.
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
                isDestructive = elapsedMinutes < 30,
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
    onMusicSelected: (SleepMusic?) -> Unit,
    onWaveOverlayToggled: (SleepMusic) -> Unit,
    onChangePage: (Int) -> Unit,
    onToggleFavorite: (SleepMusic) -> Unit,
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(onClick = { onChangePage(0) }) {
                Icon(
                    modifier = Modifier.size(IconSize.Default),
                    painter = painterResource(Res.drawable.ic_caret_left),
                    tint = onBackground,
                    contentDescription = stringResource(Res.string.common_back)
                )
            }
            Text(
                text = stringResource(Res.string.tracking_music_page_title),
                style = MaterialTheme.typography.sectionTitle,
                color = onBackground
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
            onWaveOverlayToggled = onWaveOverlayToggled,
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
    isAlarmTimePickerShow: MutableState<Boolean>,
    onChangeAlarmHour: (Int) -> Unit,
    onChangeAlarmMinute: (Int, Int) -> Unit,
) {
    val gradientBrush = Brush.sweepGradient(
        0.0f to primary,
        0.5f to secondary,
        1.0f to primary
    )
    val onBackgroundColor = onBackground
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
        val animatedDuration = remember { Animatable(sleepDurationMillis.toFloat()) }
        LaunchedEffect(sleepDurationMillis) {
            animatedDuration.animateTo(
                targetValue = sleepDurationMillis.toFloat(),
                animationSpec = spring(stiffness = Spring.StiffnessLow)
            )
        }
        if(alarmState.isAlarmEnabled) {
            Canvas(
                modifier = Modifier.fillMaxSize()
            ) {
                val smoothElapsed =
                    (elapsedSleepTimeMillis + (nowMillis.longValue - lastTickWallClock)).coerceAtLeast(0L)
                val duration = animatedDuration.value
                val progress = if (duration > 0f) {
                    (smoothElapsed.toFloat() / duration).coerceIn(0f, 1f)
                } else {
                    0f
                }
                drawArc(
                    color = onBackgroundColor.copy(0.4f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(8.dp.toPx()),
                )
                drawArc(
                    brush = gradientBrush,
                    startAngle = -90f,
                    sweepAngle = progress * 360f,
                    useCenter = false,
                    style = Stroke(8.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }
        if (isAlarmTimePickerShow.value) {
            // 피커 왼쪽에 알람 아이콘을 둔다. 수면 설정 화면도 같은 자리에 같은 아이콘을
            // 쓰고 있어, 두 화면에서 이 피커가 무엇을 고르는 것인지 같은 방식으로 읽힌다.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                PickerStateIcon(
                    painter = painterResource(Res.drawable.ic_alarm),
                    contentDescription = stringResource(Res.string.tracking_wake_time_setting_description),
                    activeColor = primary,
                    isEnabled = alarmState.isAlarmEnabled,
                )
                CommonTimeSection(
                    pickerKey = "alarm",
                    selectedHour = alarmState.alarmHour,
                    selectedMinute = alarmState.alarmMinute,
                    isEnabled = alarmState.isAlarmEnabled,
                    shadowColor = primary,
                    onChangeHour = onChangeAlarmHour,
                    onChangeMinute = onChangeAlarmMinute,
                )
            }
        } else {
            // 피커를 닫으면 링 안이 통째로 비어 있었다. 측정이 돌고 있다는 신호가 화면에
            // 하나도 없어서, 밤중에 깬 사용자가 제대로 재고 있는지 알 수 없었다.
            // 수집은 이미 하고 있지만 한 번도 그리지 않던 수면 단계를 여기에 보여준다.
            MeasuringIndicator(currentStage = currentStage)
        }
    }
}

/** 수면 단계 코드를 사용자가 읽는 말로. 모델의 N1/N2/N3 는 그대로 보여줄 이름이 아니다. */
@Composable
private fun PredictionStageType.toDisplayLabel(): String = when (this) {
    PredictionStageType.AWAKE -> stringResource(Res.string.tracking_stage_awake)
    PredictionStageType.N1 -> stringResource(Res.string.tracking_stage_n1)
    PredictionStageType.N2 -> stringResource(Res.string.tracking_stage_n2)
    PredictionStageType.N3 -> stringResource(Res.string.tracking_stage_n3)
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
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
            color = onBackground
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

/**
 * 측정 화면 음악 카드 아래의 "맞춤 뇌파음" 칩. 프리미엄이면 켜고 끌 수 있고, 켜져 있으면 지금 합성 중인
 * 대역(알파·세타·델타)을 함께 보여 준다. 무료 사용자에게는 자물쇠와 함께 보이고 누르면 페이월로 간다.
 */
@Composable
private fun AdaptiveBrainwaveChip(
    isUserPremium: Boolean,
    isEnabled: Boolean,
    band: AdaptiveBrainwaveSelector.Band?,
    onClick: () -> Unit,
) {
    val active = isUserPremium && isEnabled
    val bandLabel = band?.let {
        stringResource(
            when (it) {
                AdaptiveBrainwaveSelector.Band.ALPHA -> Res.string.tracking_brainwave_band_alpha
                AdaptiveBrainwaveSelector.Band.THETA -> Res.string.tracking_brainwave_band_theta
                AdaptiveBrainwaveSelector.Band.DELTA -> Res.string.tracking_brainwave_band_delta
            }
        )
    }
    val text = when {
        !isUserPremium -> stringResource(Res.string.tracking_brainwave_locked)
        !isEnabled -> stringResource(Res.string.tracking_brainwave_off)
        bandLabel != null -> stringResource(Res.string.tracking_brainwave_on_band, bandLabel)
        else -> stringResource(Res.string.tracking_brainwave_on)
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (active) SleepTheme.primary.copy(alpha = 0.18f) else Color.Transparent,
        border = BorderStroke(1.dp, if (active) SleepTheme.primary else onBackground.copy(alpha = 0.25f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (!isUserPremium) {
                Icon(
                    painter = painterResource(Res.drawable.ic_lock),
                    contentDescription = null,
                    tint = onBackground.copy(alpha = 0.6f),
                    modifier = Modifier.size(12.dp),
                )
            } else {
                BreathingDot()
            }
            Text(
                text = text,
                style = MaterialTheme.typography.caption,
                color = if (active) onBackground else onBackground.copy(alpha = 0.6f),
            )
        }
    }
}
