package com.soundsleeper.app.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember

/** jvm(테스트·데스크톱) 대상에는 배터리가 없다. 연결 안 됨·잔량 알 수 없음. */
@Composable
actual fun rememberBatteryStatus(): State<BatteryStatus> = remember { mutableStateOf(BatteryStatus()) }
