package com.soundsleeper.app.util.qa

/**
 * QA 시나리오 검증용 구조화 로그. logcat 태그 `SomniQA` 로 한 줄씩 나간다.
 *
 * 출력 형식: `EVENT [시나리오ID ...] key=value key=value`
 *   예) `ALARM_FIRE [ALARM01-01 ALARM01-02 ...] path=primary scheduledAt=... deltaSec=3`
 * 테스터는 `adb logcat -s SomniQA | grep ALARM01-02` 처럼 시나리오 ID 로 바로 걸러 본다.
 *
 * [sink] 가 null 이면 아무것도 하지 않는다. Android 는 BuildConfig.QA_LOG 가 true 인 빌드
 * (debug, `-Pqa.log=true` 로 만든 내부 테스트 release)에서만 sink 를 연결한다.
 *
 * 민감정보 차단: 키 이름에 token/email/password/secret/authorization/cookie/code 가 들어가면 키째 버리고,
 * 값이 JWT·이메일처럼 생겼으면 `***` 로 바꾼다. 호출부에는 ID·개수·상태·시각·enum 만 넘긴다.
 */
object QaLog {
    const val TAG = "SomniQA"
    private const val MAX_LINE = 4000

    var sink: ((String) -> Unit)? = null

    val isEnabled: Boolean get() = sink != null

    fun log(event: QaEvent, vararg fields: Pair<String, Any?>) {
        val out = sink ?: return
        out(format(event, *fields))
    }

    /** sink 와 무관하게 문자열만 만든다(테스트용). */
    fun format(event: QaEvent, vararg fields: Pair<String, Any?>): String {
        val sb = StringBuilder(event.name)
        sb.append(" [").append(event.scenarioIds.joinToString(" ")).append(']')
        for ((key, value) in fields) {
            if (isSensitiveKey(key)) continue
            sb.append(' ').append(key).append('=').append(sanitize(value))
        }
        return if (sb.length > MAX_LINE) sb.substring(0, MAX_LINE) else sb.toString()
    }

    private val SENSITIVE_KEY = Regex("token|email|password|secret|authorization|cookie|code|credential", RegexOption.IGNORE_CASE)
    private val JWT = Regex("eyJ[A-Za-z0-9_-]{5,}\\.[A-Za-z0-9_-]{5,}(\\.[A-Za-z0-9_-]*)?")
    private val EMAIL = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val BEARER = Regex("Bearer\\s+\\S+", RegexOption.IGNORE_CASE)

    // "statusCode" 같은 HTTP 상태 키는 막지 않는다.
    private val ALLOWED_KEYS = setOf("status", "statusCode", "errorCode", "versionCode")

    internal fun isSensitiveKey(key: String): Boolean = key !in ALLOWED_KEYS && SENSITIVE_KEY.containsMatchIn(key)

    internal fun sanitize(value: Any?): String {
        val raw = when (value) {
            null -> "null"
            is Collection<*> -> value.joinToString(",")
            is Array<*> -> value.joinToString(",")
            else -> value.toString()
        }
        val masked = raw
            .replace(BEARER, "***")
            .replace(JWT, "***")
            .replace(EMAIL, "***")
        // 공백이 섞인 값은 key=value 파싱이 깨지지 않게 따옴표로 감싼다.
        val oneLine = masked.replace('\n', ' ').replace('\r', ' ')
        return if (oneLine.contains(' ')) "\"$oneLine\"" else oneLine
    }
}
