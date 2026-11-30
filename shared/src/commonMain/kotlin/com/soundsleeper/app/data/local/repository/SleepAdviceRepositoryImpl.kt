package com.soundsleeper.app.data.local.repository

import com.russhwolf.settings.ObservableSettings
import com.soundsleeper.app.data.remote.api.SleepAdviceApi
import com.soundsleeper.app.domain.repository.SleepAdviceRepository

/** [SleepAdviceRepository] 구현. 마지막으로 받은 브리핑을 [settings]에 캐시해 오프라인에서도 보여준다. */
class SleepAdviceRepositoryImpl(
    private val api: SleepAdviceApi,
    private val settings: ObservableSettings,
): SleepAdviceRepository {
    override suspend fun getBriefing(): String? =
        api.getBriefing().fold(
            onSuccess = { response ->
                response.briefingText.takeIf { it.isNotBlank() }
                    ?.also { settings.putString(BRIEFING_CACHE_KEY, it) }
            },
            onFailure = { settings.getStringOrNull(BRIEFING_CACHE_KEY) },
        )

    private companion object {
        /** 마지막으로 받은 위젯 브리핑 문장의 저장 키. */
        const val BRIEFING_CACHE_KEY = "widget_sleep_briefing"
    }
}
