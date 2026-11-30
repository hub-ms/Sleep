package com.soundsleeper.app.service_new.ai

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.soundsleeper.app.dto_new.request.SleepAdviceContextDto
import com.soundsleeper.app.dto_new.request.SleepFindingDto
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.stereotype.Component
import org.springframework.web.client.RestTemplate
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 규칙 엔진이 낸 판정을 자연스러운 문장으로 다듬고, 주어진 사실 범위 안에서 짧은 통찰까지
 * 보태는 LLM 클라이언트.
 *
 * 판정(무엇이 문제인가)은 이미 앱의 규칙 엔진이 끝냈다. 여기서 수치를 다시 해석하게 하면
 * 같은 데이터에 매번 다른 결론이 나오고 근거를 추적할 수도 없다. 다만 "오늘이 평소보다
 * 나빴다/좋았다" 같은 개인 기준선 비교와 요일 맥락 정도는 사람이 보기에도 자연스러운
 * 통찰이라 허용한다 — 그 대신 모델이 지어낸 내용인지를 아래 레이어로 구조적으로 막는다.
 *
 * ## 경량 모델에 맞춘 방어선
 *
 * 1. **코드가 아니라 한국어 사실을 넘긴다.** 식별자와 맨숫자를 그대로 던지면 경량 모델이
 *    해석하다가 단위를 착각하거나 없는 수치를 만들어낸다. 서버에서 먼저 완성된 문장으로
 *    바꿔 넣으면 모델이 할 일은 말투를 입히고 짧게 이어붙이는 것뿐이다.
 * 2. **퓨샷으로 문체를 고정한다.** "다정한 말투로" 같은 지시만으로는 경량 모델이 금세
 *    건조한 요약체로 돌아간다. 완성된 답변 예시를 보여주는 쪽이 훨씬 잘 먹는다.
 * 3. **구조화 출력으로 분량과 근거를 강제한다.** JSON 스키마로 {text, basedOn} 배열을
 *    받고 3개만 취한다. basedOn 은 답변이 어떤 판정 코드에 근거했는지 모델이 스스로
 *    밝히게 해서, 아래 [validateAdvice]가 "요청에 없던 코드/수치를 지어내지 않았는지"를
 *    기계적으로 검증할 수 있게 한다.
 * 4. **생성 후 검증.** 응답을 받은 뒤 근거 코드·수치·금칙어를 검사해 의심스러운 항목은
 *    버린다. 전부 버려지면(= 환각 의심이 전부라면) null 을 돌려줘 호출부가 규칙 기반
 *    문구로 돌아가게 한다 — "조용히 틀린 말을 하는 것"보다 "말을 아끼는 것"이 안전하다.
 *
 * API 키는 서버에만 둔다. 클라이언트에 넣으면 추출당한다.
 */
