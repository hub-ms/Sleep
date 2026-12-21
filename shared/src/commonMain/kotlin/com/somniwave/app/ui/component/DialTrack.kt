package com.somniwave.app.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/** 가로로 돌리는 다이얼 모양의 값 선택기. */
@Composable
fun <T> DialTrack(
    fraction: Float,                        // 애니메이션 타겟이 될 현재 비율 (0f..1f)
    dotCount: Int,                          // 눈금 개수
    progressBrush: Brush,                   // 프로그레스 바 그라디언트
    trackColor: Color,                      // 기본 트랙 색상
    dotColor: Color,                        // 눈금 점 색상
    selectedItem: T,                        // 현재 선택된 실제 아이템 (비교용)
    onSelectItem: (T) -> Unit,              // 아이템이 변경되었을 때 콜백
    fractionToItem: (Float) -> T,          // 중요: 터치 오프셋 비율(0f..1f)을 실제 T 아이템으로 바꾸는 변환 함수
    modifier: Modifier = Modifier,
    fillFromEnd: Boolean = false,           // 끝에서부터 채울지 여부 (스마트 알람 대응)
    handleContent: @Composable () -> Unit,
) {
    val handleSize = 32.dp
    val trackHeight = 24.dp
    val handleSizePx = with(LocalDensity.current) { handleSize.toPx() }

    var trackWidthPx by remember { mutableFloatStateOf(0f) }
    val travelRangePx = (trackWidthPx - handleSizePx).coerceAtLeast(1f)

    // 핸들이 부드럽게 따라오도록 외부 fraction 주입에 애니메이션 적용
    val displayFraction by animateFloatAsState(targetValue = fraction, label = "dialTrackFraction")
    val clampedFraction = displayFraction.coerceIn(0f, 1f)

    // 사용자의 터치(X 좌표) 정보를 수치 비율로 바꾼 뒤 아이템으로 변환해 콜백 실행
    fun applyFromX(x: Float) {
        val calculatedFraction = ((x - handleSizePx / 2f) / travelRangePx).coerceIn(0f, 1f)
        val targetItem = fractionToItem(calculatedFraction)

        // selectedItem 은 외부 상태와 동기화되지만 pointerInput 은 드래그 도중 재시작하지 않는다.
        // 따라서 클로저에 캡처된 selectedItem 은 오래된 값일 수 있으므로, 실제 입력은 항상 전달한다.
        onSelectItem(targetItem)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(handleSize)
            .onSizeChanged { trackWidthPx = it.width.toFloat() }
            .pointerInput(travelRangePx) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        applyFromX(change.position.x)
                    }
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val travel = maxWidth - handleSize

        // [트랙 영역]
        Box(
            modifier = Modifier.fillMaxWidth().height(handleSize),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(trackHeight)
                    .clip(RoundedCornerShape(50.dp))
                    .background(trackColor)
            ) {
                if (dotCount > 0) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = handleSize / 2)) {
                        val spacing = size.width / dotCount
                        for (i in 0..dotCount) {
                            drawCircle(
                                color = dotColor,
                                radius = 1.5.dp.toPx(),
                                center = Offset(i * spacing, size.height / 2),
                            )
                        }
                    }
                }
            }
            // 채워지는 프로그레스바 영역
            Box(
                modifier = Modifier
                    .align(if (fillFromEnd) Alignment.CenterEnd else Alignment.CenterStart)
                    .fillMaxWidth(if (fillFromEnd) 1f - clampedFraction else clampedFraction)
                    .height(trackHeight)
                    .clip(RoundedCornerShape(50.dp))
                    .background(progressBrush)
            )
        }

        // [핸들 영역]
        Box(
            modifier = Modifier
                .offset(x = travel * clampedFraction)
                .height(handleSize),
            contentAlignment = Alignment.Center,
        ) {
            handleContent()
        }
    }
}
