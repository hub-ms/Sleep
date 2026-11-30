package com.soundsleeper.app.ui.component

import com.soundsleeper.app.resources.ic_lock
import com.soundsleeper.app.resources.music_timer_auto_end
import com.soundsleeper.app.resources.music_timer_end_after
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.soundsleeper.app.domain.model.SleepMusic
import com.soundsleeper.app.enum_.MusicCategory
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.ic_alarm
import com.soundsleeper.app.resources.ic_bookmark_filled
import com.soundsleeper.app.resources.ic_bookmark_outlined
import com.soundsleeper.app.resources.ic_pause
import com.soundsleeper.app.resources.ic_play
import com.soundsleeper.app.resources.music_favorite_add
import com.soundsleeper.app.resources.music_favorite_remove
import com.soundsleeper.app.resources.music_pause
import com.soundsleeper.app.resources.music_play
import com.soundsleeper.app.resources.music_fadeout_label
import com.soundsleeper.app.resources.music_fadeout_off
import com.soundsleeper.app.resources.music_fadeout_seconds_format
import com.soundsleeper.app.resources.music_premium_setting_hint
import com.soundsleeper.app.resources.music_timer_auto_stop
import com.soundsleeper.app.resources.music_timer_label
import com.soundsleeper.app.resources.music_timer_minutes_format
import com.soundsleeper.app.resources.music_timer_settings
import com.soundsleeper.app.resources.music_timer_sheet_title
import com.soundsleeper.app.ui.music.MusicContract
import com.soundsleeper.app.ui.theme.IconSize
import com.soundsleeper.app.ui.theme.SleepTheme
import com.soundsleeper.app.ui.theme.SleepTheme.onBackground
import com.soundsleeper.app.ui.theme.SleepTheme.surface
import com.soundsleeper.app.ui.theme.bodyText
import com.soundsleeper.app.ui.theme.caption
import com.soundsleeper.app.ui.theme.sectionTitle
import com.soundsleeper.app.util.DateTimeUtil.formatSleepMusicSeconds
import com.soundsleeper.app.util.ResourceMapper
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * 카드 전체 높이. **선택 여부와 무관하게 고정한다.**
 *
 * 예전에는 곡을 고르지 않았을 때는 글자 두 줄짜리 짧은 카드였다가, 고르면 아트워크가
 * 붙으면서 카드가 두 배 넘게 길어졌다. 홈 화면은 이 카드 아래에 "수면 시작" 버튼이 있어서,
 * 카드가 자라는 만큼 버튼이 아래로 밀렸다 — 작은 화면에서는 화면 밖으로 나갔다.
 *
 * 아래 [ARTWORK_HEIGHT]·[TEXT_ROW_HEIGHT] 는 이 값을 상단 2/3·하단 1/3 로 나눈 것이다 —
 * 합이 이 값과 정확히 같아야 한다(예전엔 120+90=210dp 콘텐츠가 150dp 카드에 눌려 잘렸다).
 */
internal val CARD_HEIGHT = 240.dp

/** 아트워크가 차지하는 높이(카드 높이의 2/3). 나머지는 제목·재생시간·북마크 행이 쓴다. */
private val ARTWORK_HEIGHT = 160.dp

/** 제목·재생시간·북마크 행의 높이(카드 높이의 1/3). */
private val TEXT_ROW_HEIGHT = 80.dp

/**
 * 홈 화면 미니 플레이어 바를 대체하는 축소 카드 높이. 예전 미니 플레이어 바(아이콘+제목+
 * 재생/설정 버튼 한 줄)와 비슷한 높이를 유지하면서 아트워크를 아주 작게만 보여준다.
 * [COMPACT_ARTWORK_HEIGHT] + [COMPACT_TEXT_ROW_HEIGHT]의 합과 정확히 같아야 한다.
 */
internal val COMPACT_CARD_HEIGHT = 120.dp
private val COMPACT_ARTWORK_HEIGHT = 80.dp
private val COMPACT_TEXT_ROW_HEIGHT = 40.dp

