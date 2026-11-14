package com.soundsleeper.app.util

object PreferencesKeys {
    object Auth {
        const val ACCESS_TOKEN = "auth_access_token"
        const val REFRESH_TOKEN = "auth_refresh_token"
        const val SOCIAL_PROVIDER = "auth_social_provider"

        // 저장된 세션을 복구하기 전에 생체 인증을 요구할지. 토큰 자체는 예전부터
        // SecureStorage(AES-GCM, Keystore)로 암호화돼 있고, 이 플래그는 "꺼내 쓰기 전에
        // 사람을 한 번 확인한다"만 켠다.
        // 묻지 않는다(설정 화면에서 직접 켤 수 있어야 하는 것은 별도 과제).
        const val BIOMETRIC_PROMPT_SHOWN = "auth_biometric_prompt_shown"
    }
    object SleepMusic {
        const val LAST_PLAYED_MUSIC_NAME = "last_played_sleep_music_name"
        const val LAST_PLAYED_POSITION_SECONDS = "last_played_sleep_music_position"
        const val WAS_PLAYING = "last_sleep_music_was_playing"

        // 깊은 잠에 들면 음악을 자동으로 끌지. 예전에는 메모리에만 있어서 앱을 껐다 켜면
        // 매번 꺼진 상태로 돌아갔다. 기본값은 켬이다.
        const val AUTO_STOP_ENABLED = "sleep_music_auto_stop_enabled"

        // 프리미엄 전용: 재생 종료 타이머 길이(분). 기본 30분.
        const val SLEEP_TIMER_MINUTES = "sleep_music_timer_minutes"
        // 프리미엄 전용: 페이드아웃 길이(초). 기본 0(페이드 없음).
        const val FADE_OUT_SECONDS = "sleep_music_fade_out_seconds"
        // 프리미엄 전용: AI 추천 음원 자동 적용 여부.
        const val AUTO_RECOMMEND_ENABLED = "sleep_music_auto_recommend_enabled"
        // 사용자가 직접 음원을 선택했는지 여부. 자동 적용이 덮어쓰지 않도록 한다.
        const val MANUAL_MUSIC_SELECTED = "sleep_music_manual_selected"
    }
    object Alarm {
        const val ALARM_HOUR = "alarm_hour"
        const val ALARM_MINUTE = "alarm_minute"
        const val REMINDER_HOUR = "reminder_hour"
        const val REMINDER_MINUTE = "reminder_minute"
        const val ENABLED = "alarm_enabled"
        const val ALARM_NAME = "alarm_music_name"
        const val IS_TIMER = "alarm_is_timer"
        const val TIMER_MINUTES = "alarm_timer_minutes"
        const val SMART_ALARM_ENABLED = "alarm_smart_alarm_enabled"
        const val SMART_ALARM_RANGE = "alarm_smart_alarm_range"
        const val REMINDER_ENABLED = "reminder_enabled"
        const val VOLUME = "alarm_volume"
    }

    object Session {
        const val KEY_SESSION_ID = "session_id"
        const val KEY_START_TIME = "start_time"
        const val KEY_DURATION = "duration"
        // 저장 키를 "music_title" 에서 바꿨다. 예전에는 여기에 곡 제목이 들어가서
        // 복원된 세션이 sleep_<제목>.ogg 라는 없는 경로를 만들었다. 키를 함께 바꿔
        // 업그레이드 직후 남아 있는 옛 값(제목)은 그냥 무시되게 한다.
        const val KEY_MUSIC_NAME = "music_name"
    }

    /**
     * [WakeAlarmFallbackReceiver]/[FallbackGuard]가 Koin 없이 원시 SharedPreferences로
     * 직접 읽고 쓰는 플래그. 정상 경로(서비스 생존)와 백업 알람(콜드스타트) 사이의
     * 중복 울림/유실 안내 충돌을 막는 데만 쓴다.
     */
    object WakeAlarm {
        /** 정상 경로가 이미 알람을 울렸다는 표시 — 백업이 뒤늦게 fire돼도 무시하게 한다. */
        const val PRIMARY_FIRED = "wake_alarm_primary_fired"
        /** 콜드스타트 복구가 지금 진행 중이라는 표시 — checkForInterruptedSession()과 충돌 방지. */
        const val FALLBACK_HANDLING_SESSION_ID = "wake_alarm_fallback_handling_session_id"
    }

    object App {
        const val FIRST_LAUNCH = "app_first_launch"
        const val PERMISSION_ONBOARDING_DONE = "app_permission_onboarding_done"
        const val PENDING_SIGNUP_PAYWALL = "app_pending_signup_paywall"
    }

    /** 온보딩 설문 답. 지금은 저장만 하고, 읽어서 쓰는 곳은 없다(추천·기본값 설정에 나중에 쓸 수 있다). */
    object Onboarding {
        fun surveyAnswerKey(question: String) = "onboarding_survey_$question"
    }

    object Settings {
        const val KEY_REMINDER_ENABLED = "is_sleep_reminder_enabled"
        const val KEY_REMINDER_HOUR = "reminder_hour"
        const val KEY_REMINDER_MINUTE = "reminder_minute"
    }

    /** 언어처럼 기기 전체에 적용되는 겉모습 설정. 테마는 항상 다크로 고정이라 저장하지 않는다. */
    object Appearance {
        const val LANGUAGE = "appearance_language"
    }

    /**
     * 계정 화면의 밤하늘 별자리(별 적립)/스트릭.
     *
     * 비로그인(게스트)은 전부 로컬 전용(백엔드 동기화 없음, 재설치·기기변경 시 초기화).
     * 로그인 사용자는 서버가 단일 진실원천이고, 여기 값들은 오프라인 캐시 + 낙관적
     * 업데이트 버퍼로만 쓰인다(ProgressViewModel/ProgressRepository 참고).
     */
    object Progress {
        /** 평생 누적 별 개수 — 지금 별자리/채운 별 수는 여기서 매번 파생한다(ProgressRules.constellationProgressFor). */
        const val TOTAL_STARS = "progress_total_stars"
        /** 별 중복 지급을 막기 위해 마지막으로 센 수면 세션 날짜. */
        const val LAST_COUNTED_SESSION_DATE = "progress_last_counted_session_date"
    }
}