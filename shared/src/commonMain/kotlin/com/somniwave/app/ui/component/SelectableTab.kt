package com.somniwave.app.ui.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.dp
import com.somniwave.app.ui.theme.IconSize
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.body

/**
 * 가로로 나열된 탭. 예전에는 선택된 항목을 알약(pill) 모양으로 채워 표시했는데,
 * 항목이 늘어날수록 탭끼리 다닥다닥 붙어 눌리는 영역이 헷갈렸다. 지금은 Material
 * TabRow 와 같은 방식 — 텍스트/아이콘은 그대로 두고, 선택된 항목 바로 아래에만
 * 좁은 막대를 보여준다.
 */
@Composable
fun <T> SelectableTabGroup(
    items: List<T>,
    selectedItem: T,
    onSelectItem: (T) -> Unit,
    modifier: Modifier = Modifier,
    itemContent: @Composable (T) -> Any
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { item ->
            val isSelected = item == selectedItem
            SelectableTab(
                isSelected = isSelected,
                onClick = { onSelectItem(item) },
                // 탭 개수만큼 전체 너비를 균등하게 나눈다 — 고정폭이면 개수가 바뀔 때
                // 그룹 전체 너비가 바뀌거나 탭끼리 다닥다닥 붙는다.
                modifier = Modifier.weight(1f),
            ) {
                // 선택 여부를 색으로도 드러낸다 — 막대만으로는 저시력 사용자에게
                // 구분이 약하다.
                val contentColor = if (isSelected) SleepTheme.textPrimary else SleepTheme.textSecondary
                when (val resolved = itemContent(item)) {
                    is Painter -> Icon(
                        modifier = Modifier.size(IconSize.Default),
                        painter = resolved,
                        contentDescription = null,
                        tint = contentColor
                    )
                    is String -> Text(
                        text = resolved,
                        style = MaterialTheme.typography.body,
                        color = contentColor
                    )
                    else -> Text(text = resolved.toString(), style = MaterialTheme.typography.body, color = contentColor)
                }
            }
        }
    }
}

/** 선택 상태를 강조하는 탭 하나. */
@Composable
fun SelectableTab(
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val indicatorColor by animateColorAsState(
        targetValue = if (isSelected) SleepTheme.primary else Color.Transparent,
        label = "tabIndicatorColor"
    )
    Column(
        modifier = modifier
            .clickable(onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        content()
        Box(
            modifier = Modifier
                .height(4.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .background(indicatorColor)
        )
    }
}