/**
 * 측정 화면용 낮은 카드. 예전엔 [CARD_HEIGHT](240dp)를 그대로 써서 작은 화면에서 아래 "위로 밀어서
 * 수면 종료" 바가 화면 밖으로 밀렸다. 아트워크를 줄여 카드 높이를 약 2/3 로 낮춘다.
 * [REDUCED_ARTWORK_HEIGHT] + [REDUCED_TEXT_ROW_HEIGHT] 의 합과 정확히 같아야 한다.
 */
internal val REDUCED_CARD_HEIGHT = 160.dp
private val REDUCED_ARTWORK_HEIGHT = 96.dp
private val REDUCED_TEXT_ROW_HEIGHT = 64.dp

/**
 * @param fixedHeight 곡 선택 여부와 무관하게 [CARD_HEIGHT] 로 높이를 묶는다. 이 카드 아래에
 *   위치가 고정이어야 하는 것(홈의 "수면 시작" 버튼)이 있을 때만 켠다. 끄면 내용만큼만
 *   차지한다(측정 화면).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurrentMusicCard(
    musicState: MusicContract.State,
    elapsedSleepMusicSeconds: Int,
    onTogglePlaying: () -> Unit,
    onToggleFavorite: (SleepMusic) -> Unit = {},
    fixedHeight: Boolean = false,
    isUserPremium: Boolean = false,
    onSendIntent: (MusicContract.Intent) -> Unit = {},
    // 홈 화면이 예전 미니 플레이어 바 대신 이 카드를 재사용할 때 쓰는 축소 모드.
    compact: Boolean = false,
    // 측정 화면용 낮은 카드([REDUCED_CARD_HEIGHT]). fixedHeight 보다 우선한다.
    reduced: Boolean = false,
) {
    val selectedMusic = musicState.selectedMusic ?: musicState.musicList.firstOrNull() ?: SleepMusic(
        musicName = "default",
        title = "수면 음악",
        category = MusicCategory.NATURE,
        imageName = "",
        duration = 0L,
        volume = 1f,
        isPremium = false
    )
    var showTimerSheet by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                when {
                    compact -> Modifier.height(COMPACT_CARD_HEIGHT)
                    reduced -> Modifier.height(REDUCED_CARD_HEIGHT)
                    fixedHeight -> Modifier.height(CARD_HEIGHT)
                    else -> Modifier
                }
            )
            .background(color = surface, shape = RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            SelectedMusicContent(
                music = selectedMusic,
                isPlaying = musicState.isPlaying,
                elapsedSeconds = elapsedSleepMusicSeconds,
                onTogglePlaying = onTogglePlaying,
                onToggleFavorite = onToggleFavorite,
                onOpenTimerSettings = { showTimerSheet = true },
                compact = compact,
                reduced = reduced,
                musicState = musicState,
            )
        }
    }

    if (showTimerSheet) {
        val sheetState = rememberModalBottomSheetState()
        ModalBottomSheet(
            onDismissRequest = { showTimerSheet = false },
            sheetState = sheetState,
            containerColor = SleepTheme.surface,
            contentColor = onBackground,
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(vertical = 12.dp)
                        .width(40.dp)
                        .height(4.dp)
                        .background(onBackground.copy(alpha = 0.4f), RoundedCornerShape(2.dp))
                )
            }
        ) {
            MusicTimerSheetContent(
                musicState = musicState,
                isUserPremium = isUserPremium,
                onSendIntent = onSendIntent,
            )
        }
    }
}

/** 선택한 곡의 아트워크·제목·재생 버튼·경과 시간. */
@Composable
private fun SelectedMusicContent(
    music: SleepMusic,
    isPlaying: Boolean,
    elapsedSeconds: Int,
    onTogglePlaying: () -> Unit,
    onToggleFavorite: (SleepMusic) -> Unit,
    onOpenTimerSettings: () -> Unit,
    compact: Boolean = false,
    reduced: Boolean = false,
    musicState: MusicContract.State,
) {
    val title = stringResource(ResourceMapper.getMusicTitleRes(music.musicName))
    val artworkHeight = when {
        compact -> COMPACT_ARTWORK_HEIGHT
        reduced -> REDUCED_ARTWORK_HEIGHT
        else -> ARTWORK_HEIGHT
    }
    val textRowHeight = when {
        compact -> COMPACT_TEXT_ROW_HEIGHT
        reduced -> REDUCED_TEXT_ROW_HEIGHT
        else -> TEXT_ROW_HEIGHT
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(artworkHeight)
            .clickable {
                onTogglePlaying()
            }
        ,
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(ResourceMapper.getMusicImageRes(music.imageName)),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            // 🐛 버그 수정: 네 모서리를 다 둥글게 자르면, 바로 아래 붙는 제목/재생시간
            // 영역(사각형 블러 배경)과 만나는 하단 좌우에 카드 배경색이 작게 비쳐
            // 이미지가 중간에 끊긴 것처럼 보였다. 위쪽 모서리만 둥글게 둔다 — 카드
            // 전체는 바깥 Surface가 이미 한 번 더 둥글게 클립하므로 바깥 테두리는
            // 그대로 둥글다.
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
        )
        IconButton(
            onClick = onTogglePlaying,
            modifier = Modifier
                .size(if (reduced || compact) 48.dp else 64.dp)
                .background(Color.Black.copy(0.4f), CircleShape)
        ) {
            Icon(
                painter = painterResource(if (isPlaying) Res.drawable.ic_pause else Res.drawable.ic_play),
                contentDescription = stringResource(
                    if (isPlaying) Res.string.music_pause else Res.string.music_play
                ),
                tint = onBackground,
                modifier = Modifier.size(if (reduced || compact) 24.dp else 32.dp)
            )
        }
    }
    Box(modifier = Modifier.fillMaxWidth()) {
        Image(
            painter = painterResource(ResourceMapper.getMusicImageRes(music.imageName)),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize().blur(24.dp)
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.5f),
                            Color.Black.copy(alpha = 0.8f)
                        )
                    )
                )
        )
        Column(
            modifier = Modifier.height(textRowHeight),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp)
            ) {
                Text(
                    text = title,
                    color = onBackground,
                    style = if (compact) MaterialTheme.typography.bodyText else MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier
                        .weight(1f)
                        .basicMarquee()
                )
                Text(
                    text = formatSleepMusicSeconds(elapsedSeconds),
                    color = onBackground,
                    style = MaterialTheme.typography.labelSmall
                )
                // 종료 타이머 설정을 시계 아이콘 옆에 고정 문구로 보여 준다("30분 후 종료" / "자동 종료").
                // 예전에는 재생 중 남은 분을 매분 줄여 보여 줬는데, 숫자만 바뀌어 무엇을 뜻하는지
                // 읽히지 않았다. 고른 값 그대로 보여 주면 어떤 타이머를 골랐는지가 분명하다.
                val timerLabel = when {
                    musicState.isAutoStopEnabled -> stringResource(Res.string.music_timer_auto_end)
                    musicState.timerMinutes != null ->
                        stringResource(Res.string.music_timer_end_after, musicState.timerMinutes)
                    else -> null
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onOpenTimerSettings)
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    // 재생 설정 시트를 여는 홈 화면의 버튼(HomeScreen)과 같은 아이콘을 쓴다 —
                    // 같은 시트를 여는 두 진입점이 다른 그림이면 같은 기능으로 읽히지 않는다.
                    Icon(
                        painter = painterResource(Res.drawable.ic_alarm),
                        contentDescription = stringResource(Res.string.music_timer_settings),
                        tint = onBackground,
                        modifier = Modifier.size(IconSize.Default)
                    )
                    if (timerLabel != null) {
                        Text(
                            text = timerLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = onBackground,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }
                IconButton(
                    modifier = Modifier.size(32.dp),
                    onClick = {
                        onToggleFavorite(music)
                    }
                ) {
                    Icon(
                        painter = painterResource(
                            if (music.isFavorite) Res.drawable.ic_bookmark_filled
                            else Res.drawable.ic_bookmark_outlined
                        ),
                        contentDescription = stringResource(
                            if (music.isFavorite) Res.string.music_favorite_remove
                            else Res.string.music_favorite_add
                        ),
                        tint = onBackground,
                        modifier = Modifier.size(IconSize.Default)
                    )
                }
            }
        }
    }
}

