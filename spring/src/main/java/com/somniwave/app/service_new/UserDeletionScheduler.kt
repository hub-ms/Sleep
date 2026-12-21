package com.somniwave.app.service_new

import com.somniwave.app.config.PricingProperties
import com.somniwave.app.repository_new.EarlyBirdDeviceJpaRepository
import com.somniwave.app.repository_new.SleepSessionSyncJpaRepository
import com.somniwave.app.repository_new.SubscriptionJpaRepository
import com.somniwave.app.repository_new.UserJpaRepository
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionOperations
import java.time.LocalDateTime

/**
 * 개인정보 파기 작업(개인정보처리방침 제4조·제9조). 매일 새벽 3시, 그리고 서버가 뜰 때 한 번 돈다.
 *
 * 1. 탈퇴 후 [WithdrawalPolicy.RETENTION_DAYS]일(복구 가능 기간)이 지난 계정과 서버에 백업된 수면 기록을 지운다.
 * 2. 계정이 삭제된 뒤에도 보관하던 결제 기록(구독 내역)을 [WithdrawalPolicy.PAYMENT_RECORD_RETENTION_YEARS]년이
 *    지나면 지운다.
 * 3. 얼리버드 혜택 제공을 끝냈으면([PricingProperties.earlyBirdEnabled] = false) 기기 식별값 해시를 모두 지운다.
 *
 * Cloud Run 은 요청이 없으면 인스턴스를 내리므로 새벽 3시 작업을 놓칠 수 있다. 그래서 기동 때도 같은 작업을
 * 돌린다. 모든 단계는 여러 번 돌아도 결과가 같다.
 *
 * 계정은 한 명씩 따로 트랜잭션으로 지운다. 한 명이 실패해도(예: 남은 FK) 나머지는 계속 지운다.
 */
@Component
class UserDeletionScheduler(
    private val userJpaRepository: UserJpaRepository,
    private val sleepSessionSyncRepository: SleepSessionSyncJpaRepository,
    private val subscriptionRepository: SubscriptionJpaRepository,
    private val earlyBirdDeviceRepository: EarlyBirdDeviceJpaRepository,
    private val pricingProperties: PricingProperties,
    private val transactions: TransactionOperations,
    private val timeProvider: () -> LocalDateTime = { LocalDateTime.now() },
) {
    private val log = LoggerFactory.getLogger(UserDeletionScheduler::class.java)

    @Scheduled(cron = "\${withdrawal.deletion-cron:0 0 3 * * *}")
    fun runDaily() = purgeAll("daily")

    /** 기동 때 한 번. 실패해도 서버 기동은 막지 않는다. */
    @EventListener(ApplicationReadyEvent::class)
    fun runOnStartup() = purgeAll("startup")

    fun purgeAll(trigger: String) {
        log.info("[Purge] 개인정보 파기 작업 시작: trigger={}", trigger)
        runStep("expired-users") { deleteExpiredUsers() }
        runStep("payment-records") { deleteExpiredPaymentRecords() }
        runStep("early-bird-devices") { deleteEarlyBirdDevicesIfEnded() }
        log.info("[Purge] 개인정보 파기 작업 완료: trigger={}", trigger)
    }

    /** 복구 기간이 지난 탈퇴 계정과 서버 수면 백업을 지운다. 지운 계정 수를 돌려준다. */
    fun deleteExpiredUsers(): Int {
        val now = timeProvider()
        val targets = userJpaRepository.findAllByIsDeletedTrueAndDeletedAtBefore(
            now.minus(WithdrawalPolicy.retention)
        )
        if (targets.isEmpty()) {
            log.info("[Purge] 영구 삭제할 탈퇴 계정이 없습니다.")
            return 0
        }

        var deleted = 0
        targets.forEach { user ->
            try {
                transactions.executeWithoutResult {
                    sleepSessionSyncRepository.deleteAllByUserId(user.userId)
                    // 트랜잭션 안에서 다시 읽어 지워야 social_info 등 cascade 가 같은 영속성 컨텍스트에서 처리된다.
                    userJpaRepository.deleteById(user.userId)
                }
                deleted++
            } catch (e: Exception) {
                log.error("[Purge] 계정 영구 삭제 실패(다음 실행에 다시 시도): userId={}, message={}", user.userId, e.message)
            }
        }
        log.info("[Purge] 탈퇴 계정 영구 삭제: {}/{}명", deleted, targets.size)
        return deleted
    }

    /** 계정이 삭제된 뒤 보존 기간이 지난 결제 기록을 지운다. */
    fun deleteExpiredPaymentRecords(): Int {
        val cutoff = timeProvider().minusYears(WithdrawalPolicy.PAYMENT_RECORD_RETENTION_YEARS)
        val deleted = transactions.execute { subscriptionRepository.deleteRecordsOfDeletedUsersBefore(cutoff) } ?: 0
        log.info("[Purge] 보존 기간이 지난 결제 기록 삭제: {}건 (기준 {})", deleted, cutoff)
        return deleted
    }

    /** 얼리버드 혜택 제공을 끝냈으면 기기 식별값 해시를 모두 지운다. */
    fun deleteEarlyBirdDevicesIfEnded(): Long {
        if (pricingProperties.earlyBirdEnabled) return 0
        val count = earlyBirdDeviceRepository.count()
        if (count == 0L) return 0
        transactions.executeWithoutResult { earlyBirdDeviceRepository.deleteAllInBatch() }
        log.info("[Purge] 얼리버드 종료: 기기 식별값 해시 {}건 삭제", count)
        return count
    }

    private fun runStep(name: String, block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            log.error("[Purge] 단계 실패: step={}, message={}", name, e.message, e)
        }
    }
}
