package com.soundsleeper.app.ui.onboarding

/**
 * 연속 탭을 세다가 [requiredTaps]번째에서 true 를 돌려준다.
 *
 * 직전 탭과의 간격이 [windowMillis]를 넘으면 처음부터 다시 센다. 목표 횟수에 닿으면 카운트를 0으로
 * 돌려서, 네 번째 탭이 곧바로 또 한 번 발동하지 않게 한다. 시간은 호출하는 쪽이 넘긴다(테스트용).
 */
class TripleTapDetector(
    private val windowMillis: Long = DEFAULT_WINDOW_MILLIS,
    private val requiredTaps: Int = 3,
) {
    private var count = 0
    private var lastTapAt = Long.MIN_VALUE

    /** 탭 하나를 기록한다. 이번 탭으로 목표 횟수가 채워졌으면 true. */
    fun onTap(nowMillis: Long): Boolean {
        val withinWindow = lastTapAt != Long.MIN_VALUE && nowMillis - lastTapAt <= windowMillis
        count = if (withinWindow) count + 1 else 1
        lastTapAt = nowMillis
        if (count >= requiredTaps) {
            reset()
            return true
        }
        return false
    }

    fun reset() {
        count = 0
        lastTapAt = Long.MIN_VALUE
    }

    companion object {
        const val DEFAULT_WINDOW_MILLIS = 600L
    }
}