@Component
class AiAdviceClient(
    @Value($$"${ai.advice.api-key:}") private val apiKey: String,
    @Value($$"${ai.advice.model:gpt-4o-mini}") private val model: String,
    @Value($$"${ai.advice.base-url:https://api.openai.com/v1/chat/completions}") private val baseUrl: String,
    // 유료 구독 유저용 Anthropic Claude. 요청/응답 포맷이 OpenAI Chat Completions와 달라
    // callAnthropic()에서 별도로 조립·파싱한다.
    @Value($$"${ai.advice.premium-api-key:}") private val premiumApiKey: String,
    @Value($$"${ai.advice.premium-model:claude-sonnet-5}") private val premiumModel: String,
    @Value($$"${ai.advice.premium-base-url:https://api.anthropic.com/v1/messages}") private val premiumBaseUrl: String,
) {
    private val log = LoggerFactory.getLogger(AiAdviceClient::class.java)
    private val restTemplate = RestTemplate()
    private val objectMapper = ObjectMapper()

    private val systemPrompt = """
        너는 수면 앱 '솜니웨이브'의 수면 코치야. 이미 분석이 끝난 이 사용자의 "이번 밤" 사실과,
        사용자가 앱을 처음 시작할 때 직접 말한 고민·목표를 보고 조언한다.
        말투는 친한 수면 코치가 건네는 일상적인 존댓말(~해요)이야. 비유(숲, 달빛, 바람 같은 표현)나
        감성 문구로 돌려 말하지 말고, 이 사람의 기록을 직접 짚어서 말해.

        [답변 예시 1 — 깬 순간과 고민이 주어졌을 때]
        새벽 3시 10분쯤 깨기 직전에 큰 소리가 있었어요.
        작은 소리에도 잘 깬다고 하셨으니 오늘은 창문을 닫고, 빗소리처럼 고른 소리를 작게 틀어 두면 소음이 덜 거슬릴 수 있어요.

        [답변 예시 2 — 개인 평균과 비교하는 사실이 주어졌을 때]
        오늘은 잠들기까지 평소보다 오래 걸렸어요.
        눕자마자 잠들고 싶다고 하셨던 만큼, 잠들기 30분 전부터는 휴대폰 화면을 끄고 불을 낮춰 보세요.

        [실제 응답 형식 예시 — basedOn 은 반드시 입력 사실 앞에 붙은 코드를 그대로 적는다.
        "수면 효율이 낮음" 같은 설명 문장이나 네가 지어낸 다른 문자열을 넣지 마라]
        입력이 "- (LOW_SLEEP_EFFICIENCY) 수면 효율이 62% 로 권장 기준 80% 보다 낮음" 이었다면:
        {"advice": [{"text": "누워 있던 시간 중 실제로 잠든 시간이 62%였어요. ...", "basedOn": ["LOW_SLEEP_EFFICIENCY"]}]}

        규칙:
        - 주어진 사실만 사용해. 새로운 수치나 진단명을 지어내지 마.
        - [사용자 맥락]이 있으면 그중 한 가지 이상(깬 시각, 실제 잔 시간, 사용자가 말한 고민·목표)을
          구체적으로 짚어서 "이 사람에게 하는 말"이 되게 해. 고민과 직접 이어지는 사실을 먼저 다뤄.
        - [사용자 맥락]은 근거 코드가 아니다. basedOn 에는 판정 사실의 코드만 적어.
        - 개인 평균이나 요일 같은 비교 사실이 주어졌다면 그 관계를 자연스럽게 짚어도 되지만,
          왜 그런지는 "~일 수도 있어요"처럼 제안형으로만 말하고 의학적으로 단정하지 마.
        - 숫자는 입력으로 받은 값만 그대로 말하고, 스스로 계산하거나 새 숫자를 만들지 마.
        - 의학적 진단처럼 단정하지 말고, 오늘 밤 실천할 수 있는 구체적인 행동(언제·어떻게)을 제안해.
        - 너는 의료인이 아니라 생활 습관 코치야. 질병·증상 이름, 진단·치료·처방·약·병원 같은 의료 단어는 쓰지 마.
        - 심각도가 높은 항목을 먼저 다뤄.
        - 정확히 3줄만 써. 인사말, 잡담, 경고문은 일절 금지.
        - 답변마다 어떤 사실에 근거했는지 basedOn 배열에 그 사실의 코드를 그대로 적어.
    """.trimIndent()

    /**
     * 실패하거나 모든 항목이 검증에서 걸러지면 null. 호출부는 규칙 기반 문구로 되돌아간다.
     *
     * @param isPremium 유료 구독 유저면 Anthropic Claude(더 비싸지만 품질이 나은 모델)를,
     *   무료/체험 유저면 OpenAI(경량 모델)를 쓴다 — 호출부(SleepAdviceService)가
     *   구독 상태를 조회해 넘긴다.
     */
    fun generate(
        findings: List<SleepFindingDto>,
        dayOfWeek: String = "",
        isPremium: Boolean = false,
        context: SleepAdviceContextDto? = null,
    ): String? {
        val activeApiKey = if (isPremium) premiumApiKey else apiKey
        if (activeApiKey.isBlank()) {
            log.warn(
                "{} 가 설정되지 않아 LLM 호출을 건너뜁니다(isPremium={}).",
                if (isPremium) "ai.advice.premium-api-key" else "ai.advice.api-key",
                isPremium,
            )
            return null
        }

        val describedPairs = findings
            .sortedByDescending { severityRank(it.severity) }
            .mapNotNull { finding -> describe(finding)?.let { finding.code.uppercase() to it } }
        if (describedPairs.isEmpty()) {
            log.warn("해석할 수 있는 판정이 없어 LLM 호출을 건너뜁니다.")
            return null
        }
        val sentCodes = describedPairs.map { it.first }.toSet()
        // 사실 문장 앞에 코드를 괄호로 붙여 보낸다 — 모델이 basedOn 에 설명 문장이 아니라
        // 이 코드를 그대로 베껴 쓰도록(시스템 프롬프트의 JSON 예시와 짝을 맞춘다).
        val facts = describedPairs.map { (code, fact) -> fact.replaceFirst("- ", "- ($code) ") }

        val contextLines = context?.let { describeContext(it) }.orEmpty()
        val userContent = buildString {
            append("오늘 사용자의 수면 분석 사실은 다음과 같아:\n")
            append(facts.joinToString("\n"))
            koreanDayLine(dayOfWeek)?.let { append("\n"); append(it) }
            if (contextLines.isNotEmpty()) {
                append("\n\n[사용자 맥락 — 근거 코드로 쓰지 말고, 이 사람에게 맞춘 말로 바꾸는 데만 써]\n")
                append(contextLines.joinToString("\n"))
            }
        }
        // 맥락에 들어간 숫자(깬 시각, 잔 시간 등)는 답에 나와도 지어낸 숫자가 아니다.
        val contextNumbers = context?.let { contextAllowedNumbers(it) }.orEmpty()

        return runCatching {
            if (isPremium) {
                // 프리미엄: 항목마다 제목·분석·오늘 밤 실천을 나눠 더 자세히 받는다.
                val content = callAnthropic(userContent) ?: return null
                val root = extractRootNode(content) ?: return null
                val adviceNode = root["advice"] ?: return null
                val items = validatePremiumAdvice(adviceNode, findings, sentCodes, contextNumbers).take(PREMIUM_MAX_ITEMS)
                if (items.isEmpty()) return null
                val summary = root["summary"]?.asText()?.trim()
                    ?.takeIf { it.isNotBlank() && isSafeText(it, allowedNumbers(findings) + contextNumbers) }
                formatPremiumAdvice(summary, items)
            } else {
                val content = callOpenAi(userContent) ?: return null
                val adviceNode = extractAdviceNode(content) ?: return null
                validateAdvice(adviceNode, findings, sentCodes, contextNumbers)
                    .take(3)
                    .joinToString("\n")
                    .takeIf { it.isNotBlank() }
            }
        }.onFailure {
            log.warn("수면 조언 생성 실패(isPremium={}): {}", isPremium, it.message)
        }.getOrNull()
    }

    /** OpenAI Chat Completions — json_schema 로 구조를 강제하므로 content 가 그대로 유효한 JSON. */
    private fun callOpenAi(userContent: String): String? {
        val headers = HttpHeaders().apply {
            contentType = MediaType.APPLICATION_JSON
            set(HttpHeaders.AUTHORIZATION, "Bearer $apiKey")
        }

        val body = mapOf(
            "model" to model,
            "max_completion_tokens" to 512,
            // 낮을수록 지시를 잘 지키고 과격하거나 의학적인 표현을 덜 지어낸다.
            "temperature" to 0.3,
            "messages" to listOf(
                mapOf("role" to "system", "content" to systemPrompt),
                mapOf("role" to "user", "content" to userContent),
            ),
            // strict 모드는 minItems/maxItems 를 지원하지 않는다. 개수는 프롬프트로 요구하고
            // 혹시 더 와도 검증 뒤 3개만 취한다. basedOn 은 생성 후 검증(validateAdvice)의 입력이다.
            "response_format" to mapOf(
                "type" to "json_schema",
                "json_schema" to mapOf(
                    "name" to "sleep_advice",
                    "strict" to true,
                    "schema" to mapOf(
                        "type" to "object",
                        "properties" to mapOf(
                            "advice" to mapOf(
                                "type" to "array",
                                "items" to mapOf(
                                    "type" to "object",
                                    "properties" to mapOf(
                                        "text" to mapOf("type" to "string"),
                                        "basedOn" to mapOf(
                                            "type" to "array",
                                            "items" to mapOf("type" to "string"),
                                        ),
                                    ),
                                    "required" to listOf("text", "basedOn"),
                                    "additionalProperties" to false,
                                ),
                            )
                        ),
                        "required" to listOf("advice"),
                        "additionalProperties" to false,
                    ),
                ),
            ),
        )

        val response = restTemplate.exchange(
            baseUrl, HttpMethod.POST, HttpEntity(body, headers), Map::class.java
        ).body ?: return null

        val choices = response["choices"] as? List<*> ?: return null
        val message = (choices.firstOrNull() as? Map<*, *>)?.get("message") as? Map<*, *>
        return message?.get("content") as? String
    }

    /**
     * Anthropic Messages API — OpenAI와 인증 헤더(x-api-key + anthropic-version)·요청 본문
     * (system 이 messages 밖 최상위 필드) · 응답 구조(content 배열)가 전부 다르다. 또한
     * OpenAI 의 json_schema 같은 강제 구조화 출력이 없으므로, 시스템 프롬프트에서 JSON만
     * 출력하도록 명시적으로 지시하고 [extractAdviceNode] 에서 방어적으로 파싱한다.
     */
    private fun callAnthropic(userContent: String): String? {
        val headers = HttpHeaders().apply {
            contentType = MediaType.APPLICATION_JSON
            set("x-api-key", premiumApiKey)
            set("anthropic-version", "2023-06-01")
        }

        val body = mapOf(
            "model" to premiumModel,
            "max_tokens" to 1500,
            // 최신 Claude 모델 라인은 temperature 파라미터를 더 이상 받지 않는다(effort 기반으로
            // 대체됨). OpenAI 쪽과 달리 여기서는 빼고 모델 기본 샘플링에 맡긴다.
            "system" to (systemPrompt + "\n\n" + PREMIUM_DETAIL_INSTRUCTION + "\n\n" + PREMIUM_JSON_INSTRUCTION),
            "messages" to listOf(
                mapOf("role" to "user", "content" to userContent),
            ),
        )

        val response = restTemplate.exchange(
            premiumBaseUrl, HttpMethod.POST, HttpEntity(body, headers), Map::class.java
        ).body ?: return null

        val contentBlocks = response["content"] as? List<*> ?: return null
        return contentBlocks
            .filterIsInstance<Map<*, *>>()
            .firstOrNull { it["type"] == "text" }
            ?.get("text") as? String
    }

    /**
     * OpenAI 는 content 자체가 스키마를 따르는 JSON이라 바로 파싱된다. Anthropic 은 강제
     * 구조화 출력이 없어 모델이 코드블록(```json ... ```)이나 앞뒤 설명을 덧붙일 수 있으므로,
     * 가장 바깥 중괄호 구간만 잘라내 관대하게 파싱한다.
     */
    private fun extractAdviceNode(content: String): JsonNode? = runCatching {
        objectMapper.readTree(content)["advice"]
    }.getOrElse {
        val start = content.indexOf('{')
        val end = content.lastIndexOf('}')
        if (start == -1 || end == -1 || end <= start) return null
        runCatching { objectMapper.readTree(content.substring(start, end + 1))["advice"] }.getOrNull()
    }

    /**
     * 생성 후 검증. 모델이 (1) 요청에 없던 코드를 근거로 들거나, (2) 입력에 없던 숫자를
     * 말하거나, (3) 진단 단정 표현을 쓰면 해당 항목을 통째로 버린다 — 셋 중 하나라도
     * 걸리면 "환각일 수 있다"는 신호로 보고, 일부만 쓰기보다 그 항목 전체를 버린다.
     */
    private fun validateAdvice(
        adviceNode: JsonNode,
        findings: List<SleepFindingDto>,
        sentCodes: Set<String>,
        extraAllowedNumbers: Set<Int> = emptySet(),
    ): List<String> {
        val allowedNumbers = allowedNumbers(findings) + extraAllowedNumbers

        var rejectionReasons = mutableListOf<String>()
        return adviceNode.mapNotNull { item ->
            val text = item["text"]?.asText()?.trim().orEmpty()
            if (text.isBlank()) {
                rejectionReasons.add("빈 텍스트")
                return@mapNotNull null
            }

            // 모델이 가끔 접두어를 줄여 쓴다(LOW_SLEEP_EFFICIENCY -> SLEEP_EFFICIENCY). 완전히
            // 다른 코드를 지어내는 환각은 막아야 하므로, 정확히 일치하지 않아도 서로
            // 부분 문자열 관계면(둘 중 하나가 다른 하나를 포함) 같은 판정으로 인정한다.
            val basedOn = item["basedOn"]?.map { it.asText().uppercase() }?.toSet() ?: emptySet()
            if (basedOn.isEmpty() || !basedOn.all { code -> sentCodes.any { it == code || it.contains(code) || code.contains(it) } }) {
                rejectionReasons.add("근거 코드 불일치: basedOn=$basedOn, sentCodes=$sentCodes")
                log.warn("조언 항목이 알 수 없는 근거 코드를 참조해 제외합니다: basedOn={}, sentCodes={}", basedOn, sentCodes)
                return@mapNotNull null
            }

            val numbersInText = NUMBER_REGEX.findAll(text).map { it.value.toInt() }.toList()
            val hasUnknownNumber = numbersInText.any { n -> allowedNumbers.none { abs(it - n) <= 1 } }
            if (hasUnknownNumber) {
                val unknownNums = numbersInText.filter { n -> allowedNumbers.none { abs(it - n) <= 1 } }
                rejectionReasons.add("미지정 수치: $unknownNums, 허용=$allowedNumbers")
                log.warn("조언 항목에 입력에 없는 수치가 있어 제외합니다: text={}, unknownNums={}, allowedNumbers={}", text, unknownNums, allowedNumbers)
                return@mapNotNull null
            }

            val blacklisted = BLACKLIST_PHRASES.filter { text.contains(it, ignoreCase = true) }
            if (blacklisted.isNotEmpty()) {
                rejectionReasons.add("금칙어: $blacklisted")
                log.warn("조언 항목이 금칙어를 포함해 제외합니다: text={}, blacklisted={}", text, blacklisted)
                return@mapNotNull null
            }

            text
        }.also { valid ->
            if (valid.isEmpty() && rejectionReasons.isNotEmpty()) {
                log.warn("조언 전량 탈락: reasons={}", rejectionReasons)
            }
        }
    }

    /** 프리미엄 조언 항목(검증 통과분). */
    private data class PremiumAdviceItem(val title: String, val text: String, val actions: List<String>)

    private fun extractRootNode(content: String): JsonNode? = runCatching {
        val start = content.indexOf('{')
        val end = content.lastIndexOf('}')
        if (start == -1 || end <= start) return null
        objectMapper.readTree(content.substring(start, end + 1))
    }.getOrNull()

    private fun allowedNumbers(findings: List<SleepFindingDto>): Set<Int> = findings.flatMap { f ->
        listOfNotNull(
            f.measured.roundToInt(),
            f.threshold.roundToInt(),
            f.baselineValue?.roundToInt(),
            f.baselineSampleCount,
        )
    }.toSet()

    /** 분석 문장 검증: 입력에 없는 수치나 금칙어가 있으면 false. */
    private fun isSafeText(text: String, allowed: Set<Int>): Boolean {
        val unknown = NUMBER_REGEX.findAll(text).map { it.value.toInt() }.any { n -> allowed.none { abs(it - n) <= 1 } }
        return !unknown && !containsBlacklisted(text)
    }

    /**
     * 프리미엄 응답 검증. 분석(text)은 무료와 같은 기준(근거 코드·입력 수치·금칙어)으로 거르고,
     * 실천(actions)은 "잠들기 1시간 전"처럼 안내용 숫자가 자연스럽게 들어가므로 수치 검사 대신
     * 금칙어와 백분율(%) 수치 날조만 막는다.
     */
    private fun validatePremiumAdvice(
        adviceNode: JsonNode,
        findings: List<SleepFindingDto>,
        sentCodes: Set<String>,
        extraAllowedNumbers: Set<Int> = emptySet(),
    ): List<PremiumAdviceItem> {
        val allowed = allowedNumbers(findings) + extraAllowedNumbers
        return adviceNode.mapNotNull { item ->
            val title = item["title"]?.asText()?.trim().orEmpty()
            val text = item["text"]?.asText()?.trim().orEmpty()
            if (text.isBlank()) return@mapNotNull null
            val basedOn = item["basedOn"]?.map { it.asText().uppercase() }?.toSet() ?: emptySet()
            if (basedOn.isEmpty() || !basedOn.all { code -> sentCodes.any { it == code || it.contains(code) || code.contains(it) } }) {
                log.warn("프리미엄 조언 항목이 알 수 없는 근거 코드를 참조해 제외합니다: basedOn={}", basedOn)
                return@mapNotNull null
            }
            if (!isSafeText(text, allowed) || !isSafeText(title, allowed)) {
                log.warn("프리미엄 조언 항목 검증 실패로 제외합니다: text={}", text)
                return@mapNotNull null
            }
            val actions = item["actions"]?.mapNotNull { a ->
                a.asText()?.trim()?.takeIf { it.isNotBlank() && !it.contains('%') && !containsBlacklisted(it) }
            }.orEmpty().take(PREMIUM_MAX_ACTIONS)
            PremiumAdviceItem(title, text, actions)
        }
    }

    /**
     * 앱이 그대로 그릴 수 있는 문자열로 직렬화한다(응답 스키마는 바꾸지 않는다 — advice 는 여전히 String).
     * 블록은 빈 줄로 나누고, "■ " 로 시작하는 줄은 항목 제목, "→ " 로 시작하는 줄은 실천 항목이다.
     * 첫 블록이 마커 없는 문장이면 오늘 밤 요약이다. 예전 앱은 마커를 그냥 글자로 보여 줄 뿐이라 깨지지 않는다.
     */
    private fun formatPremiumAdvice(summary: String?, items: List<PremiumAdviceItem>): String = buildString {
        if (summary != null) append(summary)
        items.forEach { item ->
            if (isNotEmpty()) append("\n\n")
            if (item.title.isNotBlank()) append("■ ").append(item.title).append('\n')
            append(item.text)
            item.actions.forEach { append("\n→ ").append(it) }
        }
    }

    /**
     * 사용자 맥락을 한국어 사실 문장으로. 설문 보기 key 는 사용자가 실제로 고른 문장의 뜻으로 옮긴다
     * (모르는 key 는 버린다). 깬 순간은 최대 5개까지.
     */
    internal fun describeContext(context: SleepAdviceContextDto): List<String> = buildList {
        if (context.sleepScore > 0 || context.totalSleepMinutes > 0) {
            val h = context.totalSleepMinutes / 60
            val m = context.totalSleepMinutes % 60
            add("- 이번 밤 수면 점수 ${context.sleepScore}점, 실제로 잔 시간 ${h}시간 ${m}분.")
        }
        context.sleepGoalKey?.let { SLEEP_GOAL_LABELS[it] }?.let { add("- 사용자가 말한 목표 수면 시간: $it.") }
        context.concerns.mapNotNull { CONCERN_LABELS[it] }.takeIf { it.isNotEmpty() }
            ?.let { add("- 사용자가 직접 말한 고민: ${it.joinToString(", ")}.") }
        context.desiredChange?.let { DESIRED_CHANGE_LABELS[it] }?.let { add("- 사용자가 가장 바라는 변화: $it.") }
        if (context.wakeEvents.isNotEmpty()) {
            val events = context.wakeEvents.take(5).joinToString(", ") { e ->
                val cause = if (e.noiseCaused && e.noiseDb != null) "깨기 직전 ${e.noiseDb}dB 소음" else "뚜렷한 원인 없음"
                "${e.time}(${e.durationMinutes}분, $cause)"
            }
            add("- 잠든 뒤 깬 순간: $events.")
        }
    }

    /** 맥락 문장에 들어간 숫자들(답에 그대로 나와도 되는 값). */
    private fun contextAllowedNumbers(context: SleepAdviceContextDto): Set<Int> = buildSet {
        add(context.sleepScore)
        add(context.totalSleepMinutes)
        add(context.totalSleepMinutes / 60)
        add(context.totalSleepMinutes % 60)
        addAll(listOf(6, 7, 8)) // 목표 수면 시간 보기(6시간 미만 ~ 8시간 이상)
        context.wakeEvents.forEach { e ->
            e.time.split(':').mapNotNull { it.toIntOrNull() }.forEach { add(it); if (it > 12) add(it - 12) }
            add(e.durationMinutes)
            e.noiseDb?.let { add(it) }
        }
    }

    /** 높은 심각도를 프롬프트 위쪽에 둔다. 모델이 앞쪽 항목을 먼저 다루는 경향이 있다. */
    private fun severityRank(severity: String): Int = when (severity.uppercase()) {
        "CRITICAL" -> 2
        "WARNING" -> 1
        else -> 0
    }

    /** "MONDAY" 같은 요일 이름을 프롬프트용 한국어 문장으로 바꾼다. 모르는 값이면 null. */
    private fun koreanDayLine(dayOfWeek: String): String? {
        val name = when (dayOfWeek.uppercase()) {
            "MONDAY" -> "월요일"
            "TUESDAY" -> "화요일"
            "WEDNESDAY" -> "수요일"
            "THURSDAY" -> "목요일"
            "FRIDAY" -> "금요일"
            "SATURDAY" -> "토요일"
            "SUNDAY" -> "일요일"
            else -> return null
        }
        return "오늘은 $name."
    }

    /**
     * 판정 코드를 한국어 사실 문장으로 바꾼다.
     *
     * 단위는 코드마다 다르다(효율·깊은잠은 %, 잠들기까지는 분, 깸은 횟수, 소음은 dB,
     * 총 수면은 분). 이걸 모델이 알아맞히게 두면 안 된다.
     * 코드 목록의 출처는 `SleepAdviceAnalyzer.FindingCode` 다.
     *
     * ⚠ 새 FindingCode 를 추가할 때는 이 함수와 (클라이언트의)
     * `SleepAdviceAnalyzer.Finding.localizedFallbackText()` 를 같은 커밋에서 함께 고친다 —
     * 여기서 모르는 코드는 조용히 버려지므로, 안 고치면 새 판정이 LLM 프롬프트에서
     * 빠진 채로 조용히 무시된다.
     */
    private fun describe(finding: SleepFindingDto): String? {
        val measured = finding.measured.roundToInt()
        val threshold = finding.threshold.roundToInt()
        return when (finding.code.uppercase()) {
            "LOW_SLEEP_EFFICIENCY" ->
                "- 수면 효율이 $measured% 로 권장 기준 $threshold% 보다 낮음(침대에 누워 있던 시간 대비 실제로 잠든 비율)."
            "LONG_SLEEP_LATENCY" ->
                "- 잠들기까지 $measured 분 걸림(기준 $threshold 분). 눕고 나서 뒤척인 시간이 길었음."
            "FREQUENT_AWAKENING" ->
                "- 밤사이 $measured 회 깼음(기준 $threshold 회). 잠이 자주 끊겼음."
            "NOISY_ENVIRONMENT" ->
                "- 주변 소음이 평균 ${measured}dB 로 기준 ${threshold}dB 보다 시끄러웠음."
            "SHORT_TOTAL_SLEEP" ->
                "- 총 수면 시간이 ${measured / 60}시간 ${measured % 60}분으로 목표 ${threshold / 60}시간 ${threshold % 60}분에 못 미침."
            "LOW_DEEP_SLEEP" ->
                "- 깊은 수면 비중이 $measured% 로 기준 $threshold% 보다 부족함."
            "EFFICIENCY_BELOW_PERSONAL_BASELINE" ->
                "- 오늘 수면 효율이 $measured% 로, 최근 ${finding.baselineSampleCount ?: 0}일 평균(${finding.baselineValue?.roundToInt() ?: 0}%)보다 낮음."
            "LATENCY_WORSENING_TREND" ->
                "- 오늘 잠들기까지 $measured 분 걸림. 최근 ${finding.baselineSampleCount ?: 0}일 평균(${finding.baselineValue?.roundToInt() ?: 0}분)보다 오래 걸림."
            "NOISE_CAUSED_AWAKENING" ->
                "- 한 각성 바로 직전에 ${measured}dB의 소음 스파이크가 있었음(순간적인 소음, 밤 평균이 아님)."
            "WEEKDAY_PATTERN_LATENCY" ->
                "- 오늘과 같은 요일엔 평소 평균 $measured 분이 걸림(전체 요일 평균 $threshold 분). 이 요일에만 반복되는 패턴임."
            "WEEKEND_BEDTIME_DRIFT" ->
                "- 주말 취침 시각이 평일보다 평균 $measured 분 늦음(기준 $threshold 분 이상이면 패턴으로 봄)."
            // 어느 지표(효율/지연/소음 등)에서 비롯됐는지에 따라 단위가 달라 숫자를 안전하게
            // 말로 옮길 수 없다 — 그래서 수치 없이 "나아짐/비슷함"만 사실로 넘긴다.
            "ADVICE_FOLLOWUP_IMPROVED" ->
                "- 어제 가장 심각했던 문제가 오늘 밤은 나아졌음(구체적 수치는 생략)."
            "ADVICE_FOLLOWUP_NOT_IMPROVED" ->
                "- 어제 가장 심각했던 문제가 오늘 밤도 비슷하거나 더 나빠짐(구체적 수치는 생략)."
            "GOOD_NIGHT" ->
                "- 특별한 문제 없이 잘 잔 밤이었음."
            "INSUFFICIENT_DATA" ->
                "- 측정 데이터가 부족해 판단할 수 있는 것이 적음."
            // 모르는 코드는 지어내지 말고 버린다. 전부 버려지면 호출 자체를 건너뛴다.
            else -> {
                log.warn("알 수 없는 판정 코드라 프롬프트에서 제외합니다: {}", finding.code)
                null
            }
        }
    }

    private companion object {
        val SLEEP_GOAL_LABELS = mapOf(
            "under_6h" to "6시간 미만",
            "6_7h" to "6~7시간",
            "7_8h" to "7~8시간",
            "over_8h" to "8시간 이상",
        )
        val CONCERN_LABELS = mapOf(
            "sleep_latency" to "누워도 잠이 잘 오지 않음",
            "frequent_waking" to "자다가 깨면 다시 잠들기 어려움",
            "tired_on_waking" to "충분히 자도 아침이 개운하지 않음",
            "noise_sensitive" to "작은 소리에도 쉽게 깸",
            // 설문 개편 전 key(뜻은 "자주 뒤척임").
            "snoring" to "자는 중에 자주 뒤척임",
        )
        val DESIRED_CHANGE_LABELS = mapOf(
            "faster_sleep_onset" to "눕자마자 빨리 잠들기",
            "deeper_sleep" to "중간에 깨지 않고 푹 자기",
            "refreshed_waking" to "아침에 개운하게 일어나기",
            "regular_rhythm" to "매일 비슷한 시간에 자고 일어나기",
            "reduce_snoring" to "편한 자세로 자기",
        )
        val NUMBER_REGEX = Regex("""\d+""")
        /**
         * 의료기기 오인을 막는 금칙어. 하나라도 들어간 항목은 버리고, 전부 걸리면
         * 앱이 기기 규칙 문구(기본 안내)로 대체한다. 질병명뿐 아니라 진단·치료·투약 같은
         * 의료 행위 단어도 막는다(Google Play 건강 앱 정책). 영문 응답에 대비해 영단어도 둔다.
         */
        val BLACKLIST_PHRASES = listOf(
            // 질병·증상
            "불면", "무호흡", "기면증", "하지불안", "우울증", "불안장애", "공황", "치매",
            "질환", "질병", "증상", "병적", "환자",
            // 의료 행위·약물
            "진단", "치료", "처방", "투약", "약물", "복용", "수면제", "멜라토닌", "시술", "수술", "병원",
            // 원인 단정
            "때문입니다", "원인입니다", "원인이에요",
            // 영문
            "insomnia", "apnea", "diagnos", "treat", "cure", "therapy", "disorder", "medication",
        )

        /** 금칙어 검사. 영문은 대소문자를 가리지 않는다. */
        fun containsBlacklisted(text: String): Boolean =
            BLACKLIST_PHRASES.any { text.contains(it, ignoreCase = true) }
        const val PREMIUM_MAX_ITEMS = 4
        const val PREMIUM_MAX_ACTIONS = 2

        /**
         * 프리미엄 구독자용 추가 지시. 기본 프롬프트의 "정확히 3줄" 제한을 풀고, 사실마다
         * 무슨 뜻인지(분석)와 오늘 밤 할 일(실천)을 나눠 더 깊이 있게 쓰게 한다.
         */
        const val PREMIUM_DETAIL_INSTRUCTION = """
            [프리미엄 상세 분석 모드 — 위의 "정확히 3줄" 규칙 대신 아래를 따른다]
            - summary: 오늘 밤 수면을 한두 문장으로 요약해. 같은 말투를 유지해.
            - advice: 심각도가 높은 사실부터 2~4개 항목. 각 항목은
              title(12자 이내의 짧은 제목),
              text(2~3문장: 이 지표가 무엇을 뜻하는지, 그럴 수 있는 생활 요인을 "~일 수도 있어요"처럼 제안형으로),
              actions(오늘 밤이나 내일 바로 해볼 수 있는 구체적인 행동 1~2개. 언제·어떻게를 포함해 짧게),
              basedOn(근거가 된 사실 코드) 으로 구성해.
            - text 에는 입력으로 받은 숫자만 써. actions 에는 "잠들기 1시간 전"처럼 안내용 시간은 써도 되지만
              퍼센트나 새로운 측정값은 만들지 마.
        """
        const val PREMIUM_JSON_INSTRUCTION = """
            반드시 아래 JSON 형식으로만 응답해. 코드블록이나 설명 문장 없이 JSON 객체 하나만 출력해:
            {"summary": "...", "advice": [{"title": "...", "text": "...", "actions": ["..."], "basedOn": ["CODE1"]}, ...]}
        """

        // Anthropic 은 OpenAI 의 json_schema 같은 강제 구조화 출력이 없다. 프롬프트로 직접 못 박는다.
        const val ANTHROPIC_JSON_INSTRUCTION = """
            반드시 아래 JSON 형식으로만 응답해. 코드블록이나 설명 문장 없이 JSON 객체 하나만 출력해:
            {"advice": [{"text": "...", "basedOn": ["CODE1"]}, ...]}
        """
    }
}
