package com.somniwave.app.data.remote.api

/** 연결된 로그인 수단이 하나뿐이라 해제를 거절당했을 때(서버 409). */
class LastAuthMethodError(
    message: String = "마지막 로그인 수단은 해제할 수 없어요."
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
    message: String = "탈퇴한 계정이에요.",
    val isRestorable: Boolean = false,
    /** ISO-8601 형식의 시각. 새 서버는 오프셋을 붙이고 예전 서버는 붙이지 않는다. */
    val restorableUntil: String? = null,
    /** 서버가 알려 준 탈퇴 구간(BLOCKED / RESTORABLE / EXPIRED). 예전 서버는 null. */
    val status: String? = null,
    /** 410 본문을 읽었는지. false 면 어느 구간인지 모르므로 다이얼로그 대신 일반 안내를 띄운다. */
    val bodyParsed: Boolean = true,
) : Exception(message)


/**
 * 서버가 성공이 아닌 상태코드로 답했을 때. 화면이 원인(로그인 만료·서버 오류)을 나눠 안내할 수
 * 있도록 상태코드를 값으로 들고 다닌다([com.somniwave.app.util.classifyFailure]).
 */
class ApiHttpException(
    val status: Int,
    message: String,
    /** 서버가 본문에 실어 보낸 오류 코드(예: [REVIEWER_READ_ONLY_CODE]). 없으면 null. */
    val code: String? = null,
) : Exception(message)

/** 심사관 계정이 막힌 쓰기 기능을 불렀을 때 서버가 403 본문에 싣는 코드(ReviewerReadOnlyFilter). */
const val REVIEWER_READ_ONLY_CODE = "REVIEWER_READ_ONLY"

/** 403 본문이 `{"code":"REVIEWER_READ_ONLY"}` 이면 그 코드를, 아니면 null 을 돌려준다. */
fun reviewerReadOnlyCodeOrNull(status: Int, body: String): String? =
    REVIEWER_READ_ONLY_CODE.takeIf { status == 403 && body.contains("\"$it\"") }
