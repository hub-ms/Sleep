package com.somniwave.app.service_new

import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.time.Duration
import java.time.LocalDateTime

/**
 * 탈퇴 후 계정 처리 기간.
 *
 * - 탈퇴 후 [REJOIN_BLOCK_DAYS]일 동안은 같은 소셜 계정으로 다시 가입·복구할 수 없다(어뷰징 방지).
 * - 그 뒤 [RETENTION_DAYS]일이 될 때까지는 "계정을 복구할까요?"를 물어 되살릴 수 있다.
 * - [RETENTION_DAYS]일이 지나면 영구 삭제 스케줄러가 계정과 서버 수면 기록을 지운다.
 *
 * 예전에는 재가입 금지가 끝나는 바로 그날 새벽 3시에 영구 삭제해서, 복구할 수 있는 시간이 몇 시간뿐이었다.
 */
object WithdrawalPolicy {
    const val REJOIN_BLOCK_DAYS = 7L
    const val RETENTION_DAYS = 30L

    /**
     * 실제로 쓰는 기간. 운영은 위 상수(7일·30일) 그대로다. 로컬·스테이징에서 탈퇴 흐름을 몇 분 만에
     * 확인하려고 [WithdrawalPolicyConfigurer] 가 `WITHDRAWAL_REJOIN_BLOCK`/`WITHDRAWAL_RETENTION` 환경변수로 줄일 수 있다.
     */
    @Volatile var rejoinBlock: Duration = Duration.ofDays(REJOIN_BLOCK_DAYS)
    @Volatile var retention: Duration = Duration.ofDays(RETENTION_DAYS)

    /** 계정 삭제 뒤에도 결제 기록(구독 내역)을 보관하는 기간. 전자상거래법상 대금결제 기록 5년. */
    const val PAYMENT_RECORD_RETENTION_YEARS = 5L

    /** 재가입·복구가 가능해지는 시각. */
    fun rejoinAvailableAt(deletedAt: LocalDateTime): LocalDateTime = deletedAt.plus(rejoinBlock)

    /** 복구할 수 있는 마지막 시각(이후 영구 삭제 대상). */
    fun restorableUntil(deletedAt: LocalDateTime): LocalDateTime = deletedAt.plus(retention)
}

/**
 * 설정값으로 [WithdrawalPolicy] 기간을 덮어쓴다. 값이 없으면 운영 기본값(7일·30일)을 둔다.
 * 예) 압축 테스트: WITHDRAWAL_REJOIN_BLOCK=2m, WITHDRAWAL_RETENTION=5m, WITHDRAWAL_DELETION_CRON="0 * * * * *"
 */
@Component
class WithdrawalPolicyConfigurer(
    @Value("\${withdrawal.rejoin-block:7d}") rejoinBlock: Duration,
    @Value("\${withdrawal.retention:30d}") retention: Duration,
) {
    init {
        require(!rejoinBlock.isNegative && retention > rejoinBlock) { "withdrawal.retention 은 rejoin-block 보다 길어야 합니다." }
        WithdrawalPolicy.rejoinBlock = rejoinBlock
        WithdrawalPolicy.retention = retention
        if (rejoinBlock != Duration.ofDays(WithdrawalPolicy.REJOIN_BLOCK_DAYS) ||
            retention != Duration.ofDays(WithdrawalPolicy.RETENTION_DAYS)
        ) {
            org.slf4j.LoggerFactory.getLogger(WithdrawalPolicyConfigurer::class.java)
                .warn("[Withdrawal] 테스트용 기간 사용 중: rejoinBlock={}, retention={}", rejoinBlock, retention)
        }
    }
}
