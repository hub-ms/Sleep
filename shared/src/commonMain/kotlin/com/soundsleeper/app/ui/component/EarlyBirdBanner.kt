package com.soundsleeper.app.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.ic_premium
import com.soundsleeper.app.resources.paywall_early_bird_locked_desc
import com.soundsleeper.app.resources.paywall_early_bird_locked_title
import com.soundsleeper.app.resources.paywall_early_bird_open_desc
import com.soundsleeper.app.resources.paywall_early_bird_open_title
import com.soundsleeper.app.ui.paywall.EarlyBirdStatus
import com.soundsleeper.app.ui.theme.SleepTheme.onBackground
import com.soundsleeper.app.ui.theme.SleepTheme.primary
import com.soundsleeper.app.ui.theme.bodyHighlight
import com.soundsleeper.app.ui.theme.caption
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * 얼리버드 요금 안내 배너(페이월·마이페이지 공용). 회원에게는 "확보됨", 게스트에게는
 * "지금 가입하면"으로 문구를 바꾼다. 법적 리스크 때문에 "평생" 대신 "계속/그대로"라고
 * 쓴다 — 조건(가입 계정 기준)은 약관에 적는다.
 */
@Composable
fun EarlyBirdBanner(
    status: EarlyBirdStatus,
    modifier: Modifier = Modifier,
) {
    val (title, description) = when (status) {
        EarlyBirdStatus.LOCKED ->
            Res.string.paywall_early_bird_locked_title to Res.string.paywall_early_bird_locked_desc
        EarlyBirdStatus.OPEN_FOR_SIGNUP ->
            Res.string.paywall_early_bird_open_title to Res.string.paywall_early_bird_open_desc
    }
    // 테두리는 Surface 자체에 2dp 로 둔다(앱 공통 다이얼로그·카드 테두리와 같은 두께).
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = primary.copy(alpha = 0.14f),
        border = BorderStroke(2.dp, primary.copy(alpha = 0.5f)),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_premium),
                contentDescription = null,
                tint = primary,
                modifier = Modifier.size(28.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(title),
                    style = MaterialTheme.typography.bodyHighlight,
                    fontWeight = FontWeight.Bold,
                    color = onBackground,
                )
                Text(
                    text = stringResource(description),
                    style = MaterialTheme.typography.caption,
                    color = onBackground.copy(alpha = 0.8f),
                )
            }
        }
    }
}
