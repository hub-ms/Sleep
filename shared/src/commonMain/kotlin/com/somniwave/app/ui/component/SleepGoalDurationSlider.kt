package com.somniwave.app.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.ic_alarm
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.caption
import com.somniwave.app.ui.theme.title
import org.jetbrains.compose.resources.painterResource
import kotlin.math.roundToInt

/** 4~12시간 범위의 목표 수면 시간 선택기. 값은 항상 30분 단위로 정규화한다. */
@Composable
fun SleepGoalDurationSlider(
    valueMinutes: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedMinutes = (((valueMinutes.coerceIn(240, 720) + 15) / 30) * 30).coerceIn(240, 720)
    val selectedHours = selectedMinutes / 60
    val remainingMinutes = selectedMinutes % 60
    val isRecommended = selectedMinutes in 420..540
    val accent = if (isRecommended) SleepTheme.primary else SleepTheme.error

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = if (remainingMinutes == 0) "${selectedHours}시간" else "${selectedHours}시간 ${remainingMinutes}분",
            style = MaterialTheme.typography.title,
            color = SleepTheme.textPrimary,
        )
        DialTrack(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            fraction = (selectedMinutes - 240) / 480f,
            dotCount = 16,
            progressBrush = Brush.horizontalGradient(listOf(accent, accent)),
            trackColor = SleepTheme.textTertiary.copy(alpha = 0.28f),
            dotColor = SleepTheme.textTertiary,
            selectedItem = selectedMinutes,
            fillFromEnd = false,
            onSelectItem = { onValueChange(it.coerceIn(240, 720)) },
            fractionToItem = { fraction -> 240 + (fraction * 16f).roundToInt().coerceIn(0, 16) * 30 },
        ) {
            Row(
                modifier = Modifier.size(32.dp).background(SleepTheme.secondary, CircleShape),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_alarm),
                    contentDescription = null,
                    tint = SleepTheme.onPrimary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        Text(
            text = if (isRecommended) {
                "좋아요! 권장 수면 시간인 7~9시간 범위예요."
            } else {
                "권장 수면 시간은 7~9시간이에요. 무리하지 않는 범위에서 조정해 주세요."
            },
            style = MaterialTheme.typography.caption,
            color = accent,
        )
    }
}
