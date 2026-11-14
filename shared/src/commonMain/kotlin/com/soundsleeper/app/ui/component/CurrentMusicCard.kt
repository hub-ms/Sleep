package com.soundsleeper.app.ui.component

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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.soundsleeper.app.domain.model.SleepMusic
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
) {
    val selectedMusic = musicState.selectedMusic ?: return
    var showTimerSheet by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (fixedHeight) Modifier.height(CARD_HEIGHT) else Modifier)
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

@Composable
private fun SelectedMusicContent(
    music: SleepMusic,
    isPlaying: Boolean,
    elapsedSeconds: Int,
    onTogglePlaying: () -> Unit,
    onToggleFavorite: (SleepMusic) -> Unit,
    onOpenTimerSettings: () -> Unit,
) {
    val title = stringResource(ResourceMapper.getMusicTitleRes(music.musicName))

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(ARTWORK_HEIGHT)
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
                .size(64.dp)
                .background(Color.Black.copy(0.4f), CircleShape)
        ) {
            Icon(
                painter = painterResource(if (isPlaying) Res.drawable.ic_pause else Res.drawable.ic_play),
                contentDescription = stringResource(
                    if (isPlaying) Res.string.music_pause else Res.string.music_play
                ),
                tint = onBackground,
                modifier = Modifier.size(32.dp)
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
            modifier = Modifier.height(TEXT_ROW_HEIGHT),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = title,
                    color = onBackground,
                    style = MaterialTheme.typography.bodyLarge,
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
                IconButton(
                    modifier = Modifier.size(28.dp),
                    onClick = onOpenTimerSettings
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_alarm),
                        contentDescription = stringResource(Res.string.music_timer_settings),
                        tint = onBackground,
                        modifier = Modifier.size(IconSize.Default)
                    )
                }
                IconButton(
                    modifier = Modifier.size(28.dp),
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
 * [CurrentMusicCard]의 타이머/페이드/자동추천 설정 바텀시트 내용.
 * 종료 타이머는 무료, 페이드아웃·AI 추천 자동 적용은 프리미엄 전용이다.
 *
 * 다른 화면(홈 미니 플레이어, 음악 탭)에서도 재사용할 수 있도록 internal로 공개한다.
 */
@Composable
internal fun MusicTimerSheetContent(
    musicState: MusicContract.State,
    isUserPremium: Boolean,
    onSendIntent: (MusicContract.Intent) -> Unit,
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
        SelectableTabGroup(
            items = TimerChipOption.entries,
            selectedItem = selectedTimerOption,
            onSelectItem = { option ->
                if (option == TimerChipOption.AUTO) {
                    onSendIntent(MusicContract.Intent.SetAutoStopTimer)
                } else {
                    onSendIntent(MusicContract.Intent.SetTimer(option?.minutes))
                }
            },
            modifier = Modifier.padding(top = 8.dp, bottom = 20.dp),
        ) { option ->
            when (option) {
                TimerChipOption.AUTO -> stringResource(Res.string.music_timer_auto_stop)
                else -> stringResource(Res.string.music_timer_minutes_format, option?.minutes!!)
            }
        }

        PremiumSettingLabel(
            title = stringResource(Res.string.music_fadeout_label),
            isUserPremium = isUserPremium,
        )
        SelectableTabGroup(
            items = listOf(15, 30, 60),
            selectedItem = musicState.fadeOutSeconds,
            onSelectItem = { seconds ->
                if (isUserPremium) onSendIntent(MusicContract.Intent.ChangeFadeOut(seconds))
            },
            modifier = Modifier
                .padding(top = 8.dp, bottom = 20.dp)
                .alpha(if (isUserPremium) 1f else 0.4f),
        ) { seconds ->
            stringResource(Res.string.music_fadeout_seconds_format, seconds)
        }
    }
}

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
