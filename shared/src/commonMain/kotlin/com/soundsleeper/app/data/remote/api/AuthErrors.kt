package com.soundsleeper.app.data.remote.api

class LastAuthMethodError(
    message: String = "마지막 로그인 수단은 해제할 수 없습니다."
) : Exception(message)
/**
 * 탈퇴 처리된 계정으로 로그인하려 했을 때(서버 410).
 *
 * 예전에는 서버 메시지 문자열을 그대로 화면에 띄우고, 복구 가능 여부도
 * `message.contains("복구")`로 추론했다. 로케일이 바뀌면 그 추론이 깨지고, 애초에
 * 서버가 내려준 건 JSON 본문이라 파싱하지 않으면 화면에 raw JSON이 그대로 보였다.
 * [isRestorable]/[restorableUntil]을 구조화된 값으로 들고 다녀 화면이 직접 현지화된
 * 문구를 구성하게 한다.
 */
class WithdrawnAccountError(
    message: String = "탈퇴한 계정입니다.",
    val isRestorable: Boolean = false,
    /** ISO-8601 형식의 유예 만료 시각(서버의 LocalDateTime 그대로, 타임존 정보 없음). */
    val restorableUntil: String? = null,
) : Exception(message)
