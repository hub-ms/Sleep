package com.soundsleeper.app.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.soundsleeper.app.ui.theme.SleepTheme.onBackground
import com.soundsleeper.app.ui.theme.SleepTheme.primary

/**
 * 설문형 화면(온보딩 설문, 수면 측정 가이드)이 함께 쓰는 진행 바.
 * 트랙을 따라 진행률만큼 색이 채워진다. 문항이 몇 개 남았는지보다 "얼마나 왔는지"가 더 잘 읽힌다.
 */
@Composable
fun SurveyProgress(currentPage: Int, pageCount: Int, modifier: Modifier = Modifier) {
    val fraction by animateFloatAsState(targetValue = (currentPage + 1) / pageCount.coerceAtLeast(1).toFloat())
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(onBackground.copy(alpha = 0.2f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .fillMaxHeight()
                .background(primary, RoundedCornerShape(3.dp))
        )
    }
}
