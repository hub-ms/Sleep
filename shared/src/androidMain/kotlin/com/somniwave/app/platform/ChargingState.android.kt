package com.somniwave.app.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

/**
 * `ACTION_BATTERY_CHANGED` 는 sticky 방송이다. 리시버를 등록하는 순간 마지막 값을 돌려주므로
 * 초기값을 따로 조회할 필요가 없고, 이후 연결·해제도 같은 방송으로 들어온다.
 * (`ACTION_POWER_CONNECTED` 만 들으면 화면에 들어오기 전부터 꽂혀 있던 경우를 놓친다.)
 * 같은 방송에 잔량(`EXTRA_LEVEL`/`EXTRA_SCALE`)도 들어 있다.
 */
@Composable
actual fun rememberBatteryStatus(): State<BatteryStatus> {
    val context = LocalContext.current
    val state = remember { mutableStateOf(BatteryStatus()) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                state.value = intent.toBatteryStatus()
            }
        }
        // 시스템 방송은 RECEIVER_NOT_EXPORTED 로 등록해도 전달된다(Android 14+ 는 플래그가 필수).
        val sticky = ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        state.value = sticky.toBatteryStatus()
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    return state
}

/** 전원(AC·USB·무선·도크)에 연결돼 있으면 true. 배터리가 가득 차도 연결돼 있으면 true 다. */
private fun Intent?.isPluggedIn(): Boolean =
    (this?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0

/** 잔량을 0~100 퍼센트로. 값이 없거나 비정상이면 null. */
private fun Intent?.levelPercent(): Int? {
    val level = this?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = this?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    if (level < 0 || scale <= 0) return null
    return (level * 100 / scale).coerceIn(0, 100)
}

/** 측정 서비스의 저배터리 판정([AndroidTrackingManager])이 sticky ACTION_BATTERY_CHANGED 에 쓰는 같은 해석. */
internal fun Intent?.batteryLevelPercent(): Int? = levelPercent()
internal fun Intent?.isBatteryPluggedIn(): Boolean = isPluggedIn()

private fun Intent?.toBatteryStatus(): BatteryStatus =
    BatteryStatus(isCharging = isPluggedIn(), levelPercent = levelPercent())
