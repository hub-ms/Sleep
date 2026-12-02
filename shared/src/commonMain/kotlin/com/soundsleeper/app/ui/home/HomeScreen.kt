package com.soundsleeper.app.ui.home

import com.soundsleeper.app.domain.insight.SleepDebtCalculator
import kotlinx.datetime.LocalTime
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.soundsleeper.app.domain.model.SleepMusic
import com.soundsleeper.app.enum_.MusicCategory
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.button_sleep_start_with_music
import com.soundsleeper.app.resources.button_sleep_start_without_music
import com.soundsleeper.app.resources.home_music_toggle_title
import com.soundsleeper.app.resources.music_timer_select_first
import com.soundsleeper.app.ui.component.ToggleSettingItem
import com.soundsleeper.app.ui.component.SleepSnackbarHost
import com.soundsleeper.app.ui.component.showInfo
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.soundsleeper.app.resources.common_cancel
import com.soundsleeper.app.resources.home_recommended_music_title
import com.soundsleeper.app.resources.home_recommended_music_title_named
import com.soundsleeper.app.resources.ic_alarm
import com.soundsleeper.app.resources.ic_bookmark_filled
import com.soundsleeper.app.resources.ic_bookmark_outlined
import com.soundsleeper.app.resources.ic_lock
import com.soundsleeper.app.resources.ic_music_note
import com.soundsleeper.app.resources.ic_profile
import com.soundsleeper.app.resources.ic_report
import com.soundsleeper.app.resources.ic_sleep
import com.soundsleeper.app.resources.music_category_empty
import com.soundsleeper.app.resources.music_empty_card_description
import com.soundsleeper.app.resources.music_empty_card_title
import com.soundsleeper.app.resources.music_favorite_add
import com.soundsleeper.app.resources.music_favorite_remove
import com.soundsleeper.app.resources.music_favorites_empty
import com.soundsleeper.app.resources.music_premium_lock_description
import com.soundsleeper.app.resources.music_timer_settings
import com.soundsleeper.app.resources.short_sleep_dialog_confirm
import com.soundsleeper.app.resources.short_sleep_dialog_message
import com.soundsleeper.app.resources.short_sleep_dialog_title
import com.soundsleeper.app.resources.tab_home
import com.soundsleeper.app.resources.tab_music
import com.soundsleeper.app.resources.tab_mypage
import com.soundsleeper.app.resources.tab_report
import com.soundsleeper.app.ui.alarm.AlarmContract
import com.soundsleeper.app.ui.alarm.AlarmStatusCard
import com.soundsleeper.app.ui.alarm.SleepSettingBadge
import com.soundsleeper.app.ui.component.CARD_HEIGHT
import com.soundsleeper.app.ui.component.CurrentMusicCard
import com.soundsleeper.app.ui.component.CustomDialog
import com.soundsleeper.app.ui.component.DialogAction
import com.soundsleeper.app.ui.component.MusicTimerSheetContent
import com.soundsleeper.app.ui.component.SelectableTabGroup
import com.soundsleeper.app.ui.component.SleepBottomSheet
import com.soundsleeper.app.ui.music.MusicContract
import com.soundsleeper.app.ui.theme.IconSize
import com.soundsleeper.app.ui.theme.SleepTheme
import com.soundsleeper.app.ui.theme.SleepTheme.onBackground
import com.soundsleeper.app.ui.theme.SleepTheme.onPrimary
import com.soundsleeper.app.ui.theme.SleepTheme.primary
import com.soundsleeper.app.ui.theme.SleepTheme.surface
import com.soundsleeper.app.ui.theme.SleepTheme.textSecondary
import com.soundsleeper.app.ui.theme.bodyHighlight
import com.soundsleeper.app.ui.theme.bodyText
import com.soundsleeper.app.ui.theme.caption
import com.soundsleeper.app.ui.theme.sectionTitle
import com.soundsleeper.app.util.ResourceMapper
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** 하단 탭 하나(탭 키, 아이콘, 라벨). */
data class TabItem(
    val key: HomeTab,
    val title: String,
    val icon: Painter
)

/** 환경 지표의 상태 표시(라벨과 색). */
data class EnvironmentStatus(
    val primaryColor: Color,
)

