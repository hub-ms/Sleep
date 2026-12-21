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

/**
 * 12-08 정책의 얼리버드 오퍼 ID. 12-11 부터 이 오퍼는 콘솔에서 비활성화했고 앱도 고르지 않는다.
 * 예전 구매 기록을 해석할 때만 쓴다.
 */
const val EARLY_BIRD_OFFER_ID = "somniwave-earlybird-benefit"

/** 앱이 보내는 기기 해시 형식(SHA-256 hex). 다른 값은 무시한다. */
private val DEVICE_HASH = Regex("^[0-9a-f]{64}$")

/**
 * 사용자별 파운더스 특별가 창(기본 1년, [PricingProperties.earlyBirdWindow]).
 *
 * 창 시작 = 이 기기에서 처음 게스트로 시작한 시각, 없으면 소셜 가입 시각. 창 안이면 앱이 특별가 배너를 보여 준다.
 * 가격은 Play base plan 이 정하므로 이 판정은 안내용이다. 지금 구독 중인지는 앱이 isPremium 으로 가린다
 * (창 안에 해지한 사람은 재구독해도 특별가라 배너를 계속 보여 준다).
 *
 * 연간 무료체험 자격(trialEligible)은 창과 별개로 계정당 첫 결제 1번이다: 구독 기록이 하나라도 있으면 false.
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
        val user = userRepository.findById(userId).orElse(null)
        // 기능 출시 전 가입한 소셜 사용자에게는 early_bird_started_at 이 없다.
        // 해당 사용자의 실제 가입 시각(created_at)을 기준으로 1년 자격을 계산한다.
        val startedAt = user?.earlyBirdStartedAt ?: user?.createdAt
        val everSubscribed = subscriptionRepository.existsByUserId(userId)
        return response(startedAt?.let(::toInstant), now, blocked = false, trialEligible = !everSubscribed)
    }

    /** 게스트: 이 기기의 창을 열거나(처음이면) 기존 창을 돌려준다. 게스트는 결제할 수 없어 체험 자격은 늘 true. */
    @Transactional
    fun statusForGuest(deviceHash: String, now: Instant = Instant.now()): EarlyBirdResponse {
        if (!pricingProperties.earlyBirdEnabled) return response(null, now, blocked = true, trialEligible = true)
        val hash = normalize(deviceHash) ?: return response(null, now, blocked = true, trialEligible = true)
        val firstSeen = deviceFirstSeen(hash, LocalDateTime.ofInstant(now, ZoneId.systemDefault()))
        return response(toInstant(firstSeen), now, blocked = false, trialEligible = true)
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

    private fun response(startedAt: Instant?, now: Instant, blocked: Boolean, trialEligible: Boolean): EarlyBirdResponse {
        val endsAt = startedAt?.plus(pricingProperties.earlyBirdWindow)
        return EarlyBirdResponse(
            eligible = pricingProperties.earlyBirdEnabled && !blocked && endsAt != null && now.isBefore(endsAt),
            endsAt = endsAt?.toString(),
            serverNow = now.toString(),
            trialEligible = trialEligible,
        )
    }

    private fun normalize(hash: String?): String? = hash?.trim()?.lowercase()?.takeIf { DEVICE_HASH.matches(it) }

    private fun toInstant(t: LocalDateTime): Instant = t.atZone(ZoneId.systemDefault()).toInstant()
}
