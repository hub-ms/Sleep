package com.somniwave.app.ui.paywall

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.somniwave.app.domain.model.EarlyBirdOffer
import kotlinx.coroutines.delay
import kotlin.time.Clock

/** 남은 시간을 `HH:MM:SS` 로. 음수는 00:00:00. 24시간 창이라 시는 두 자리면 충분하다. */
fun formatCountdown(remainingMillis: Long): String {
    val totalSeconds = (remainingMillis.coerceAtLeast(0L) + 999L) / 1000L
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    fun two(v: Long) = v.toString().padStart(2, '0')
    return "${two(h)}:${two(m)}:${two(s)}"
}

/**
 * [offer] 의 남은 시간(ms)을 1초마다 갱신해 돌려준다. 0 이 되는 순간 [onExpired] 를 한 번 부른다 —
 * 호출한 화면은 배너를 내리고 페이월을 정가로 다시 읽는다.
 */
@Composable
fun rememberEarlyBirdRemaining(offer: EarlyBirdOffer, onExpired: () -> Unit): Long {
    val now = { Clock.System.now().toEpochMilliseconds() }
    var remaining by remember(offer) { mutableLongStateOf(offer.remainingMillis(now())) }
    val expired by rememberUpdatedState(onExpired)
    LaunchedEffect(offer) {
        while (true) {
            remaining = offer.remainingMillis(now())
            if (remaining <= 0L) {
                expired()
                break
            }
            // 초 경계에 맞춰 깨워 표시가 건너뛰지 않게 한다.
            delay((remaining % 1000L).takeIf { it > 0L } ?: 1000L)
        }
    }
    return remaining
}
