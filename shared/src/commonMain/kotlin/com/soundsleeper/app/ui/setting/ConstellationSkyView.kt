@file:OptIn(ExperimentalStdlibApi::class)

package com.soundsleeper.app.ui.setting

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.soundsleeper.app.domain.model.CompletedConstellation
import com.soundsleeper.app.domain.model.ConstellationDefinition
import com.soundsleeper.app.domain.model.ProgressRules
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.progress_completed_constellation_cycle_format
import com.soundsleeper.app.resources.progress_completed_constellations_format
import com.soundsleeper.app.resources.progress_streak_none
import com.soundsleeper.app.resources.progress_streak_title
import com.soundsleeper.app.ui.theme.SleepTheme.onBackground
import com.soundsleeper.app.ui.theme.SleepTheme.secondary
import com.soundsleeper.app.ui.theme.SleepTheme.surface
import com.soundsleeper.app.ui.theme.caption
import org.jetbrains.compose.resources.stringResource

/**
 * 지금 도전 중인 별자리를 그린다. 별은 [ConstellationDefinition.starPositions] 순서대로 채워지고,
 * 두 별이 모두 채워졌을 때만 [ConstellationDefinition.connections]의 선이 이어진다.
 *
 * 천문학적으로 정확한 별자리도가 아니라 장식용 스타일화다 — ConstellationDefinition 주석 참고.
 */
@Composable
fun ConstellationSkyView(
    definition: ConstellationDefinition,
    starsFilled: Int,
    modifier: Modifier = Modifier,
) {
    // 테마 색은 @Composable 컨텍스트에서만 읽을 수 있어 Canvas의 DrawScope 람다(비-@Composable)
    // 밖에서 먼저 값으로 꺼내 둔다.
    val starColor = secondary
    val lineColor = onBackground.copy(alpha = 0.35f)
    val unfilledColor = onBackground.copy(alpha = 0.18f)

    Canvas(modifier = modifier) {
        val positions = definition.starPositions.map { Offset(it.x * size.width, it.y * size.height) }
        val filledRadius = size.minDimension * 0.045f
        val unfilledRadius = size.minDimension * 0.03f

        definition.connections.forEach { (from, to) ->
            if (from < starsFilled && to < starsFilled) {
                drawLine(
                    color = lineColor,
                    start = positions[from],
                    end = positions[to],
                    strokeWidth = size.minDimension * 0.01f,
                )
            }
        }

        positions.forEachIndexed { index, point ->
            if (index < starsFilled) {
                // 채워진 별은 바깥쪽에 은은한 광채(더 크고 흐린 원)를 한 번 더 깔아 "빛나는" 느낌을 준다.
                drawCircle(color = starColor.copy(alpha = 0.25f), radius = filledRadius * 2.2f, center = point)
                drawCircle(color = starColor, radius = filledRadius, center = point)
            } else {
                drawCircle(
                    color = unfilledColor,
                    radius = unfilledRadius,
                    center = point,
                    style = Stroke(width = size.minDimension * 0.008f),
                )
            }
        }
    }
}

/** 계정/홈 화면에서 쓰는 밤하늘 별자리 카드 — 예전 LevelProgressCard(레벨/XP)를 대체한다. */
@Composable
fun ConstellationProgressCard(
    totalStars: Int,
    streakDays: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
) {
    val sky = remember(totalStars) { ProgressRules.constellationProgressFor(totalStars) }

    SettingCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(8.dp)
                .clickable { onClick() },
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(sky.current.nameRes),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = if (streakDays > 0) {
                    stringResource(Res.string.progress_streak_title, streakDays)
                } else {
                    stringResource(Res.string.progress_streak_none)
                },
                style = MaterialTheme.typography.caption,
                color = onBackground.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            if (sky.completed.isNotEmpty()) {
                Text(
                    text = stringResource(Res.string.progress_completed_constellations_format, sky.completed.size),
                    style = MaterialTheme.typography.caption,
                    color = onBackground.copy(alpha = 0.7f),
                )
                CompletedConstellationsRow(sky.completed)
            }
            ConstellationSkyView(
                definition = sky.current,
                starsFilled = sky.starsFilled,
                modifier = Modifier.fillMaxWidth().height(90.dp),
            )
        }
    }
}

/** 지금까지 완성한 별자리들을 최신 순으로 가로 스크롤로 보여준다 — "나의 밤하늘" 수집 목록. */
@Composable
private fun CompletedConstellationsRow(completed: List<CompletedConstellation>) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(completed.reversed()) { item ->
            Surface(
                shape = RoundedCornerShape(50.dp),
                color = surface,
            ) {
                Text(
                    text = if (item.cycleNumber > 1) {
                        stringResource(
                            Res.string.progress_completed_constellation_cycle_format,
                            stringResource(item.definition.nameRes),
                            item.cycleNumber,
                        )
                    } else {
                        stringResource(item.definition.nameRes)
                    },
                    style = MaterialTheme.typography.caption,
                    color = onBackground,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}
