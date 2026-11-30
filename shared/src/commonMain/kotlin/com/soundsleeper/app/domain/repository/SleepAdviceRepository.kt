package com.soundsleeper.app.domain.repository

/**
 * 위젯 브리핑을 가져오는 저장소.
 *
 * 리포트의 수면 개선 조언은 서버를 거치지 않는다. 기기 규칙 엔진([com.soundsleeper.app.util.SleepAdviceAnalyzer])
 * 문구를 그대로 쓴다(2026-11-30 결정: AI 조언을 규칙 기반 조언으로 대체).
 */
interface SleepAdviceRepository {
    /**
     * 위젯에 보여줄 최근 수면 브리핑 문장.
     * 서버에서 받으면 캐시해 두고, 실패하면(오프라인·무료 사용자 등) 마지막으로 받은 문장을,
     * 그것도 없으면 null을 돌려준다.
     */
    suspend fun getBriefing(): String?
}
