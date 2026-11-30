package com.soundsleeper.app.service_new

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.soundsleeper.app.data.remote.dto.response.SleepBriefingResponse
import com.soundsleeper.app.repository_new.SleepSessionSyncJpaRepository
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import kotlin.math.roundToInt

/**
 * 홈 화면 위젯용 "어젯밤 한 줄 요약"을 만드는 서비스.
 *
 * 사용자가 마지막으로 백업한 수면 기록(sleep_session_syncs.payload_json)을 읽어 규칙 기반 문장을
 * 만든다. LLM을 부르지 않으므로 위젯이 자주 갱신돼도 비용이 들지 않는다.
 */
@Service
class SleepBriefingService(
    private val syncRepository: SleepSessionSyncJpaRepository,
) {
    // Spring Boot 4 는 Jackson 3 ObjectMapper 빈만 등록하므로 Jackson 2 인스턴스를 직접 만든다(LegalService 와 같은 방식).
    private val objectMapper = jacksonObjectMapper()
    private val log = LoggerFactory.getLogger(SleepBriefingService::class.java)

    /** 사용자의 가장 최근 수면 기록으로 브리핑을 만든다. 기록이 없거나 읽을 수 없으면 첫 측정 안내를 돌려준다. */
    @Transactional(readOnly = true)
    fun latestBriefing(userId: Long): SleepBriefingResponse {
        val latest = syncRepository.findFirstByUserIdOrderByUpdatedAtDesc(userId)
            ?: return SleepBriefingResponse(briefingText = NO_SESSION_TEXT)
        val payload = runCatching { objectMapper.readTree(latest.payloadJson) }
            .onFailure { log.warn("브리핑용 세션 JSON 파싱 실패: userId={}, sessionId={}", userId, latest.sessionId) }
            .getOrNull()
            ?: return SleepBriefingResponse(briefingText = NO_SESSION_TEXT)
        return buildBriefing(BriefingInput.from(payload, latest.dateText))
    }

    /** 브리핑 문장 생성에 필요한 값만 추린 입력. 백업 JSON의 필드 이름은 앱의 SleepSessionRequest를 따른다. */
    data class BriefingInput(
        val date: String?,
        val totalSleepMinutes: Double,
        val sleepEfficiency: Int,
        val wakeCount: Int,
        val avgNoiseDb: Double?,
    ) {
        companion object {
            /** 백업 JSON에서 값을 꺼낸다. 없는 필드는 0(소음은 null)으로 본다. */
            fun from(payload: JsonNode, dateText: String?): BriefingInput = BriefingInput(
                date = dateText ?: payload["date"]?.asText(),
                totalSleepMinutes = listOf("lightSleepMinutes", "deepSleepMinutes", "remSleepMinutes")
                    .sumOf { payload[it]?.asDouble() ?: 0.0 },
                sleepEfficiency = payload["sleepEfficiency"]?.asInt() ?: 0,
                wakeCount = payload["wakeCount"]?.asInt() ?: 0,
                avgNoiseDb = payload["avgNoiseDb"]?.takeIf { it.isNumber }?.asDouble(),
            )
        }
    }

    /**
     * 수면 기록 값으로 브리핑 문장을 만든다(순수 함수).
     * - 본문: 총 수면 시간 + 수면 효율 구간별 한 줄 평가(85% 이상/70% 이상/그 미만) + 3회 이상 깼으면 각성 횟수
     * - 환경: 평균 소음 구간별 요약(35dB 미만 조용, 50dB 미만 보통, 그 이상 시끄러움)
     */
    fun buildBriefing(input: BriefingInput): SleepBriefingResponse {
        if (input.totalSleepMinutes <= 0.0) {
            return SleepBriefingResponse(briefingText = NO_SESSION_TEXT, sessionDate = input.date)
        }

        val totalMinutes = input.totalSleepMinutes.roundToInt()
        val duration = "${totalMinutes / 60}시간 ${totalMinutes % 60}분"
        val verdict = when {
            input.sleepEfficiency >= 85 -> "깊고 안정적인 밤이었어요."
            input.sleepEfficiency >= 70 -> "무난한 밤이었어요."
            else -> "뒤척임이 많았던 밤이에요. 오늘은 조금 일찍 누워 보세요."
        }
        val wake = if (input.wakeCount >= 3) " 밤사이 ${input.wakeCount}번 깼어요." else ""
        val text = "$duration 잤고 수면 효율은 ${input.sleepEfficiency}%예요. $verdict$wake"

        val noise = input.avgNoiseDb?.let { db ->
            val rounded = db.roundToInt()
            when {
                db < 35.0 -> "평균 소음 ${rounded}dB로 조용한 환경이었어요."
                db < 50.0 -> "평균 소음 ${rounded}dB로 보통 수준이었어요."
                else -> "평균 소음 ${rounded}dB로 시끄러운 편이었어요. 귀마개나 백색소음을 써 보세요."
            }
        }.orEmpty()

        return SleepBriefingResponse(briefingText = text, environmentNoiseSummary = noise, sessionDate = input.date)
    }

    companion object {
        /** 백업된 수면 기록이 없을 때의 안내 문장. */
        const val NO_SESSION_TEXT = "아직 기록된 수면이 없어요. 오늘 밤 첫 측정을 시작해 보세요."
    }
}