/** 홈 탭: 알람 요약, 오늘의 추천 곡, 음악 고르기, 수면 시작 버튼. */
@Composable
@ExperimentalMaterial3Api
@ExperimentalTime
fun HomeContent(
    alarmState: AlarmContract.State,
    musicState: MusicContract.State,
    isUserPremium: Boolean = false,
    isGuest: Boolean = true,
    recommendedMusic: List<SleepMusic> = emptyList(),
    elapsedSleepMusicSeconds: Int = 0,
    onStartTracking: (String?) -> Unit,
    onMusicSelected: (SleepMusic?) -> Unit,
    onToggleFavorite: (SleepMusic) -> Unit,
    onNavigateToSleepSetting: () -> Unit,
    onLockedTrackClicked: () -> Unit = {},
    onTogglePlaying: () -> Unit = {},
    onSendMusicIntent: (MusicContract.Intent) -> Unit = {},
    sleepDebt: SleepDebtCalculator.Debt? = null,
    onSetBedtimeReminder: (LocalTime) -> Unit = {},
    /** 로그인한 사용자 닉네임. 있으면 "○○님을 위한 추천 음악"으로 부른다. */
    nickname: String? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 🐛 버그 수정: "오늘의 미션" 카드를 추가하면서 상단 콘텐츠(알람 카드+추천 음원+미션)
        // 높이가 화면을 넘길 수 있게 됐다. 예전에는 Spacer(weight(1f)) 하나로 남는 공간만
        // 메웠는데, 그건 "내용이 항상 화면보다 짧다"는 전제에서만 맞는 방법이라 미션 카드가
        // 추가되자 "수면 시작" 버튼이 화면 밖으로 밀려났다. 위쪽만 스크롤되게 하고, 현재
        // 음악 카드·시작 버튼은 항상 화면 아래에 고정해 둔다.
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AlarmStatusCard(alarmState = alarmState)
            // 수면 설정으로 가는 버튼은 알람 카드 바로 아래, 카드 오른쪽 끝에 맞춘다.
            SleepSettingBadge(
                onClick = onNavigateToSleepSetting,
                modifier = Modifier.align(Alignment.End).padding(horizontal = 8.dp),
            )
            // 수면 빚 + 취침 코칭 — 측정 기록이 있을 때만. 알람 시각 기준으로 오늘 누울 시각을 권한다.
            if (sleepDebt != null) {
                SleepDebtCard(
                    debt = sleepDebt,
                    wakeTime = LocalTime(alarmState.alarmHour, alarmState.alarmMinute),
                    reminderTime = if (alarmState.isReminderEnabled) {
                        LocalTime(alarmState.reminderHour, alarmState.reminderMinute)
                    } else null,
                    onSetReminder = onSetBedtimeReminder,
                )
            }
            // "오늘의 추천" — AI 수면조언 판정(MusicRecommendationRules)에서 나온 추천이라 다른
            // 사용자 평점이 아니라 본인의 실측 데이터 기반이다. 좋은 밤에는 지금 습관을 가볍게
            // 다져주는 트랙을 추천하고, 측정 기록이 없을 때만 섹션 자체를 숨긴다.
            if (recommendedMusic.isNotEmpty()) {
                RecommendedMusicSection(
                    nickname = nickname?.takeIf { !isGuest && it.isNotBlank() },
                    recommendedMusic = recommendedMusic,
                    selectedMusic = musicState.selectedMusic,
                    isUserPremium = isUserPremium,
                    onMusicSelected = onMusicSelected,
                    onToggleFavorite = onToggleFavorite,
                    onLockedTrackClicked = onLockedTrackClicked,
                )
            }
            // 측정 중 음악을 함께 틀지 — 알람 설정 화면과 같은 토글. 곡을 골랐을 때만 의미가 있다.
            if (musicState.selectedMusic != null) {
                ToggleSettingItem(
                    title = stringResource(Res.string.home_music_toggle_title),
                    checked = musicState.isMusicEnabled,
                    onCheckedChange = { onSendMusicIntent(MusicContract.Intent.SetMusicEnabled(it)) },
                )
            }
            // 현재 재생 카드 — 음악 탭에서 선택한 곡을 홈에서도 보여 준다. 고른 곡이 없거나 음악을 끈
            // 사용자에게는 그 자리에 잠들기 전 호흡 가이드를 보여 준다.
            if (musicState.selectedMusic == null || !musicState.isMusicEnabled) {
                BreathingGuideCard()
            } else {
                CurrentMusicCard(
                    musicState = musicState,
                    elapsedSleepMusicSeconds = elapsedSleepMusicSeconds,
                    onTogglePlaying = onTogglePlaying,
                    onToggleFavorite = onToggleFavorite,
                    onSendIntent = onSendMusicIntent,
                    compact = true,
                )
            }
        }
        SleepStartButton(
            musicState = musicState,
            alarmState = alarmState,
            onStartTracking = onStartTracking
        )
    }
}

