package com.soundsleeper.app.data.local.repository

import com.soundsleeper.app.data.remote.dto.request.WakeEventDto
import com.soundsleeper.app.data.remote.dto.request.SleepAdviceContextDto
import com.soundsleeper.app.domain.model.SleepAdviceContext
import com.russhwolf.settings.ObservableSettings
import com.soundsleeper.app.data.remote.api.SleepAdviceApi
import com.soundsleeper.app.data.remote.dto.request.SleepAdviceRequest
import com.soundsleeper.app.data.remote.dto.request.SleepFindingDto
import com.soundsleeper.app.util.SleepAdviceAnalyzer
import com.soundsleeper.app.domain.model.SleepAdvice
import com.soundsleeper.app.domain.repository.SleepAdviceRepository
import io.github.aakira.napier.Napier

/** [SleepAdviceRepository] 구현. 서버 응답을 [settings]에 캐시해 같은 요청을 반복하지 않는다. */
class SleepAdviceRepositoryImpl(
    private val api: SleepAdviceApi,
    private val settings: ObservableSettings,
    /** 출시 범위 스위치([com.soundsleeper.app.LaunchFeatures.aiAdvice]). 끄면 서버에 수면 데이터를 보내지 않는다. */
    override val isAiAdviceEnabled: Boolean = true,
): SleepAdviceRepository {
    override suspend fun getAdvice(
        sessionId: String,
        findings: List<SleepAdviceAnalyzer.Finding>,
        dayOfWeek: String,
        context: SleepAdviceContext?,
    ): SleepAdvice {
        // 맥락까지 같은 요청이어야 같은 답이다(설문을 고친 뒤에는 새로 받는다).
        val cacheKey = "sleep_advice_${sessionId}" + (context?.let { "_${it.fingerprint()}" } ?: "")
        val fallback = findings.map { it.localizedFallbackText() }.joinToString("\n\n")

        val isUnjudgeable = findings.all { it.code == SleepAdviceAnalyzer.FindingCode.INSUFFICIENT_DATA }
        if (!isAiAdviceEnabled || sessionId.isBlank() || findings.isEmpty() || isUnjudgeable) {
            return SleepAdvice(text = fallback, isFromServer = false)
        }

        cachedAdvice(cacheKey)?.let { cached ->
            return SleepAdvice(text = cached, isFromServer = true)
        }

        val request = SleepAdviceRequest(
            sessionId = sessionId,
            findings = findings.map {
                SleepFindingDto(
                    code = it.code.name,
                    severity = it.severity.name,
                    measured = it.measured,
                    threshold = it.threshold,
                    baselineValue = it.baselineValue,
                    baselineSampleCount = it.baselineSampleCount,
                )
            },
            dayOfWeek = dayOfWeek,
            context = context?.let { ctx ->
                SleepAdviceContextDto(
                    sleepScore = ctx.sleepScore,
                    totalSleepMinutes = ctx.totalSleepMinutes,
                    sleepGoalKey = ctx.sleepGoalKey,
                    concerns = ctx.concerns,
                    desiredChange = ctx.desiredChange,
                    wakeEvents = ctx.wakeEvents.map {
                        WakeEventDto(it.time, it.durationMinutes, it.noiseCaused, it.noiseDb)
                    },
                )
            },
        )

        return api.generateAdvice(request).fold(
            onSuccess = { response ->
                val text = response.adviceText.takeIf { it.isNotBlank() }
                if (text == null) {
                    SleepAdvice(text = fallback, isFromServer = false)
                } else {
                    settings.putString(cacheKey, text)
                    SleepAdvice(text = text, isFromServer = true)
                }
            },
            onFailure = {
                Napier.d("수면 조언 생성 실패, 규칙 기반 문구로 대체합니다: ${it.message}")
                SleepAdvice(text = fallback, isFromServer = false)
            }
        )
    }

    override suspend fun getBriefing(): String? =
        api.getBriefing().fold(
            onSuccess = { response ->
                response.briefingText.takeIf { it.isNotBlank() }
                    ?.also { settings.putString(BRIEFING_CACHE_KEY, it) }
            },
            onFailure = { settings.getStringOrNull(BRIEFING_CACHE_KEY) },
        )

    /** 이 요청(세션 + 맥락)에 대해 서버에서 받아 둔 조언 문구(없으면 null). */
    private fun cachedAdvice(cacheKey: String): String? =
        settings.getStringOrNull(cacheKey)?.takeIf { it.isNotBlank() }

    private companion object {
        /** 마지막으로 받은 위젯 브리핑 문장의 저장 키. */
        const val BRIEFING_CACHE_KEY = "widget_sleep_briefing"
    }
}
