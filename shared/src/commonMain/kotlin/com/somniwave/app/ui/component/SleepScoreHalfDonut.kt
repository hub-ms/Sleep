package com.somniwave.app.ui.component

import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.alpha
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.somniwave.app.resources.Res
import com.somniwave.app.resources.report_score_excellent
import com.somniwave.app.resources.report_score_fair
import com.somniwave.app.resources.report_score_good
import com.somniwave.app.resources.report_score_poor
import com.somniwave.app.resources.report_unit_point
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.body
import com.somniwave.app.ui.theme.caption
import com.somniwave.app.ui.theme.display
import org.jetbrains.compose.resources.stringResource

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
    strokeWidth: Dp = SleepDonutStrokeWidth,
) {
    // 처음 보일 때도 0에서 점수 위치까지 채워지며 올라간다(예전 animateFloatAsState 는 첫 값에서 시작해
    // 처음엔 이미 다 찬 채로 나타났다). 날짜를 바꾸면 지금 값에서 새 점수로 이어서 움직인다.
    val animatable = remember { Animatable(0f) }
    // 가운데 숫자·설명은 호가 다 채워진 뒤에만 새 점수로 바뀐다(채워지는 동안 숫자가 돌아가지 않게).
    // 날짜를 바꿀 때 예전엔 글자를 곧바로 지웠다가 다시 띄워 깜빡였다. 이제는 이전 점수를 그대로 두었다가
    // 다 채워지면 새 점수로 크로스페이드한다. 처음 나타날 때만(이전 점수 없음) 채워진 뒤 페이드인한다.
    var shownScore by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(score) {
        animatable.animateTo(score.toFloat().coerceIn(0f, 100f), tween(durationMillis = 900, easing = FastOutSlowInEasing))
        shownScore = score.coerceIn(0, 100)
    }
    val textAlpha by animateFloatAsState(
        targetValue = if (shownScore != null) 1f else 0f,
        animationSpec = tween(durationMillis = 250),
        label = "scoreTextAlpha",
    )
    val finalScore = score.coerceIn(0, 100)
    val animatedScore = animatable.value
    // 점수 호는 secondary, 그 밑에 같은 두께의 반원 배경 트랙을 깔아 "100점 중 어디까지"가 보이게 한다.
    // 같은 호를 blur 로 한 번 더 깔아 은은하게 빛나 보이게 한다(Android 12 미만은 blur 없이 그려진다).
    val scoreColor = SleepTheme.secondary
    val trackColor = SleepTheme.secondary.copy(alpha = 0.15f)
    val pointUnit = stringResource(Res.string.report_unit_point)
    // blur 가 호 양 끝 아래로 번지는 만큼 자르는 경계를 내린다.
    // 번짐은 반경의 약 2배까지 퍼진다. 그만큼 사방에 여백을 둬야 잘라내는 상자 가장자리에서 직선으로 끊기지 않는다.
    val glowRoom = GLOW_BLUR_RADIUS * 2

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // 반원만 보여주려고, 원 전체(diameter) 크기의 Canvas를 반 높이짜리 Box 위쪽에 맞춰 두고
        // 아래쪽 절반은 clipToBounds()로 잘라낸다. 선 두께의 절반만큼 더 내려 둥근 캡을 통째로 보인다.
        //
        // 🐛 버그 수정: 예전엔 점수 글자까지 이 잘리는 Box 안에 있어서 display 글자(행간 44sp)의
        // 아랫부분이 잘렸다. 바깥 Box 는 자르지 않고 글자 높이만큼 늘리고, Canvas 만 안쪽 Box 에서 자른다.
        Box(
            modifier = modifier.width(diameter + glowRoom * 2),
            contentAlignment = Alignment.TopCenter
        ) {
            // 예전에는 자르는 상자가 호와 같은 폭이라 왼쪽·위·오른쪽 번짐이 상자 가장자리에서 직선으로 잘렸다.
            // 상자를 사방 glowRoom 만큼 키우고 호는 그 안쪽에 그린다. 아래쪽만 반원 아래를 가리려고 자른다.
            Box(
                modifier = Modifier
                    .size(diameter + glowRoom * 2, glowRoom + diameter / 2f + strokeWidth / 2f + glowRoom)
                    .clipToBounds(),
                contentAlignment = Alignment.TopCenter
            ) {
                Canvas(
                    modifier = Modifier
                        .padding(top = glowRoom)
                        .size(diameter)
                        .blur(GLOW_BLUR_RADIUS, BlurredEdgeTreatment.Unbounded)
                ) {
                    val stroke = strokeWidth.toPx()
                    drawArc(
                        color = scoreColor.copy(alpha = 0.45f),
                        startAngle = 180f,
                        sweepAngle = 180f * (animatedScore / 100f),
                        useCenter = false,
                        topLeft = Offset(stroke / 2f, stroke / 2f),
                        size = Size(size.width - stroke, size.width - stroke),
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                }
                Canvas(modifier = Modifier.padding(top = glowRoom).size(diameter)) {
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
            }
            Row(
                verticalAlignment = Alignment.Bottom,
                // 자리는 늘 차지해(alpha 로만 숨김) 나타날 때 레이아웃이 밀리지 않는다.
                modifier = Modifier.padding(top = glowRoom + (diameter / 2.6f)).alpha(textAlpha),
            ) {
                Text(
                    text = (shownScore ?: finalScore).toString(),
                    style = MaterialTheme.typography.display,
                    color = SleepTheme.textPrimary,
                )
                Text(
                    text = pointUnit,
                    style = MaterialTheme.typography.body,
                    color = SleepTheme.textPrimary,
                    modifier = Modifier.padding(start = 2.dp, bottom = 6.dp),
                )
            }
        }
        Text(
            text = scoreDescription(shownScore ?: finalScore),
            style = MaterialTheme.typography.caption,
            color = SleepTheme.textSecondary,
            modifier = Modifier.padding(top = 4.dp).alpha(textAlpha)
        )
    }
}

/** 점수 호 뒤에 까는 번짐 반경. */
private val GLOW_BLUR_RADIUS = 6.dp