/**
 * "오늘의 추천" — 최근 수면 판정(MusicRecommendationRules)에서 나온 추천 트랙을 가로로
 * 보여준다. [MusicCompactCard]의 썸네일은 기본적으로 150dp 고정이라 가로 스크롤 목록에
 * 그대로 쓰면 비율 폭(fillParentMaxWidth)과 맞지 않으므로, `imageModifier`로 정사각
 * 반응형 크기를 넘긴다.
 */
@Composable
private fun RecommendedMusicSection(
    nickname: String?,
    recommendedMusic: List<SleepMusic>,
    selectedMusic: SleepMusic?,
    isUserPremium: Boolean,
    onMusicSelected: (SleepMusic?) -> Unit,
    onToggleFavorite: (SleepMusic) -> Unit,
    onLockedTrackClicked: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = nickname?.let { stringResource(Res.string.home_recommended_music_title_named, it) }
                ?: stringResource(Res.string.home_recommended_music_title),
            style = MaterialTheme.typography.bodyHighlight,
            color = onBackground,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 4.dp),
        ) {
            // 🎨 UI/UX 개편: "좌우로 더 있다는 힌트" — 고정 150dp 카드는 화면 폭에 따라
            // 어쩌다 딱 맞게 나뉘면 마지막 카드가 끝까지 꽉 차 보여, 더 스크롤할 게 있는지
            // 알기 어려웠다. 카드 폭을 Row 폭의 비율(42%)로 잡아, 기기 크기와 무관하게
            // 항상 카드 2.x개가 보이도록 — 마지막 카드가 결정적으로 끝에서 잘려 보인다.
            items(recommendedMusic) { music ->
                Box(modifier = Modifier.fillParentMaxWidth(0.42f)) {
                    MusicCompactCard(
                        music = music,
                        isSelected = music == selectedMusic,
                        isUserPremium = isUserPremium,
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f).size(150.dp),
                        onMusicSelected = onMusicSelected,
                        onToggleFavorite = onToggleFavorite,
                        onLockedTrackClicked = onLockedTrackClicked,
                    )
                }
            }
        }
    }
}

