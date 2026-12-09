package com.somniwave.app.service_new

import com.somniwave.app.config.PricingProperties
import com.somniwave.app.data.remote.dto.response.EarlyBirdResponse
import com.somniwave.app.repository_new.EarlyBirdDeviceJpaRepository
import com.somniwave.app.repository_new.SubscriptionJpaRepository
import com.somniwave.app.repository_new.UserJpaRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** Play Console 연간 base plan 의 얼리버드 오퍼 ID(7일 무료 → 첫해 50% → 정가). 앱의 BillingProducts 와 같다. */
// Play Console 의 얼리버드 오퍼 ID(앱 BillingProducts.EARLY_BIRD_OFFER_ID 와 같아야 한다, 12-08 확인).
const val EARLY_BIRD_OFFER_ID = "somniwave-earlybird-benefit"

/** 앱이 보내는 기기 해시 형식(SHA-256 hex). 다른 값은 무시한다. */
private val DEVICE_HASH = Regex("^[0-9a-f]{64}$")

/**
 * 사용자별 24시간 얼리버드 창.
 *
 * 창 시작 = 이 기기에서 처음 게스트로 시작한 시각, 없으면 소셜 가입 시각. 기기 행은 한 번 만들면 바꾸지 않아서
 * 앱을 지웠다 깔거나 같은 기기에서 새 계정을 만들어도 창이 다시 열리지 않는다. 한 번이라도 구독한 계정은
 * 창이 남아 있어도 자격이 없다(첫해 할인은 첫 구독에만).
 */
@Service
class EarlyBirdService(
    private val deviceRepository: EarlyBirdDeviceJpaRepository,
    private val userRepository: UserJpaRepository,
    private val subscriptionRepository: SubscriptionJpaRepository,
    private val pricingProperties: PricingProperties,
) {

    /** 신규 가입자의 창 시작 시각. 기기 해시가 있으면 그 기기의 첫 시작 시각을 잇는다. */
    @Transactional
    fun windowStartForSignup(deviceHash: String?, now: LocalDateTime = LocalDateTime.now()): LocalDateTime {
        // 혜택 제공이 끝났으면 기기 해시를 새로 저장하지 않는다(창은 어차피 열리지 않는다).
        if (!pricingProperties.earlyBirdEnabled) return now
        return normalize(deviceHash)?.let { deviceFirstSeen(it, now) } ?: now
    }

    /** 로그인 사용자의 얼리버드 상태. */
    fun statusForUser(userId: Long, now: Instant = Instant.now()): EarlyBirdResponse {
        val startedAt = userRepository.findById(userId).orElse(null)?.earlyBirdStartedAt
        val subscribed = subscriptionRepository.existsByUserId(userId)
        return response(startedAt?.let(::toInstant), now, blocked = subscribed)
    }

    /** 게스트: 이 기기의 창을 열거나(처음이면) 기존 창을 돌려준다. */
    @Transactional
    fun statusForGuest(deviceHash: String, now: Instant = Instant.now()): EarlyBirdResponse {
        if (!pricingProperties.earlyBirdEnabled) return response(null, now, blocked = true)
        val hash = normalize(deviceHash) ?: return response(null, now, blocked = true)
        val firstSeen = deviceFirstSeen(hash, LocalDateTime.ofInstant(now, ZoneId.systemDefault()))
        return response(toInstant(firstSeen), now, blocked = false)
    }

    /** [at] 시각에 이 사용자의 창이 열려 있었는지([grace] 만큼 늦어도 봐준다). 결제 검증의 이중 확인용. */
    fun wasWindowOpenAt(userId: Long, at: Instant, grace: java.time.Duration = java.time.Duration.ofMinutes(10)): Boolean {
        if (!pricingProperties.earlyBirdEnabled) return false
        val startedAt = userRepository.findById(userId).orElse(null)?.earlyBirdStartedAt ?: return false
        val endsAt = toInstant(startedAt).plus(pricingProperties.earlyBirdWindow).plus(grace)
        return at.isBefore(endsAt)
    }

    private fun deviceFirstSeen(hash: String, now: LocalDateTime): LocalDateTime {
        deviceRepository.insertIfAbsent(hash, now)
        return deviceRepository.findById(hash).map { it.firstSeenAt }.orElse(now)
    }

    private fun response(startedAt: Instant?, now: Instant, blocked: Boolean): EarlyBirdResponse {
        val endsAt = startedAt?.plus(pricingProperties.earlyBirdWindow)
        return EarlyBirdResponse(
            eligible = pricingProperties.earlyBirdEnabled && !blocked && endsAt != null && now.isBefore(endsAt),
            endsAt = endsAt?.toString(),
            serverNow = now.toString(),
        )
    }

    private fun normalize(hash: String?): String? = hash?.trim()?.lowercase()?.takeIf { DEVICE_HASH.matches(it) }

    private fun toInstant(t: LocalDateTime): Instant = t.atZone(ZoneId.systemDefault()).toInstant()
}
