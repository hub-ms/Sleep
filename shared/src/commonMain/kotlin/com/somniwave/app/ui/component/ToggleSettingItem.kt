package com.somniwave.app.ui.component

import com.somniwave.app.ui.theme.caption
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.SleepTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.somniwave.app.ui.theme.SleepTheme.primary

/** 제목과 스위치가 있는 설정 한 줄. */
@Composable
fun ToggleSettingItem(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    /** 제목 오른쪽에 붙는 짧은 안내(예: "스마트 알람은 프리미엄 기능이에요"). */
    trailingHint: String? = null,
    /** false 면 스위치를 비활성으로 두고, 줄을 누르면 [onLockedClick] 을 부른다. */
    enabled: Boolean = true,
    onLockedClick: () -> Unit = {},
    /** 홈처럼 이 토글이 소제목 역할을 할 때만 title 을 넘긴다. 설정 화면 토글은 body. */
    titleStyle: TextStyle? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (enabled) Modifier else Modifier.clickable(onClick = onLockedClick))
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = titleStyle ?: MaterialTheme.typography.body,
                color = SleepTheme.textPrimary,
            )
            if (trailingHint != null) {
                Text(
                    text = trailingHint,
                    style = MaterialTheme.typography.caption,
                    color = SleepTheme.textSecondary,
                )
            }
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = SleepTheme.onPrimary,
                checkedTrackColor = primary,
                checkedBorderColor = primary,
                uncheckedThumbColor = SleepTheme.textTertiary,
                uncheckedTrackColor = SleepTheme.surfaceDim,
                uncheckedBorderColor = SleepTheme.textTertiary,
            )
        )
    }
}