/** 카테고리별 수면 음악 목록과 즐겨찾기. */
@Composable
fun MusicBrowserSection(
    modifier: Modifier = Modifier,
    musicState: MusicContract.State,
    isUserPremium: Boolean = false,
    gridState: LazyStaggeredGridState = rememberLazyStaggeredGridState(),
    onMusicSelected: (SleepMusic?) -> Unit,
    onToggleFavorite: (SleepMusic) -> Unit,
    onLockedTrackClicked: () -> Unit = {},
) {
    var selectedCategory by remember { mutableStateOf(MusicCategory.NATURE) }
    val categories = MUSIC_TAB_CATEGORIES

    Column(
        // 높이는 호출부가 정한다(홈은 weight, 측정 화면은 페이지 전체).
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().categorySwipe(categories.size) { direction ->
                val currentIndex = categories.indexOf(selectedCategory)
                val nextIndex = (currentIndex + direction + categories.size) % categories.size
                selectedCategory = categories[nextIndex]
            }
        ) {
            SelectableTabGroup(
                items = categories,
                selectedItem = selectedCategory,
                onSelectItem = { selectedCategory = it },
            ) {
                when (val res = it.resId) {
                    is StringResource -> stringResource(res)
                    is DrawableResource -> painterResource(res)
                    else -> res.toString()
                }
            }
        }

        val filteredMusicList = remember(musicState.musicList, selectedCategory) {
            musicState.musicList.inTab(selectedCategory)
        }

        // 빈 상태 안내 — 즐겨찾기가 비었거나 카탈로그가 빈 카테고리일 때.
        if (filteredMusicList.isEmpty()) {
            Box(
                // 고정 높이를 주면 카테고리를 옮길 때마다 목록 영역이 들썩인다.
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (selectedCategory == MusicCategory.FAVORITE) {
                        stringResource(Res.string.music_favorites_empty)
                    } else {
                        stringResource(Res.string.music_category_empty)
                    },
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall,
                    color = onBackground
                )
            }
        } else {
            LazyVerticalStaggeredGrid(
                state = gridState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                columns = StaggeredGridCells.Fixed(2),
                verticalItemSpacing = 16.dp,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(filteredMusicList) { music ->
                    MusicCompactCard(
                        music = music,
                        isSelected = music == musicState.selectedMusic,
                        isUserPremium = isUserPremium,
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                        onMusicSelected = onMusicSelected,
                        onToggleFavorite = onToggleFavorite,
                        onLockedTrackClicked = onLockedTrackClicked,
                    )
                }
            }
        }
    }
}

