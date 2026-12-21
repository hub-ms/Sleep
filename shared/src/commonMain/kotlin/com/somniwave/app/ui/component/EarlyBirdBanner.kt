package com.somniwave.app.ui.component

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
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.ic_diamond
import com.somniwave.app.ui.theme.IconSize
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.SleepTheme.primary
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.caption
import com.somniwave.app.ui.theme.title
import org.jetbrains.compose.resources.painterResource

/**
 * 출시 기념 파운더스 특별가 배너(페이월·마이페이지·리포트 공용). 제목·설명은 자리마다 다르다.
 * 노출 여부는 부르는 화면이 서버 창(가입 후 1년)으로 정한다. 남은 시간은 세지 않는다(12-11 정책).
 */
@Composable
fun EarlyBirdBanner(
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    onClick: (() -> Unit)? = null,
) {
    // 테두리는 Surface 자체에 2dp 로 둔다(앱 공통 다이얼로그·카드 테두리와 같은 두께).
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .let { if (onClick != null) it.clickable(onClick = onClick) else it },
        shape = RoundedCornerShape(16.dp),
        color = primary.copy(0.4f),
        border = BorderStroke(2.dp, primary),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_diamond),
                contentDescription = null,
                tint = primary,
                modifier = Modifier.size(IconSize.Default),
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.title,
                    color = SleepTheme.onPrimaryContainer,
                )
                if (description != null) {
                    Text(
                        text = description,
                        style = MaterialTheme.typography.body,
                        color = SleepTheme.textSecondary,
                    )
                }
            }
        }
    }
}
