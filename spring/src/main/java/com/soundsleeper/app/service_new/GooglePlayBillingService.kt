package com.soundsleeper.app.service_new

import com.google.api.client.googleapis.json.GoogleJsonResponseException
import com.google.api.services.androidpublisher.AndroidPublisher
import com.google.api.services.androidpublisher.model.SubscriptionPurchaseV2
import com.google.api.services.androidpublisher.model.SubscriptionPurchasesAcknowledgeRequest
import com.soundsleeper.app.config.GooglePlayProperties
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.ObjectProvider
import org.springframework.stereotype.Service
import java.io.IOException

// AndroidPublisher는 ObjectProvider로 지연 조회한다. 생성자에서 직접 주입받으면 컨트롤러 등
// 이 서비스에 의존하는 비지연(non-lazy) 싱글톤 빈들 때문에 Spring 컨텍스트 기동 시점에
// AndroidPublisher 빈이 즉시 만들어지고, service-account-key-path가 아직 없는 로컬 개발
// 환경에서는 서버 자체가 기동에 실패한다. ObjectProvider.getObject()는 실제로 결제 검증
// 기능이 호출되는 시점까지 그 생성을 미뤄준다.
//
// 빈을 만드는 쪽은 GooglePlayApiConfig 다. 오랫동안 그 @Configuration 이 저장소에 없어서
// 이 Provider 는 항상 비어 있었고, 아래 두 메서드는 어떤 환경에서도
// NoSuchBeanDefinitionException 으로 실패했다. 지금은 @Lazy 빈이라 기동은 그대로 가볍고,
// 키가 없으면 호출 시점에 무엇을 설정해야 하는지 적힌 예외가 난다.
@Service
class GooglePlayBillingService(
    private val androidPublisherProvider: ObjectProvider<AndroidPublisher>,
    private val props: GooglePlayProperties,
) {
    private val log = LoggerFactory.getLogger(GooglePlayBillingService::class.java)

    private val androidPublisher: AndroidPublisher
        get() = androidPublisherProvider.getObject()

    /** 구매 토큰의 구독 정보를 Play Developer API(v2)에서 조회한다. 일시적 오류는 재시도한다. */
    fun getSubscriptionPurchase(purchaseToken: String): SubscriptionPurchaseV2 =
        withRetry("getSubscriptionPurchase") {
            androidPublisher.purchases()
                .subscriptionsv2()
                .get(props.packageName, purchaseToken)
                .execute()
        }

    /** 구매를 확인(acknowledge)한다. 3일 안에 하지 않으면 Play가 자동 환불하므로 검증 직후 호출한다. */
    fun acknowledgePurchase(productId: String, purchaseToken: String) {
        withRetry("acknowledgePurchase") {
            androidPublisher.purchases()
                .subscriptions()
                .acknowledge(
                    props.packageName,
                    productId,
                    purchaseToken,
                    SubscriptionPurchasesAcknowledgeRequest()
                )
                .execute()
        }
    }

    // Google Play API 호출에 재시도가 전혀 없어서, Google 쪽 일시적 429/5xx나 네트워크
    // 끊김 한 번이면 정당한 구매도 그 자리에서 BillingException.InvalidToken으로 떨어졌다.
    // 재시도해도 소용없는 4xx(토큰 자체가 잘못됨 등)는 그대로 던지고, 네트워크 오류와
    // 429/5xx만 짧은 지수 백오프로 최대 3번까지 다시 시도한다.
    private fun <T> withRetry(label: String, block: () -> T): T {
        var attempt = 0
        var delayMillis = 300L
        while (true) {
            attempt++
            try {
                return block()
            } catch (e: Exception) {
                val retryable = isRetryable(e)
                if (!retryable || attempt >= MAX_ATTEMPTS) throw e
                log.warn(
                    "$label 재시도 ${attempt}/$MAX_ATTEMPTS (${delayMillis}ms 후): ${e.message}"
                )
                Thread.sleep(delayMillis)
                delayMillis *= 3
            }
        }
    }

    /** 재시도할 만한 오류인지(429, 5xx, 네트워크 I/O). */
    private fun isRetryable(e: Exception): Boolean = when (e) {
        is GoogleJsonResponseException -> e.statusCode == 429 || e.statusCode >= 500
        is IOException -> true
        else -> false
    }

    private companion object {
        const val MAX_ATTEMPTS = 3
    }
}
