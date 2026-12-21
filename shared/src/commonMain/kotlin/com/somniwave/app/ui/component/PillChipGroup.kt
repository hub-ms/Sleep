package com.somniwave.app.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.ic_lock
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.IconSize
import com.somniwave.app.ui.theme.body
import org.jetbrains.compose.resources.painterResource

/**
 * 알약(pill) 모양 칩을 가로로 늘어놓은 단일 선택 그룹.
 *
 * 선택된 칩은 primary 로 채우고, 나머지는 옅은 테두리만 둔다. [locked] 가 true 면(프리미엄 전용 설정을
 * 무료 사용자가 볼 때) 칩마다 자물쇠를 붙이고 눌러도 [onLockedClick] 만 부른다 — 값은 바뀌지 않는다.
 */
@Composable
fun <T> PillChipGroup(
    items: List<T>,
    selectedItem: T?,
    onSelectItem: (T) -> Unit,
    modifier: Modifier = Modifier,
    locked: Boolean = false,
    onLockedClick: () -> Unit = {},
    /** false 면 잠겨 있어도 칩 안쪽 자물쇠를 그리지 않는다(바깥에서 영역 전체를 잠금 오버레이로 덮을 때). */
    showLockIcon: Boolean = true,
    selectedTextBold: Boolean = false,
    label: @Composable (T) -> String,
) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items.forEach { item ->
            val selected = !locked && item == selectedItem
            Surface(
                onClick = { if (locked) onLockedClick() else onSelectItem(item) },
                shape = RoundedCornerShape(50),
                color = if (selected) SleepTheme.primary else Color.Transparent,
                contentColor = if (selected) SleepTheme.onPrimary else SleepTheme.textSecondary,
                border = if (selected) null else BorderStroke(2.dp, SleepTheme.primary),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (locked && showLockIcon) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_lock),
                            contentDescription = null,
                            modifier = Modifier.size(IconSize.Default),
                            tint = SleepTheme.textTertiary,
                        )
                    }
                    Text(
                        text = label(item),
                        style = MaterialTheme.typography.body.copy(
                            fontWeight = if (selected && selectedTextBold) FontWeight.Bold else MaterialTheme.typography.body.fontWeight
                        ),
                        color = when {
                            locked -> SleepTheme.textSecondary
                            selected -> SleepTheme.onPrimary
                            else -> SleepTheme.textPrimary
                        },
                    )
                }
            }
        }
    }
}