/**
 * 음악 탭 — 상단에 지금 재생 중인 곡 카드([CurrentMusicCard] 재사용), 그 아래 카테고리
 * 탭([SelectableTabGroup], [MusicBrowserSection]과 같은 패턴 재사용)을 눌러 고른 카테고리
 * 하나만 세로 목록으로 보여준다. 탭 하나를 통째로 쓰는 화면이지만, 카테고리를 전부 펼쳐
 * 쌓아 두면 스크롤이 너무 길어져 오히려 원하는 곡을 찾기 어려웠다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicListContent(
    modifier: Modifier = Modifier,
    musicState: MusicContract.State,
    elapsedSleepMusicSeconds: Int,
    isUserPremium: Boolean,
    onTogglePlaying: () -> Unit,
    onMusicSelected: (SleepMusic?) -> Unit,
    onToggleFavorite: (SleepMusic) -> Unit,
    onLockedTrackClicked: () -> Unit,
    onSendMusicIntent: (MusicContract.Intent) -> Unit = {},
) {
    var selectedCategory by remember { mutableStateOf(MusicCategory.NATURE) }
    var showTimerSheet by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val selectMusicFirstMessage = stringResource(Res.string.music_timer_select_first)
    val categories = MUSIC_TAB_CATEGORIES
    val filteredMusicList = remember(musicState.musicList, selectedCategory) {
        musicState.musicList.inTab(selectedCategory)
    }

    // 음악 탭에 들어왔는데 고른 곡이 없으면 기본 카테고리의 첫 곡을 골라 둔다(재생은 하지 않는다).
    val defaultMusic = remember(musicState.musicList, isUserPremium) {
        musicState.musicList.inTab(MusicCategory.NATURE).firstOrNull { !it.isPremium || isUserPremium }
    }
    // 고른 곡이 비면(첫 진입, 고른 곡이 목록에서 사라짐 등) 언제든 첫 곡으로 채운다.
    LaunchedEffect(defaultMusic, musicState.selectedMusic == null) {
        if (musicState.selectedMusic == null && defaultMusic != null) {
            onSendMusicIntent(MusicContract.Intent.SelectDefaultIfNone(defaultMusic))
        }
    }

    Box(modifier = modifier) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // 기본 선택이 반영되기 전 한 프레임에도 빈 카드가 보이지 않게 첫 곡을 미리 그린다.
        val cardState = if (musicState.selectedMusic == null && defaultMusic != null) {
            musicState.copy(selectedMusic = defaultMusic)
        } else {
            musicState
        }
        if (cardState.selectedMusic != null) {
            CurrentMusicCard(
                musicState = cardState,
                elapsedSleepMusicSeconds = elapsedSleepMusicSeconds,
                onTogglePlaying = onTogglePlaying,
                onToggleFavorite = onToggleFavorite,
                onSendIntent = onSendMusicIntent,
            )
        } else {
            // 선택 전/후 카드 높이를 CurrentMusicCard와 동일하게 맞춰, 음악을 고르는 순간
            // 아래 카테고리 칩/리스트가 밀리지 않도록 한다.
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(CARD_HEIGHT),
                shape = RoundedCornerShape(16.dp),
                color = surface,
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_music_note),
                        contentDescription = null,
                        tint = textSecondary,
                        modifier = Modifier.size(IconSize.Default),
                    )
                    Text(
                        text = stringResource(Res.string.music_empty_card_title),
                        style = MaterialTheme.typography.bodyHighlight,
                        color = onBackground,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    Text(
                        text = stringResource(Res.string.music_empty_card_description),
                        style = MaterialTheme.typography.caption,
                        color = textSecondary,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
        SelectableTabGroup(
            items = categories,
            selectedItem = selectedCategory,
            onSelectItem = { selectedCategory = it },
        ) {
            when (val res = it.resId) {
                is StringResource -> stringResource(res)
                is DrawableResource -> painterResource(res)
                else -> res.toString()
            }
        }

        if (filteredMusicList.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                // 선택 전 안내 카드(위 CurrentMusicCard 자리)와 같은 "아이콘+문구" 톤으로
                // 맞춘다 — 전에는 이 빈 목록만 글자 한 줄이라 스타일이 따로 놀았다.
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_music_note),
                        contentDescription = null,
                        tint = textSecondary,
                        modifier = Modifier.size(IconSize.Default),
                    )
                    Text(
                        text = if (selectedCategory == MusicCategory.FAVORITE) {
                            stringResource(Res.string.music_favorites_empty)
                        } else {
                            stringResource(Res.string.music_category_empty)
                        },
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyHighlight,
                        color = onBackground,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(filteredMusicList, key = { it.musicName }) { music ->
                    val isSelected = music.musicName == musicState.selectedMusic?.musicName
                    MusicListItem(
                        music = music,
                        isSelected = isSelected,
                        isUserPremium = isUserPremium,
                        onMusicSelected = onMusicSelected,
                        onToggleFavorite = onToggleFavorite,
                        onLockedTrackClicked = onLockedTrackClicked,
                        onOpenTimerSettings = {
                            // 재생 설정은 지금 고른 곡의 것이다. 고르지 않은 곡의 시계를 누르면 먼저 고르도록 안내한다.
                            if (isSelected) {
                                showTimerSheet = true
                            } else {
                                coroutineScope.launch { snackbarHostState.showInfo(selectMusicFirstMessage) }
                            }
                        },
                    )
                }
            }
        }
    }
        SleepSnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
        )
    }

    // 재생 설정 바텀시트 — MusicListItem에서 재생 설정 아이콘을 눌렀을 때 열립니다.
    if (showTimerSheet && musicState.selectedMusic != null) {
        SleepBottomSheet(onDismissRequest = { showTimerSheet = false }) {
            MusicTimerSheetContent(
                musicState = musicState,
                onSendIntent = onSendMusicIntent,
            )
        }
    }
}

/** [MusicListContent]의 한 트랙 행 — 작은 정사각 썸네일 + 제목 + (잠김이면 자물쇠, 아니면 즐겨찾기) + 재생 설정. */
@Composable
private fun MusicListItem(
    music: SleepMusic,
    isSelected: Boolean,
    isUserPremium: Boolean,
    onMusicSelected: (SleepMusic?) -> Unit,
    onToggleFavorite: (SleepMusic) -> Unit,
    onLockedTrackClicked: () -> Unit,
    onOpenTimerSettings: () -> Unit = {},
) {
    val isLocked = music.isPremium && !isUserPremium
    val title = stringResource(ResourceMapper.getMusicTitleRes(music.musicName))

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isSelected) primary.copy(alpha = 0.12f) else Color.Transparent)
            .clickable {
                // 음악은 늘 하나가 골라져 있다(선택 해제 없음). 이미 고른 곡을 다시 누르면 그대로 둔다.
                if (isLocked) onLockedTrackClicked()
                else if (!isSelected) onMusicSelected(music)
            }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(12.dp))
        ) {
            Image(
                painter = painterResource(ResourceMapper.getMusicImageRes(music.imageName)),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (isLocked) Modifier.blur(8.dp) else Modifier)
            )
            if (isLocked) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.4f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_lock),
                        contentDescription = stringResource(Res.string.music_premium_lock_description),
                        tint = onBackground,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyText,
                color = onBackground,
                modifier = if (isSelected) Modifier.basicMarquee() else Modifier,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!isLocked) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // 재생 설정(타이머)은 고른 곡에만 적용된다 — 고르지 않은 곡은 시계를 흐리게 보여 준다.
                IconButton(onClick = onOpenTimerSettings) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_alarm),
                        contentDescription = stringResource(Res.string.music_timer_settings),
                        tint = if (isSelected) primary else primary.copy(alpha = 0.35f),
                        modifier = Modifier.size(IconSize.Default)
                    )
                }
                IconButton(onClick = { onToggleFavorite(music) }) {
                    Icon(
                        painter = if (music.isFavorite) painterResource(Res.drawable.ic_bookmark_filled)
                        else painterResource(Res.drawable.ic_bookmark_outlined),
                        contentDescription = if (music.isFavorite) stringResource(Res.string.music_favorite_remove)
                        else stringResource(Res.string.music_favorite_add),
                        tint = primary,
                        modifier = Modifier.size(IconSize.Default)
                    )
                }
            }
        }
    }
}

