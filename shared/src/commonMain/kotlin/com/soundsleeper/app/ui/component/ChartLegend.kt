package com.soundsleeper.app.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.soundsleeper.app.data.sleep.SleepStageTypicalRange
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.report_stage_typical_range
import com.soundsleeper.app.ui.report.LegendItem
import com.soundsleeper.app.ui.theme.caption
import com.soundsleeper.app.ui.theme.SleepTheme.onBackground
import org.jetbrains.compose.resources.stringResource

private val LEGEND_ROW_HEIGHT = 16.dp
private const val RANGE_LABEL_ALPHA = 0.55f // 범위 보조 텍스트는 본문보다 옅게 — "참고용"임을 시각적으로 드러낸다.

@Composable
fun ChartLegend(
    items: List<LegendItem>,
    modifier: Modifier = Modifier,
    /** "일반 범위 n~m%" 보조 텍스트를 같이 보여줄지. 작은 범례(요약 카드 등)에서는 꺼서 줄바꿈을 막는다. */
    showTypicalRange: Boolean = false,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Top,
        horizontalAlignment = Alignment.Start
    ) {
        items.forEach { item ->
            LegendEntry(item, showTypicalRange)
        }
    }
}

@Composable
private fun LegendEntry(item: LegendItem, showTypicalRange: Boolean) {
    val range = item.stageType?.let { if (showTypicalRange) SleepStageTypicalRange.rangeFor(it) else null }
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier.height(LEGEND_ROW_HEIGHT),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(item.color)
                )
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.caption,
                    color = onBackground,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                // 단계별 시간 텍스트는 뺀다. 단계 이름은 타임라인 왼쪽에 붙어 있고, 범례는
                // 비중(percent)만 보여주면 된다.
                Text(
                    text = "${item.percent}%",
                    style = MaterialTheme.typography.caption,
                    color = onBackground,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
        // "일반 범위"는 정확한 측정값처럼 보이지 않도록 본문보다 옅은 색 + 작은 글자로,
        // 점(color dot) 칸만큼 들여써서 위 퍼센트 줄과 시각적으로 종속되게 보이게 한다.
        if (range != null) {
            Text(
                text = stringResource(Res.string.report_stage_typical_range, range.first, range.last),
                style = MaterialTheme.typography.caption,
                color = onBackground.copy(alpha = RANGE_LABEL_ALPHA),
                maxLines = 1,
                modifier = Modifier.padding(start = 14.dp, bottom = 4.dp)
            )
        }
    }
}

