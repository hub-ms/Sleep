package com.somniwave.app.ui.component

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.somniwave.app.domain.model.EarlyBirdOffer
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.early_bird_countdown
import com.somniwave.app.resources.ic_diamond
import com.somniwave.app.ui.paywall.formatCountdown
import com.somniwave.app.ui.paywall.rememberEarlyBirdRemaining
import com.somniwave.app.ui.theme.IconSize
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.SleepTheme.primary
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.caption
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * 24시간 얼리버드 배너(페이월·마이페이지·리포트 공용). 제목·설명은 자리마다 다르고, 아래에 남은 시간을
 * 1초마다 센다. [countdownInTitle] 이면 제목 자체가 `%1$s` 자리에 남은 시간을 받는다(리포트 배너).
 * 시간이 다 되면 [onExpired] — 부른 화면이 배너를 내리고 정가로 돌아간다.
 */
@Composable
fun EarlyBirdBanner(
    offer: EarlyBirdOffer,
    title: @Composable (countdown: String) -> String,
    onExpired: () -> Unit,
    modifier: Modifier = Modifier,
    showCountdownLine: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val remaining = rememberEarlyBirdRemaining(offer, onExpired)
    if (remaining <= 0L) return
    val countdown = formatCountdown(remaining)

    // 테두리는 Surface 자체에 2dp 로 둔다(앱 공통 다이얼로그·카드 테두리와 같은 두께).
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .let { if (onClick != null) it.clickable(onClick = onClick) else it },
        shape = RoundedCornerShape(16.dp),
        color = SleepTheme.primaryContainer,
        border = BorderStroke(2.dp, primary.copy(alpha = 0.5f)),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_diamond),
                contentDescription = null,
                tint = primary,
                modifier = Modifier.size(IconSize.Default),
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title(countdown),
                    style = MaterialTheme.typography.body,
                    color = SleepTheme.onPrimaryContainer,
                )
                if (showCountdownLine) {
                    Text(
                        text = stringResource(Res.string.early_bird_countdown, countdown),
                        style = MaterialTheme.typography.caption.copy(fontWeight = FontWeight.Bold),
                        color = primary,
                    )
                }
            }
        }
    }
}
