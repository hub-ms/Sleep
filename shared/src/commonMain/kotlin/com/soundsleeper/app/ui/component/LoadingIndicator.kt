package com.soundsleeper.app.ui.component

import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.soundsleeper.app.ui.theme.SleepTheme

/**
 * 화면마다 색/크기가 제각각이던 로딩 스피너를 한 스타일로 통일한다.
 * 버튼 안 인라인 스피너처럼 작게 써야 할 때는 [size]를 줄여서 쓴다. 기본색은
 * [SleepTheme.primary] — primary 색 버튼 위에 얹을 때처럼 대비가 필요하면 [color]를 넘긴다.
 */
@Composable
fun LoadingIndicator(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    color: Color = SleepTheme.primary,
) {
    CircularProgressIndicator(
        modifier = modifier.size(size),
        color = color,
    )
}
