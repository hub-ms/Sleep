package com.somniwave.app.service_new

import com.somniwave.app.repository_new.SubscriptionJpaRepository
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

/**
 * 결제 직후 네트워크 오류로 Google Play acknowledge 호출이 실패한 구매를 재시도한다.
 * pending 상태를 DB에 유지하므로 앱 종료나 서버 재시작 뒤에도 작업이 유실되지 않는다.
 */
@Component
class SubscriptionAcknowledgementRetryJob(
    private val subscriptionRepository: SubscriptionJpaRepository,
    private val googlePlayBillingService: GooglePlayBillingService,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Scheduled(fixedDelayString = "\${billing.acknowledgement-retry-ms:60000}")
    @Transactional
    fun retryPendingAcknowledgements() {
        subscriptionRepository.findAllByAcknowledgementPendingTrue().forEach { subscription ->
            runCatching {
                googlePlayBillingService.acknowledgePurchase(
                    subscription.productId,
                    subscription.purchaseToken,
                )
            }.onSuccess {
                subscription.acknowledgementPending = false
                subscription.updatedAt = LocalDateTime.now()
                subscriptionRepository.save(subscription)
                log.info("Play 구매 승인 재시도 성공: userId={}, token={}",
                    subscription.userId, maskToken(subscription.purchaseToken))
            }.onFailure {
                log.warn("Play 구매 승인 재시도 실패: userId={}, token={}, reason={}",
                    subscription.userId, maskToken(subscription.purchaseToken), it.message)
            }
        }
    }
}
