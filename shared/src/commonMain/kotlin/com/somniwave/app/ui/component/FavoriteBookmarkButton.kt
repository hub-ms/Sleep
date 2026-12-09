package com.somniwave.app.ui.component

import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.unit.dp
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.ic_bookmark_filled
import com.somniwave.app.resources.ic_bookmark_outlined
import com.somniwave.app.resources.music_favorite_add
import com.somniwave.app.resources.music_favorite_remove
import com.somniwave.app.ui.theme.IconSize
import com.somniwave.app.ui.theme.SleepTheme
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * 음악 즐겨찾기(북마크) 아이콘. 썸네일 위·목록 행·재생 카드가 모두 같은 모양을 쓴다.
 * 즐겨찾기면 blur 를 깐 채운 아이콘 위에 선명한 채운 아이콘을 겹쳐 은은하게 빛나 보이게 하고,
 * 아니면 테두리 아이콘만 그린다. 색은 primary.
 */
@Composable
fun FavoriteBookmarkIcon(isFavorite: Boolean, modifier: Modifier = Modifier, iconSize: Dp = IconSize.Default) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (isFavorite) {
            Icon(
                painter = painterResource(Res.drawable.ic_bookmark_filled),
                contentDescription = null,
                tint = SleepTheme.primary,
                modifier = Modifier.size(iconSize).blur(BOOKMARK_GLOW_BLUR),
            )
        }
        Icon(
            painter = painterResource(
                if (isFavorite) Res.drawable.ic_bookmark_filled else Res.drawable.ic_bookmark_outlined
            ),
            contentDescription = stringResource(
                if (isFavorite) Res.string.music_favorite_remove else Res.string.music_favorite_add
            ),
            tint = SleepTheme.primary,
            modifier = Modifier.size(iconSize),
        )
    }
}

/** 썸네일 위에 겹쳐 두는 누를 수 있는 북마크. */
@Composable
fun FavoriteBookmarkButton(
    isFavorite: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FavoriteBookmarkIcon(
        isFavorite = isFavorite,
        // 썸네일 오른쪽 위 북마크는 Large(12-08). 목록 행은 FavoriteBookmarkIcon 기본 크기.
        modifier = modifier.size(IconSize.Large).clickable(onClick = onClick),
        iconSize = IconSize.Large,
    )
}

private val BOOKMARK_GLOW_BLUR = 4.dp
