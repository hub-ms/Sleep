package com.soundsleeper.app.service_new

import com.soundsleeper.app.dto_new.request.SleepAdviceContextDto
import com.soundsleeper.app.dto_new.request.SleepAdviceRequest
import com.soundsleeper.app.dto_new.response.SleepAdviceResponse
import com.soundsleeper.app.dto_new.request.SleepFindingDto
import com.soundsleeper.app.service_new.ai.AiAdviceClient
import org.slf4j.LoggerFactory
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.stereotype.Service
import java.time.Duration
import kotlin.math.roundToInt

/**
 * 수면 조언 생성 + 캐싱.
 *
 * LLM 호출은 요청마다 돈이 나간다. 같은 세션의 같은 판정에 대해서는 결과가 달라질 이유가
 * 없으므로 캐시로 막는다. 캐시 키에 sessionId 만 쓰지 않고 판정 내용의 해시까지 넣는 이유는,
 * 규칙 엔진이 바뀌어 같은 세션을 다르게 판정하게 됐을 때 옛 조언이 그대로 나가는 것을
 * 막기 위해서다.
 *
 * 앱에도 로컬 캐시가 있어서 보통은 여기까지 오지 않는다. 이 캐시는 앱을 지웠다 깔았거나
 * 기기를 바꾼 경우처럼 로컬 캐시가 비었을 때를 받아 준다.
 */
@Service
class SleepAdviceService(
    private val aiAdviceClient: AiAdviceClient,
    private val redisTemplate: StringRedisTemplate,
) {
    private val log = LoggerFactory.getLogger(SleepAdviceService::class.java)

    /**
     * @param isPremium 유료 구독 유저인지 — true면 Anthropic Claude, false면 OpenAI로 생성한다
     *   (AiAdviceClient 참고). 캐시 키에도 반영해야 한다: 구독이 중간에 바뀌면 다른 모델이
     *   쓴 문구가 섞일 수 있어서, 같은 세션·같은 판정이라도 등급이 다르면 별도로 캐시한다.
     */
    fun generate(request: SleepAdviceRequest, isPremium: Boolean = false): SleepAdviceResponse {
        require(request.sessionId.isNotBlank()) { "sessionId 는 비어 있을 수 없습니다" }
        require(request.findings.isNotEmpty()) { "findings 는 비어 있을 수 없습니다" }

        val key = cacheKey(request.sessionId, request.findings, request.dayOfWeek, isPremium, request.context)

        runCatching { redisTemplate.opsForValue().get(key) }
            .onFailure { log.warn("조언 캐시 조회 실패(무시하고 생성으로 진행): {}", it.message) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?.let { cached ->
                return SleepAdviceResponse(request.sessionId, cached, source = "CACHE")
            }

        val generated = aiAdviceClient.generate(request.findings, request.dayOfWeek, isPremium, request.context)
            ?: throw IllegalStateException("조언 생성에 실패했습니다")

        runCatching { redisTemplate.opsForValue().set(key, generated, CACHE_TTL) }
            .onFailure { log.warn("조언 캐시 저장 실패(응답에는 영향 없음): {}", it.message) }

        return SleepAdviceResponse(request.sessionId, generated, source = "LLM")
    }

    /** 세션·판정 내용·요일·등급으로 만든 Redis 캐시 키. 판정은 정렬·버킷화해 사소한 차이로 캐시가 쪼개지지 않게 한다. */
    private fun cacheKey(
        sessionId: String,
        findings: List<SleepFindingDto>,
        dayOfWeek: String,
        isPremium: Boolean,
        context: SleepAdviceContextDto? = null,
    ): String {
        // 판정 목록을 문자열로 정규화해 해시한다. 순서가 달라도 같은 내용이면 같은 키가 되도록 정렬한다.
        //
        // baselineValue 는 원시값 그대로 넣으면 소수점이 조금만 바뀌어도 캐시가 깨져 적중률이
        // 급락한다. 5%p/5분 단위로 버킷화해 "최근 평균보다 낮다/비슷하다/높다" 수준의 개인화는
        // 유지하면서도 캐시가 과도하게 쪼개지지 않게 한다.
        val normalized = findings
            .map {
                val bucketedBaseline = it.baselineValue?.let { v -> (v / 5.0).roundToInt() * 5 }
                "${it.code}:${it.severity}:${it.measured}:${it.threshold}:$bucketedBaseline:${it.baselineSampleCount}"
            }
            .sorted()
            .joinToString("|")
        // 맥락(설문 답·깬 순간)이 바뀌면 다른 문장이 나와야 하므로 키에 함께 넣는다.
        return "$KEY_PREFIX$sessionId:${("$normalized|day=$dayOfWeek|premium=$isPremium|ctx=${context?.hashCode()}").hashCode()}"
    }

    private companion object {
        const val KEY_PREFIX = "sleep-advice:"
        val CACHE_TTL: Duration = Duration.ofDays(30)
    }
}
