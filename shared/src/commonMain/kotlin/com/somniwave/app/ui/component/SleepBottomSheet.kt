package com.somniwave.app.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.somniwave.app.platform.PlatformBackHandler
import com.somniwave.app.ui.theme.SleepTheme
import kotlinx.coroutines.launch

/**
 * 앱 공통 바텀시트(배경색·드래그 핸들 통일).
 *
 * 시스템 뒤로가기는 시트가 **아래로 미끄러져 닫히게** 직접 처리한다. 기본 ModalBottomSheet 는
 * 안드로이드 예측형 뒤로가기(predictive back)를 따라 시트를 작게 줄였다가 닫아서, 시트가 쪼그라드는
 * 것처럼 보였다. 그래서 기본 뒤로가기 처리를 끄고([ModalBottomSheetProperties.shouldDismissOnBackPress]
 * = false), 시트 안에서 뒤로가기를 받아 `hide()`(아래로 내려가는 애니메이션) 후 [onDismissRequest] 를 부른다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepBottomSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(),
    handleAlpha: Float = 0.4f,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val hideThenDismiss: () -> Unit = {
        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismissRequest() }
    }
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = SleepTheme.surface,
        contentColor = SleepTheme.textPrimary,
        scrimColor = SleepTheme.scrim,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 12.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .background(SleepTheme.textPrimary.copy(alpha = handleAlpha), RoundedCornerShape(2.dp)),
            )
        },
    ) {
        PlatformBackHandler(enabled = true, onBack = hideThenDismiss)
        content()
    }
}