/** 음악 탭·측정 화면 음악 페이지의 카테고리. 뇌파는 프리미엄 측정 중 자동으로 겹치므로 탭으로 두지 않는다. */
private val MUSIC_TAB_CATEGORIES = listOf(
    MusicCategory.FAVORITE,
    MusicCategory.NATURE,
    MusicCategory.DAILY,
    MusicCategory.AMBIENT,
)

/** [category] 탭에 보일 곡. 즐겨찾기 탭에서도 뇌파 프리셋은 뺀다. */
private fun List<SleepMusic>.inTab(category: MusicCategory): List<SleepMusic> =
    if (category == MusicCategory.FAVORITE) filter { it.isFavorite && it.category != MusicCategory.WAVE }
    else filter { it.category == category }

/**
 * 카테고리 칩 영역을 좌우로 끌면 카테고리가 순환한다(마지막에서 다음으로 넘기면 처음으로).
 *
 * 리포트 화면의 달력 좌우 스와이프(`calendarMonthSwipe`)와 같은 임계값(40dp)·래치 구조 —
 * 한 번의 드래그로 두 칸을 건너뛰지 않는다. [direction]은 +1(다음 카테고리)/-1(이전 카테고리).
 */
@Composable
private fun Modifier.categorySwipe(
    categoryCount: Int,
    onSwipe: (direction: Int) -> Unit,
): Modifier {
    val thresholdPx = with(LocalDensity.current) { 40.dp.toPx() }
    var accumulated by remember { mutableFloatStateOf(0f) }
    var handled by remember { mutableStateOf(false) }

    return this.pointerInput(categoryCount) {
        detectHorizontalDragGestures(
            onDragStart = {
                accumulated = 0f
                handled = false
            },
            onDragEnd = { accumulated = 0f },
            onDragCancel = { accumulated = 0f },
            onHorizontalDrag = { change, dragAmount ->
                change.consume()
                accumulated += dragAmount
                if (!handled) {
                    if (accumulated <= -thresholdPx) {
                        handled = true
                        onSwipe(1)
                    } else if (accumulated >= thresholdPx) {
                        handled = true
                        onSwipe(-1)
                    }
                }
            }
        )
    }
}

