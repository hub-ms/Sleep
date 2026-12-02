package com.soundsleeper.app.ui.component

import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.soundsleeper.app.resources.Res
import com.soundsleeper.app.resources.report_score_excellent
import com.soundsleeper.app.resources.report_score_fair
import com.soundsleeper.app.resources.report_score_good
import com.soundsleeper.app.resources.report_score_poor
import com.soundsleeper.app.resources.report_unit_point
import com.soundsleeper.app.ui.theme.SleepTheme
import com.soundsleeper.app.ui.theme.bodyHighlight
import com.soundsleeper.app.ui.theme.caption
import com.soundsleeper.app.ui.theme.getColorForScore
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt
import com.soundsleeper.app.ui.theme.SleepTheme.onBackground

/** 점수 구간별 한 줄 설명. [getColorForScore]와 같은 경계값을 쓴다. */
@Composable
private fun scoreDescription(score: Int): String = when {
    score >= 81 -> stringResource(Res.string.report_score_excellent)
    score >= 61 -> stringResource(Res.string.report_score_good)
    score >= 41 -> stringResource(Res.string.report_score_fair)
    else -> stringResource(Res.string.report_score_poor)
}

/**
 * 수면 점수를 반원 도넛 게이지로 보여준다. 아래 한 줄 설명(점수 구간 문구)까지 함께 그린다.
 *
 * [SleepStageDonut]은 풀서클·멀티슬라이스·비애니메이션이라 모양과 목적이 달라 그대로
 * 재사용할 수 없었다 — 여기는 단일 값(점수)의 진행도를 반원에 애니메이션으로 채운다.
 */
@Composable
fun SleepScoreHalfDonut(
    score: Int,
    modifier: Modifier = Modifier,
    diameter: Dp = 160.dp,
    strokeWidth: Dp = 16.dp,
) {
    val trackColor = onBackground.copy(alpha = 0.15f)
    // 처음 보일 때도 0에서 점수 위치까지 채워지며 올라간다(예전 animateFloatAsState 는 첫 값에서 시작해
    // 처음엔 이미 다 찬 채로 나타났다). 날짜를 바꾸면 지금 값에서 새 점수로 이어서 움직인다.
    val animatable = remember { Animatable(0f) }
    LaunchedEffect(score) {
        animatable.animateTo(score.toFloat().coerceIn(0f, 100f), tween(durationMillis = 900, easing = FastOutSlowInEasing))
    }
    val animatedScore = animatable.value
    // 🎨 UI/UX 개편: "날짜 바뀔 때 점수 비율만큼 애니메이션" — 호(弧) 길이는 이미
    // animatedScore로 애니메이션됐지만, 색과 가운데 숫자는 원시 score를 써서 즉시
    // 바뀌어 버렸다(색만 먼저 바뀌고 길이는 뒤늦게 따라오는 것처럼 보임). 셋 다
    // animatedScore 기준으로 맞춰 함께 움직이게 한다.
    val animatedScoreInt = animatedScore.roundToInt()
    val scoreColor = SleepTheme.score.getColorForScore(animatedScoreInt)
    val pointUnit = stringResource(Res.string.report_unit_point)

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // 반원만 보여주려고, 원 전체(diameter) 크기의 Canvas를 반 높이(diameter/2)짜리
        // Box 위쪽에 맞춰 두고 아래쪽 절반은 clipToBounds()로 잘라낸다.
        //
        // 🐛 버그 수정: 높이를 정확히 diameter/2로 잡으면 StrokeCap.Round의 둥근 끝이 그
        // 경계선 밑으로 살짝 튀어나온 채로 clipToBounds()에 평평하게 잘려, 반원 양 끝이
        // 둥글지 않고 직선으로 끊긴 것처럼 보였다. 선 두께의 절반만큼 더 내려서 캡이
        // 통째로 보이게 한다 — Canvas 위치는 그대로라 게이지 모양 자체는 바뀌지 않는다.
        Box(
            modifier = modifier.size(diameter, diameter / 2f + strokeWidth / 2f).clipToBounds(),
            contentAlignment = Alignment.TopCenter
        ) {
            Canvas(modifier = Modifier.size(diameter)) {
                val stroke = strokeWidth.toPx()
                val arcSize = Size(size.width - stroke, size.width - stroke)
                val arcTopLeft = Offset(stroke / 2f, stroke / 2f)
                drawArc(
                    color = trackColor,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                drawArc(
                    color = scoreColor,
                    startAngle = 180f,
                    sweepAngle = 180f * (animatedScore / 100f),
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
            Text(
                text = "$animatedScoreInt$pointUnit",
                style = MaterialTheme.typography.bodyHighlight.copy(fontWeight = FontWeight.Bold),
                color = onBackground,
                modifier = Modifier.padding(top = (diameter / 2.6f))
            )
        }
        Text(
            text = scoreDescription(animatedScoreInt),
            style = MaterialTheme.typography.caption,
            color = onBackground,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}
