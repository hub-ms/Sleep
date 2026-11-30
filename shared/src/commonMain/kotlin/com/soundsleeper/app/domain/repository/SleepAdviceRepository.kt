package com.soundsleeper.app.domain.repository

import com.soundsleeper.app.domain.model.SleepAdviceContext
import com.soundsleeper.app.util.SleepAdviceAnalyzer
import com.soundsleeper.app.domain.model.SleepAdvice

/** 수면 조언 문구와 위젯 브리핑을 가져오는 저장소. */
interface SleepAdviceRepository {
    /** 서버(LLM) 조언을 쓰는지. false면 [getAdvice]는 항상 규칙 기반 문구이고 재시도할 대상이 없다. */
    val isAiAdviceEnabled: Boolean get() = true

    /**
     * 세션 판정 결과([findings])에 대한 조언 문구. 서버(LLM) 문구를 우선하고,
     * 실패하거나 판정할 수 없으면 규칙 기반 문구로 대신한다. 서버 문구는 세션별로 캐시한다.
     */
    suspend fun getAdvice(
        sessionId: String,
        findings: List<SleepAdviceAnalyzer.Finding>,
        dayOfWeek: String = "",
        /** 사용자 맥락. 있으면 서버가 이 사람의 이번 밤에 맞춘 문장을 만든다. */
        context: SleepAdviceContext? = null,
    ): SleepAdvice

    /**
     * 위젯에 보여줄 최근 수면 브리핑 문장.
     * 서버에서 받으면 캐시해 두고, 실패하면(오프라인·무료 사용자 등) 마지막으로 받은 문장을,
     * 그것도 없으면 null을 돌려준다.
     */
    suspend fun getBriefing(): String?
}
