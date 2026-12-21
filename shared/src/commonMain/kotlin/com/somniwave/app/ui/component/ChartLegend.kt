package com.somniwave.app.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.somniwave.app.enum_.SleepStageType
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.report_unit_hour
import com.somniwave.app.resources.report_unit_minute
import com.somniwave.app.ui.report.LegendItem
import com.somniwave.app.ui.theme.caption
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.util.DateTimeUtil.formatSleepDurationFromMillis
import org.jetbrains.compose.resources.stringResource

/** 수면 단계 범례. 선택한 항목은 테두리로 강조하고 단계별 지속 시간을 함께 표시한다. */
@Composable
fun ChartLegend(
    items: List<LegendItem>,
    modifier: Modifier = Modifier,
    selectedStage: SleepStageType = SleepStageType.AWAKE,
    onStageSelected: (SleepStageType) -> Unit = {},
) {
    val hourUnit = stringResource(Res.string.report_unit_hour)
    val minuteUnit = stringResource(Res.string.report_unit_minute)
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        items.forEach { item ->
            val isSelected = item.stage == selectedStage
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 24.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .border(
                        BorderStroke(
                            width = if (isSelected) 2.dp else 0.dp,
                            color = if (isSelected) SleepTheme.primary else SleepTheme.surface,
                        ),
                        RoundedCornerShape(6.dp),
                    )
                    .clickable(enabled = item.stage != null) {
                        item.stage?.let(onStageSelected)
                    }
                    .padding(horizontal = 4.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(item.color),
                )
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.caption,
                    color = if (isSelected) SleepTheme.textPrimary else SleepTheme.textTertiary,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = formatSleepDurationFromMillis(item.duration, hourUnit, minuteUnit),
                    style = MaterialTheme.typography.caption,
                    color = if (isSelected) SleepTheme.textPrimary else SleepTheme.textSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}
