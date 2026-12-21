package com.somniwave.app.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.somniwave.app.ui.theme.IconSize
import com.somniwave.app.ui.theme.SleepTheme
import com.somniwave.app.ui.theme.caption
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun PillBadge(
    text: String,
    modifier: Modifier = Modifier,
    icon: Painter? = null,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(4.dp),
    containerColor: Color = SleepTheme.primaryContainer,
    contentColor: Color = SleepTheme.onPrimaryContainer,
    iconTint: Color = SleepTheme.primary,
    borderColor: Color = SleepTheme.primary,
    /** 누르고 있는 동안 반복 호출한다. 누르기를 유지하면 간격을 줄여 최대 속도까지 가속한다. */
    onLongPressRepeat: (() -> Unit)? = null,
) {
    val shape = CircleShape
    val border = BorderStroke(2.dp, borderColor)

    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier.padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.caption,
                color = contentColor,
            )
            if (icon != null) {
                Icon(
                    painter = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(IconSize.Default),
                )
            }
        }
    }

    val latestOnClick = rememberUpdatedState(onClick)
    val latestRepeat = rememberUpdatedState(onLongPressRepeat)
    if (onLongPressRepeat != null) {
        Surface(
            onClick = {},
            modifier = modifier.pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        var repeated = false
                        coroutineScope {
                            val repeatJob = launch {
                                delay(360)
                                repeated = true
                                var intervalMillis = 240L
                                while (true) {
                                    latestRepeat.value?.invoke()
                                    delay(intervalMillis)
                                    intervalMillis = (intervalMillis - 20L).coerceAtLeast(75L)
                                }
                            }
                            val released = tryAwaitRelease()
                            repeatJob.cancel()
                            if (released && !repeated) latestOnClick.value?.invoke()
                        }
                    }
                )
            },
            shape = shape,
            color = containerColor,
            border = border,
            content = content,
        )
    } else if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            color = containerColor,
            border = border,
            content = content,
        )
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = containerColor,
            border = border,
            content = content,
        )
    }
}
