package com.soundsleeper.app.platform

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable

/** 시스템 뒤로 가기를 [onBack]으로 가로챈다([enabled]일 때만). */
@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}
