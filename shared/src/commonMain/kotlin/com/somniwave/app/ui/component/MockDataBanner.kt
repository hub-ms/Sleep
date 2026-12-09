package com.somniwave.app.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.caption

/**
 * 실제 수면단계 모델이 없어 mock 데이터로 측정 중/완료됐을 때 띄우는 안내 배너.
 * `allow.mock.model.release`(내부테스트 전용)가 켜진 release 빌드에서만 나타날 수 있다 —
 * 이게 보이면 지금 리포트는 테스트용 가짜 데이터라는 뜻이다.
 */
@Composable
fun MockDataBanner(modifier: Modifier = Modifier) {
    Text(
        text = "⚠ 테스트용 가짜 수면 데이터입니다",
        modifier = modifier
            .fillMaxWidth()
            .background(SleepTheme.warning)
            .padding(vertical = 6.dp),
        // 12-09 페리윙클: warning 이 앰버 골드(#FBBF24)라 밝은 글자는 대비 1.4:1 → 어두운 onPrimary(10.9:1).
        color = SleepTheme.onPrimary,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.caption,
    )
}