/** [MusicTimerSheetContent]의 종료 타이머 칩 옵션. */
private enum class TimerChipOption(val minutes: Int?) {
    M15(15),
    M30(30),
    M60(60),
    AUTO(null),
}

/**
 * [CurrentMusicCard]의 종료 타이머/페이드아웃 설정 바텀시트 내용(알약 모양 칩).
 * 종료 타이머는 무료, 페이드아웃은 프리미엄 전용이다.
 *
 * 다른 화면(홈 미니 플레이어, 음악 탭)에서도 재사용할 수 있도록 internal로 공개한다.
 */
@Composable
internal fun MusicTimerSheetContent(
    musicState: MusicContract.State,
    isUserPremium: Boolean,
    onSendIntent: (MusicContract.Intent) -> Unit,
    onPremiumRequired: () -> Unit = { onSendIntent(MusicContract.Intent.PremiumSettingClicked) },
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 8.dp)
            .padding(bottom = 24.dp),
    ) {
        Text(
            text = stringResource(Res.string.music_timer_sheet_title),
            style = MaterialTheme.typography.sectionTitle,
            color = onBackground,
            modifier = Modifier.padding(bottom = 16.dp),
        )

        Text(
            text = stringResource(Res.string.music_timer_label),
            style = MaterialTheme.typography.bodyText,
            color = onBackground,
        )
        val selectedTimerOption = if (musicState.isAutoStopEnabled) {
            TimerChipOption.AUTO
        } else {
            TimerChipOption.entries.firstOrNull { it.minutes == musicState.timerMinutes }
        }
        PillChipGroup(
            items = TimerChipOption.entries,
            selectedItem = selectedTimerOption,
            onSelectItem = { option ->
                if (option == TimerChipOption.AUTO) {
                    onSendIntent(MusicContract.Intent.SetAutoStopTimer)
                } else {
                    onSendIntent(MusicContract.Intent.SetTimer(option.minutes))
                }
            },
            modifier = Modifier.padding(top = 8.dp, bottom = 20.dp),
        ) { option ->
            when (option) {
                TimerChipOption.AUTO -> stringResource(Res.string.music_timer_auto_stop)
                else -> stringResource(Res.string.music_timer_minutes_format, option.minutes!!)
            }
        }

        // 페이드아웃은 프리미엄 전용. 무료 사용자에게는 칩마다 자물쇠를 붙이는 대신 영역 전체를
        // 흐리게 덮고 가운데에 자물쇠 하나를 얹는다. 영역 어디를 눌러도 페이월로 간다.
        val fadeOutLocked = !isUserPremium
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (fadeOutLocked) {
                        Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(onClick = onPremiumRequired)
                    } else {
                        Modifier
                    }
                ),
        ) {
            Column(modifier = if (fadeOutLocked) Modifier.blur(6.dp) else Modifier) {
                PremiumSettingLabel(
                    title = stringResource(Res.string.music_fadeout_label),
                    isUserPremium = isUserPremium,
                )
                // 0 = 끄기. 예전엔 기본값이 0인데 고를 수 있는 "끄기"가 없어 한 번 켜면 끌 수 없었다.
                PillChipGroup(
                    items = FADE_OUT_OPTIONS,
                    selectedItem = musicState.fadeOutSeconds,
                    onSelectItem = { seconds -> onSendIntent(MusicContract.Intent.ChangeFadeOut(seconds)) },
                    locked = fadeOutLocked,
                    onLockedClick = onPremiumRequired,
                    showLockIcon = false,
                    modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
                ) { seconds ->
                    if (seconds == 0) stringResource(Res.string.music_fadeout_off)
                    else stringResource(Res.string.music_fadeout_seconds_format, seconds)
                }
            }
            if (fadeOutLocked) {
                Icon(
                    painter = painterResource(Res.drawable.ic_lock),
                    contentDescription = stringResource(Res.string.music_premium_setting_hint),
                    tint = onBackground,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(IconSize.Default),
                )
            }
        }
    }
}

/** 페이드아웃 선택지(초). 0은 끄기. */
private val FADE_OUT_OPTIONS = listOf(0, 15, 30, 60)

/** 프리미엄 전용 설정의 제목(무료 사용자에게는 "프리미엄" 표시를 붙인다). */
@Composable
private fun PremiumSettingLabel(title: String, isUserPremium: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyText,
            color = onBackground,
        )
        if (!isUserPremium) {
            Text(
                text = stringResource(Res.string.music_premium_setting_hint),
                style = MaterialTheme.typography.caption,
                color = SleepTheme.textSecondary,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}