/** 음악 목록의 작은 카드 하나(잠금·즐겨찾기 표시 포함). */
@Composable
fun MusicCompactCard(
    modifier: Modifier = Modifier,
    music: SleepMusic,
    isSelected: Boolean,
    isUserPremium: Boolean = false,
    onMusicSelected: (SleepMusic?) -> Unit,
    onToggleFavorite: (SleepMusic) -> Unit = {},
    onLockedTrackClicked: () -> Unit = {},
) {
    val isLocked = music.isPremium && !isUserPremium
    // DB 의 title 컬럼을 쓰지 않는다. 카탈로그 시드가 INSERT OR IGNORE 라 한 번 들어간 제목은
    // 영영 그대로이고(= strings.xml 을 고쳐도 기존 기기에는 반영되지 않는다), 그 값이 시드
    // 당시의 로케일로 굳어 있어 앱 언어를 바꿔도 음악 제목만 번역되지 않았다.
    val title = stringResource(ResourceMapper.getMusicTitleRes(music.musicName))

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                // 음악은 늘 하나가 골라져 있다(선택 해제 없음). 이미 고른 곡을 다시 누르면 그대로 둔다.
                if (isLocked) onLockedTrackClicked()
                else if (!isSelected) onMusicSelected(music)
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(ResourceMapper.getMusicImageRes(music.imageName)),
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = modifier
                    .clip(RoundedCornerShape(16.dp))
                    .then(if (isLocked) Modifier.blur(8.dp) else Modifier)
            )
            if (isLocked) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(Color.Black.copy(alpha = 0.45f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_lock),
                        contentDescription = stringResource(Res.string.music_premium_lock_description),
                        tint = onBackground,
                        modifier = Modifier.size(IconSize.Default)
                    )
                }
            }
            if (!isLocked) {
                Box(
                    modifier = Modifier
                        .padding(8.dp)
                        .size(IconSize.Default)
                        .align(Alignment.TopEnd)
                        .clickable {
                            onToggleFavorite(music)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (music.isFavorite) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_bookmark_filled),
                            contentDescription = null,
                            tint = primary,
                            modifier = Modifier.size(IconSize.Default).blur(4.dp)
                        )
                    }
                    Icon(
                        painter = if (music.isFavorite) painterResource(Res.drawable.ic_bookmark_filled) else painterResource(
                            Res.drawable.ic_bookmark_outlined
                        ),
                        contentDescription = if (music.isFavorite) stringResource(Res.string.music_favorite_remove) else stringResource(
                            Res.string.music_favorite_add
                        ),
                        tint = primary,
                        modifier = Modifier.size(IconSize.Default)
                    )
                }
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = onBackground,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * 홈 화면의 "수면 시작" 버튼. 전체 수면 측정 사이클의 진입점이다.
 * 눌리면 알람까지 남은 시간을 계산해 너무 짧은 수면(30분 미만)이면 확인 다이얼로그를 먼저 띄우고,
 * 그렇지 않으면 바로 [onStartTracking]을 호출해 측정 화면으로 넘어가는 트래킹 시작 흐름을 건다.
 */
@Composable
fun SleepStartButton(
    musicState: MusicContract.State,
    alarmState: AlarmContract.State,
    onStartTracking: (String?) -> Unit
) {
    var showShortSleepDialog by remember { mutableStateOf(false) }

    Button(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp),
        shape = RoundedCornerShape(50.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = primary,
            contentColor = onPrimary
        ),
        onClick = {
            // 알람이 켜져 있다면 지금 자면 몇 분 뒤 깨는지 미리 계산해 너무 짧은 수면을 경고한다.
            val expectedMinutes = expectedSleepMinutesUntilAlarm(alarmState)
            if (expectedMinutes != null && expectedMinutes < 30) {
                showShortSleepDialog = true
            } else {
                // 선택된 음악 이름과 함께 트래킹 시작을 요청한다 (실제 시작 로직은 AppScreens.beginTracking).
                onStartTracking(musicState.trackingMusicName())
            }
        },
    ) {
        Text(
            text = stringResource(
                if (musicState.trackingMusicName() != null) Res.string.button_sleep_start_with_music
                else Res.string.button_sleep_start_without_music
            ),
            style = MaterialTheme.typography.sectionTitle,
            textAlign = TextAlign.Center,
        )
    }

    // 측정 화면의 종료 확인 다이얼로그와 같은 공용 컴포넌트를 쓴다. 예전에는 같은 모양을
    // 이 파일에 한 번 더 복사해 두고 있었다.
    if (showShortSleepDialog) {
        CustomDialog(
            onDismissRequest = { showShortSleepDialog = false },
            title = stringResource(Res.string.short_sleep_dialog_title),
            message = stringResource(Res.string.short_sleep_dialog_message),
            confirm = DialogAction(
                text = stringResource(Res.string.short_sleep_dialog_confirm),
                onClick = {
                    showShortSleepDialog = false
                    onStartTracking(musicState.trackingMusicName())
                },
            ),
            dismiss = DialogAction(
                text = stringResource(Res.string.common_cancel),
                onClick = { showShortSleepDialog = false },
            ),
        )
    }
}

