package com.soundsleeper.app.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.ic_lock
import com.soundsleeper.app.ui.theme.IconSize
import com.soundsleeper.app.ui.theme.SleepTheme
import com.soundsleeper.app.ui.theme.bodyText
import com.soundsleeper.app.ui.theme.caption
import org.jetbrains.compose.resources.painterResource

/**
 * 프리미엄 잠금 영역. [isLocked] 면 [content] 를 옅게 흐리고 그 위에 자물쇠 + **어떤 기능인지 알려 주는
 * 제목**([title]) + 설명을 얹는다. 영역 어디를 눌러도 [onUnlockClick](페이월)로 간다.
 *
 * 예전에는 리포트 화면 세 곳이 같은 모양을 각자 그렸고(블러 12dp, 검은 막 45%), 그중 하나는
 * "탭하여 더 많은 기능을 이용하기"만 적혀 있어 무엇이 잠겨 있는지 알 수 없었다. 블러를 6dp,
 * 막을 30%로 낮춰 뒤의 내용이 어렴풋이 보이게 한다 — 무엇을 받는지 보여야 구독할 이유가 생긴다.
 */
@Composable
fun PremiumLockOverlay(
    isLocked: Boolean,
    title: String,
    onUnlockClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    content: @Composable () -> Unit,
) {
    if (!isLocked) {
        Box(modifier = modifier) { content() }
        return
    }
    // 블러는 잠긴 카드의 둥근 모서리(16dp) 안에서만 번지게 자른다. 예전에는 흐림이 카드 밖으로
    // 사각형으로 번져 4방향 모서리가 카드 모양과 맞지 않았다.
    Box(modifier = modifier.clip(PREMIUM_LOCK_SHAPE)) {
        Box(
            modifier = Modifier.blur(
                radius = PREMIUM_LOCK_BLUR,
                edgeTreatment = BlurredEdgeTreatment(PREMIUM_LOCK_SHAPE),
            )
        ) { content() }
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black.copy(alpha = PREMIUM_LOCK_SCRIM_ALPHA))
                .clickable(onClick = onUnlockClick),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(16.dp),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_lock),
                    contentDescription = null,
                    tint = SleepTheme.onBackground,
                    modifier = Modifier.size(IconSize.Default),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyText,
                    fontWeight = FontWeight.Bold,
                    color = SleepTheme.onBackground,
                    textAlign = TextAlign.Center,
                )
                description?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.caption,
                        color = SleepTheme.onBackground,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** 잠금 영역 모양(리포트 카드와 같은 모서리). */
private val PREMIUM_LOCK_SHAPE = RoundedCornerShape(16.dp)

/** 잠금 영역 블러 반경. */
val PREMIUM_LOCK_BLUR = 6.dp

/** 잠금 영역 위 검은 막의 불투명도. */
const val PREMIUM_LOCK_SCRIM_ALPHA = 0.3f
