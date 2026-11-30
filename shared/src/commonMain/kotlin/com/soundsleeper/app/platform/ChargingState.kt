package com.soundsleeper.app.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State

/**
 * 배터리 상태. [levelPercent] 는 0~100, 알 수 없으면 null.
 * 충전기에 연결돼 있으면 [isCharging] 이 true 다(가득 차도 연결돼 있으면 true).
 */
data class BatteryStatus(
    val isCharging: Boolean = false,
    val levelPercent: Int? = null,
)

/**
 * 지금 배터리 상태. 충전기를 연결·해제하거나 잔량이 바뀌면 값이 바로 바뀐다.
 * 수면 측정 가이드가 배터리가 부족할 때 충전기 연결을 권장하는 데 쓴다.
 */
@Composable
expect fun rememberBatteryStatus(): State<BatteryStatus>
