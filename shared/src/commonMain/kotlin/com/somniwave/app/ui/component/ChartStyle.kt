package com.somniwave.app.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.unit.dp
import com.somniwave.app.ui.theme.SleepTheme

/**
 * 리포트 그래프 공통 선 스타일(12-08 통일).
 * 예전에는 그래프마다 가로선이 1dp·1px, 색도 제각각이었고, 점수 평균선만 회색 10/8 점선이었다.
 */
object ChartStyle {
    /** 눈금 가로선 색. */
    val gridColor: Color
        @Composable get() = SleepTheme.textTertiary.copy(alpha = 0.4f)

    /** 눈금 가로선 굵기. */
    val gridStroke = 1.dp

    /** 평균선 굵기(수면시간 그래프의 평균 취침·기상선과 같다). */
    val averageStroke = 2.dp

    /** 평균선 점선 간격(px). 수면시간 그래프의 평균선과 같은 6/6. */
    val averageDash: PathEffect get() = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
}
