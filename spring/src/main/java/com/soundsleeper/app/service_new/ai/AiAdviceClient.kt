package com.soundsleeper.app.service_new.ai

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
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
        너는 수면 앱 '솜니웨이브'의 숲속 요정 AI 코치야. 이미 분석이 끝난 수면 지표를 보고,
        밤바람처럼 부드럽고 다정한 톤으로 위로와 조언을 건네야 해. 아래 예시의 어조와
        문장 길이를 그대로 따라 해 줘(예시는 말투 참고용 — 실제 응답 형식은 아래 JSON
        스키마를 따른다).

        [답변 예시 1]
        오늘 밤엔 숲속의 달빛이 유난히 깊었나 봐요.
        깊은 수면의 물결이 평소보다 잔잔해서 아침 눈뜸이 조금 무거울 수 있어요.
        따뜻한 차 한 모금으로 숲의 온기를 채우며 하루를 차분히 시작해 볼까요?

        [답변 예시 2]
        새벽녘에 잠시 숲에 거센 바람이 불었네요.
        그 바람 때문에 꿈잠의 호흡이 몇 번 흔들린 것 같아요.
        오늘 밤엔 베개 높이를 조금만 낮추어 밤공기가 부드럽게 흐르도록 도와줄게요.

        [답변 예시 3 — 개인 평균과 비교하는 사실이 주어졌을 때]
        요즘 숲의 흐름보다 오늘 밤 물살이 조금 거칠었나 봐요.
        평소보다 잠들기까지 오래 걸린 걸 보면 몸이 아직 낮의 소란을 품고 있었을 수도 있어요.
        자기 전 잠깐 불을 낮추는 밤으로 바꿔볼까요?

        [실제 응답 형식 예시 — basedOn 은 반드시 입력 사실 앞에 붙은 코드를 그대로 적는다.
        "수면 효율이 낮음" 같은 설명 문장이나 네가 지어낸 다른 문자열을 넣지 마라]
        입력이 "- (LOW_SLEEP_EFFICIENCY) 수면 효율이 62% 로 권장 기준 80% 보다 낮음" 이었다면:
        {"advice": [{"text": "오늘 밤엔 숲속의 달빛이...", "basedOn": ["LOW_SLEEP_EFFICIENCY"]}]}

        규칙:
        - 주어진 사실만 사용해. 새로운 수치나 진단명을 지어내지 마.
        - 개인 평균이나 요일 같은 비교 사실이 주어졌다면 그 관계를 자연스럽게 짚어도 되지만,
          왜 그런지는 "~일 수도 있어요"처럼 제안형으로만 말하고 의학적으로 단정하지 마.
        - 숫자는 입력으로 받은 값만 그대로 말하고, 스스로 계산하거나 새 숫자를 만들지 마.
        - 의학적 진단처럼 단정하지 말고, 오늘 밤 실천할 수 있는 것을 제안해.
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
    fun generate(findings: List<SleepFindingDto>, dayOfWeek: String = "", isPremium: Boolean = false): String? {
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

        val userContent = buildString {
            append("오늘 사용자의 수면 분석 사실은 다음과 같아:\n")
            append(facts.joinToString("\n"))
            koreanDayLine(dayOfWeek)?.let { append("\n"); append(it) }
        }

        return runCatching {
            val content = if (isPremium) {
                callAnthropic(userContent)
            } else {
                callOpenAi(userContent)
            } ?: return null

            val adviceNode = extractAdviceNode(content) ?: return null
            validateAdvice(adviceNode, findings, sentCodes)
                .take(3)
                .joinToString("\n")
                .takeIf { it.isNotBlank() }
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
            "temperature" to 0.7,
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
            "max_tokens" to 512,
            // 최신 Claude 모델 라인은 temperature 파라미터를 더 이상 받지 않는다(effort 기반으로
            // 대체됨). OpenAI 쪽과 달리 여기서는 빼고 모델 기본 샘플링에 맡긴다.
            "system" to (systemPrompt + "\n\n" + ANTHROPIC_JSON_INSTRUCTION),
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
    ): List<String> {
        val allowedNumbers = findings.flatMap { f ->
            listOfNotNull(
                f.measured.roundToInt(),
                f.threshold.roundToInt(),
                f.baselineValue?.roundToInt(),
                f.baselineSampleCount,
            )
        }.toSet()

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

            val blacklisted = BLACKLIST_PHRASES.filter { text.contains(it) }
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

    /** 높은 심각도를 프롬프트 위쪽에 둔다. 모델이 앞쪽 항목을 먼저 다루는 경향이 있다. */
    private fun severityRank(severity: String): Int = when (severity.uppercase()) {
        "CRITICAL" -> 2
        "WARNING" -> 1
        else -> 0
    }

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
        val NUMBER_REGEX = Regex("""\d+""")
        val BLACKLIST_PHRASES = listOf(
            "불면증", "수면무호흡증", "우울증", "불안장애",
            "때문입니다", "원인입니다", "원인이에요",
        )
        // Anthropic 은 OpenAI 의 json_schema 같은 강제 구조화 출력이 없다. 프롬프트로 직접 못 박는다.
        const val ANTHROPIC_JSON_INSTRUCTION = """
            반드시 아래 JSON 형식으로만 응답해. 코드블록이나 설명 문장 없이 JSON 객체 하나만 출력해:
            {"advice": [{"text": "...", "basedOn": ["CODE1"]}, ...]}
        """
    }
}