/** 측정과 함께 틀 곡 이름. 음악 토글을 껐거나 고른 곡이 없으면 null(음악 없이 측정). */
private fun MusicContract.State.trackingMusicName(): String? =
    selectedMusic?.musicName?.takeIf { isMusicEnabled }

/**
 * 알람이 켜져 있을 때, 지금 시각부터 알람이 울리는 시각까지 남은 시간을(분 단위) 계산한다.
 * 알람이 꺼져 있으면 비교할 기준이 없으므로 null을 반환한다.
 */
private fun expectedSleepMinutesUntilAlarm(alarmState: AlarmContract.State): Long? {
    if (!alarmState.isAlarmEnabled) return null

    val tz = TimeZone.currentSystemDefault()
    val now = Clock.System.now()
    val today = now.toLocalDateTime(tz)

    // 알람 시:분을 오늘 날짜에 적용해 알람이 울릴 구체적인 시각을 만든다.
    val alarmDateTime = LocalDateTime(
        year = today.year,
        month = today.month,
        day = today.day,
        hour = alarmState.alarmHour,
        minute = alarmState.alarmMinute
    )
    var alarmInstant = alarmDateTime.toInstant(tz)
    // 계산된 알람 시각이 이미 지났다면(예: 밤 11시에 오전 7시 알람) 다음날로 하루 밀어준다.
    if (alarmInstant <= now) {
        alarmInstant = alarmInstant.plus(1L, DateTimeUnit.DAY, tz)
    }

    return (alarmInstant - now).inWholeMinutes
}

/** 하단 탭 바. */
@Composable
fun CustomBottomTabBar(
    homeState: HomeContract.State,
    onBottomTabSelected: (HomeTab) -> Unit,
    modifier: Modifier
) {
    val tabs = listOf(
        TabItem(
            HomeTab.HOME,
            stringResource(Res.string.tab_home),
            painterResource(Res.drawable.ic_sleep)
        ),
        TabItem(
            HomeTab.MUSIC,
            stringResource(Res.string.tab_music),
            painterResource(Res.drawable.ic_music_note)
        ),
        TabItem(
            HomeTab.REPORT,
            stringResource(Res.string.tab_report),
            painterResource(Res.drawable.ic_report)
        ),
        TabItem(
            HomeTab.MYPAGE,
            stringResource(Res.string.tab_mypage),
            painterResource(Res.drawable.ic_profile)
        )
    )
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            // 🎨 UI/UX 개편: "하단 탭 높이 늘리기" — 아이콘이 IconSize.Default(28dp)로 커진
            // 뒤 48dp 안에 아이콘+캡션이 비좁아져서 64dp로 올렸다.
            .height(64.dp)
            .background(primary.copy(0.4f)),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        tabs.forEach { tab ->
            val iconColor =
                if (homeState.selectedTab == tab.key) primary else onBackground.copy(0.4f)
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier.clickable { onBottomTabSelected(tab.key) }
                        .size(IconSize.Default),
                    contentAlignment = Alignment.Center
                ) {
                    if (homeState.selectedTab == tab.key) {
                        Icon(
                            painter = tab.icon,
                            contentDescription = null,
                            tint = iconColor,
                            modifier = Modifier.size(IconSize.Default).blur(4.dp)
                        )
                    }
                    Icon(
                        painter = tab.icon,
                        contentDescription = tab.title,
                        tint = iconColor,
                        modifier = Modifier.size(IconSize.Default)
                    )
                }
                Text(
                    text = tab.title,
                    style = MaterialTheme.typography.caption,
                    color = iconColor
                )
            }
        }
    }
}
