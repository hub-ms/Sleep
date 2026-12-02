package com.soundsleeper.app.ui.component

import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.soundsleeper.app.enum_.SleepStageType
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.report_total_sleep
import com.soundsleeper.app.resources.report_unit_hour
import com.soundsleeper.app.resources.report_unit_minute
import com.soundsleeper.app.ui.report.LegendItem
import com.soundsleeper.app.ui.report.ReportContract
import com.soundsleeper.app.ui.report.stageNameRes
import com.soundsleeper.app.ui.theme.SleepTheme
import com.soundsleeper.app.ui.theme.bodyHighlight
import com.soundsleeper.app.ui.theme.caption
import com.soundsleeper.app.ui.theme.getColorForStage
import com.soundsleeper.app.util.DateTimeUtil.formatSleepDurationFromMillis
import org.jetbrains.compose.resources.stringResource
import kotlin.math.floor
import kotlin.math.roundToLong
import com.soundsleeper.app.ui.theme.SleepTheme.onBackground

private const val DONUT_GAP_DEGREES = 2f

/** 타임라인에서 단계를 눌렀을 때 도넛 조각이 솟는 높이. */
private const val BOUNCE_HEIGHT_DP = 12f
/** 리포트 데이터로 단계별 비율 도넛 조각을 계산한다. */
@Composable
fun rememberStageBreakdown(
    stageTypes: List<SleepStageType>,
    data: ReportContract.ReportData?
): List<LegendItem> {
    val stageColors = SleepTheme.stage
    val stageNames = stageTypes.associateWith { stringResource(it.stageNameRes) }
    return remember(data, stageNames) {
        if (data == null) return@remember emptyList()

        val minutesByStage = mapOf(
            SleepStageType.AWAKE to data.awakeMinutes,
            SleepStageType.LIGHT to data.lightMinutes,
            SleepStageType.REM to data.remMinutes,
            SleepStageType.DEEP to data.deepMinutes,
        )
        // stageTypes 의 순서(AWAKE, LIGHT, REM, DEEP)는 enum 선언 순서와 다르므로
        // ordinal 로 인덱싱하지 말고 항상 stageTypes 를 기준으로 맞춘다.
        val millisByStage = stageTypes.map { type ->
            (minutesByStage.getValue(type) * 60000).roundToLong().coerceAtLeast(0L)
        }
        val total = millisByStage.sum()
        if (total <= 0L) return@remember emptyList()

        val percents = largestRemainderPercents(millisByStage, total)
        stageTypes.mapIndexed { index, type ->
            LegendItem(
                label = stageNames.getValue(type),
                color = stageColors.getColorForStage(stageTypes[index]),
                duration = millisByStage[index],
                percent = percents[index],
                stage = type,
            )
        }
    }
}

/**
 * 각 항목을 내림한 뒤 남은 몫을 소수부가 큰 순서대로 1%씩 나눠준다.
 * 항목별로 그냥 반올림하면 합이 99나 101이 되어 사용자 눈에 띄기 때문에,
 * 합이 정확히 100이 되도록 보정한다.
 */
private fun largestRemainderPercents(values: List<Long>, total: Long): List<Int> {
    val exact = values.map { it.toDouble() / total * 100.0 }
    val result = exact.map { floor(it).toInt() }.toMutableList()

    var remaining = 100 - result.sum()
    if (remaining <= 0) return result

    val byFractionDesc = exact.indices.sortedByDescending { exact[it] - floor(exact[it]) }
    var cursor = 0
    while (remaining > 0) {
        result[byFractionDesc[cursor % byFractionDesc.size]]++
        remaining--
        cursor++
    }
    return result
}

/**
 * 수면 단계 비율 도넛 그래프.
 *
 * @param breakdown [rememberStageBreakdown] 의 결과. 링은 네 단계 전체를 100%로 그린다.
 * @param centerMillis 가운데에 표시할 실제 수면 시간(깨어난 시간 제외).
 */
@Composable
fun SleepStageDonut(
    breakdown: List<LegendItem>,
    centerMillis: Long,
    modifier: Modifier = Modifier,
    /** 통통 튈 조각의 단계. null 이면 그대로. */
    bouncingStage: SleepStageType? = null,
    /** 값이 바뀔 때마다 바운스를 한 번 재생한다(같은 단계를 다시 눌러도 튀게). */
    bounceKey: Int = 0,
) {
    if (breakdown.isEmpty()) return

    // 위로 솟았다가 스프링으로 몇 번 출렁이며 제자리로 돌아오는 바운스(단위: dp).
    val bounce = remember { Animatable(0f) }
    LaunchedEffect(bounceKey) {
        if (bounceKey == 0 || bouncingStage == null) return@LaunchedEffect
        bounce.snapTo(0f)
        bounce.animateTo(-BOUNCE_HEIGHT_DP, tween(durationMillis = 120))
        bounce.animateTo(
            0f,
            spring(dampingRatio = Spring.DampingRatioHighBouncy, stiffness = Spring.StiffnessMediumLow),
        )
    }

    val ringTotal = breakdown.sumOf { it.duration }
    if (ringTotal <= 0L) return
    val slices = breakdown.filter { it.duration > 0L }

    Box(
        modifier = modifier.size(180.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 30.dp.toPx()
            // drawArc 의 선은 경계선을 중심으로 그려지므로, 선 두께의 절반만큼 안쪽으로 들여야
            // 링이 캔버스 밖으로 잘리지 않는다.
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val arcTopLeft = Offset(stroke / 2f, stroke / 2f)
            val gap = if (slices.size > 1) DONUT_GAP_DEGREES else 0f

            var startAngle = -90f
            slices.forEach { slice ->
                val sweep = slice.duration.toFloat() / ringTotal * 360f
                val dy = if (slice.stage != null && slice.stage == bouncingStage) bounce.value.dp.toPx() else 0f
                translate(top = dy) {
                    drawArc(
                        color = slice.color,
                        startAngle = startAngle + gap / 2f,
                        sweepAngle = (sweep - gap).coerceAtLeast(0.5f),
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = stroke)
                    )
                }
                startAngle += sweep
            }
        }

        // 가운데 글자가 링 안쪽에 바짝 붙어 있었다. 여백을 주고, 그만큼 잃은 글자 공간을
        // diameter 를 132 -> 140dp 로 올려 보전한다.
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(Res.string.report_total_sleep),
                style = MaterialTheme.typography.caption,
                color = onBackground
            )
            Text(
                text = formatSleepDurationFromMillis(
                    centerMillis,
                    hourUnit = stringResource(Res.string.report_unit_hour),
                    minuteUnit = stringResource(Res.string.report_unit_minute),
                ),
                style = MaterialTheme.typography.bodyHighlight.copy(fontWeight = FontWeight.Bold),
                color = onBackground
            )
        }
    }
}
