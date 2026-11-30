package com.soundsleeper.app.util

/**
 * "1.2.10" 같은 점 구분 버전 비교. 숫자 단위로 비교하므로 "1.10.0" 이 "1.9.0" 보다 크다.
 * "-debug", "+build" 같은 접미사는 무시하고, 숫자가 아닌 조각은 0으로 본다. 길이가 다르면 빈 자리를 0으로 채운다.
 */
object AppVersion {
    /** [latest] 가 [current] 보다 **엄격히** 새 버전이면 true. 둘 중 하나라도 비어 있으면 false(업데이트 안내 안 함). */
    fun isUpdateAvailable(latest: String?, current: String): Boolean {
        if (latest.isNullOrBlank() || current.isBlank()) return false
        return compare(latest, current) > 0
    }

    /** a > b 면 양수, 같으면 0, 작으면 음수. */
    fun compare(a: String, b: String): Int {
        val left = parts(a)
        val right = parts(b)
        for (i in 0 until maxOf(left.size, right.size)) {
            val diff = left.getOrElse(i) { 0 }.compareTo(right.getOrElse(i) { 0 })
            if (diff != 0) return diff
        }
        return 0
    }

    private fun parts(version: String): List<Int> =
        version.trim()
            .removePrefix("v")
            .substringBefore('-')
            .substringBefore('+')
            .split('.')
            .map { it.toIntOrNull() ?: 0 }
}
