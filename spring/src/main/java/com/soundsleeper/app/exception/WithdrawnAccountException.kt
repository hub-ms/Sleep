package com.soundsleeper.app.exception

import java.time.LocalDateTime

/**
 * 탈퇴 처리된 계정으로 로그인을 시도했을 때.
 *
 * 탈퇴는 즉시 삭제가 아니라 [java.time.LocalDateTime] 기준 유예 기간을 둔 soft delete 라서,
 * 탈퇴 후 7일까지는 재가입을 막고(isRestorable=false, [restorableUntil]=다시 가입할 수 있는 시각),
 * 7~30일에는 되살릴 수 있다(isRestorable=true, [restorableUntil]=복구 가능한 마지막 시각).
 * 앱은 이 둘로 "복구할까요?"를 물을지 "○일부터 다시 가입할 수 있어요"를 안내할지 정한다.
 *
 * 예전에는 이 검사 자체가 없어서 탈퇴한 계정도 토큰을 새로 받아 로그인에 성공했다.
 * 화면은 로그인 상태인데 정작 사용자 정보 API 는 전부 막혀 아무 기능도 동작하지 않았다.
 */
class WithdrawnAccountException(
    val restorableUntil: LocalDateTime?,
    val isRestorable: Boolean = restorableUntil != null,
    message: String = if (isRestorable) {
        "탈퇴한 계정이에요. 계정을 다시 살려 볼까요?"
    } else {
        "탈퇴 후 7일이 지나야 다시 가입할 수 있어요."
    }
) : RuntimeException(message)
