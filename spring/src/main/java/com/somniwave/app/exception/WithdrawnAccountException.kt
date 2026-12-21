package com.somniwave.app.exception

import java.time.LocalDateTime

/**
 * 탈퇴한 계정의 상태. 앱은 이 값 하나로 어떤 안내를 띄울지 정한다.
 *
 * - [BLOCKED]: 탈퇴 후 7일 이내. 로그인·재가입 모두 불가.
 * - [RESTORABLE]: 7~30일. 계정을 되살릴 수 있다.
 * - [EXPIRED]: 30일이 지났다(영구 삭제 스케줄러가 아직 돌지 않음). 옛 계정은 지우고 새 계정으로 시작한다.
 */
enum class WithdrawnStatus { BLOCKED, RESTORABLE, EXPIRED }

/**
 * 탈퇴 처리된 계정으로 로그인을 시도했을 때.
 *
 * 탈퇴는 즉시 삭제가 아니라 유예 기간을 둔 soft delete 다. [status] 가 어느 구간인지 알려 주고,
 * [restorableUntil] 은 BLOCKED 면 다시 가입할 수 있는 시각, RESTORABLE 이면 복구할 수 있는 마지막 시각이다.
 *
 * 예전에는 이 검사 자체가 없어서 탈퇴한 계정도 토큰을 새로 받아 로그인에 성공했다.
 * 화면은 로그인 상태인데 정작 사용자 정보 API 는 전부 막혀 아무 기능도 동작하지 않았다.
 */
class WithdrawnAccountException(
    val restorableUntil: LocalDateTime?,
    val status: WithdrawnStatus,
    message: String = when (status) {
        WithdrawnStatus.BLOCKED -> "탈퇴 후 7일이 지나야 다시 가입할 수 있어요."
        WithdrawnStatus.RESTORABLE -> "탈퇴한 계정이에요. 계정을 다시 살려 볼까요?"
        WithdrawnStatus.EXPIRED -> "탈퇴 후 30일이 지나 계정이 삭제됐어요. 새 계정으로 시작해 주세요."
    }
) : RuntimeException(message) {
    val isRestorable: Boolean get() = status == WithdrawnStatus.RESTORABLE
}
