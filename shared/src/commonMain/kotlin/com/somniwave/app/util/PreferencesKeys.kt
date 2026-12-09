package com.somniwave.app.util

/**
 * 앱 설정 저장소(multiplatform-settings) 키 모음. 같은 키를 여러 곳에서 문자열로 직접 쓰다
 * 오타로 값이 갈라지는 일을 막기 위해 모든 키를 여기서만 정의한다.
 */
object PreferencesKeys {
    /** 로그인 토큰과 로그인 수단. */
    object Auth {
        const val ACCESS_TOKEN = "auth_access_token"
        const val REFRESH_TOKEN = "auth_refresh_token"
        const val SOCIAL_PROVIDER = "auth_social_provider"
        const val LAST_USED_PROVIDER = "auth_last_used_provider"
    }
    /** 서버 DB와 별개로 기기에 두는 프로필 값(LocalProfileStore). */
    object Profile {
        /** 회원번호(CS 문의용). 로그아웃·탈퇴 때 지운다. */
        const val MEMBER_NUMBER = "profile_member_number"
        /** 게스트 회원번호(기기에서 생성). 로그아웃해도 남긴다. */
        const val GUEST_MEMBER_NUMBER = "profile_guest_member_number"
    }
    /** 수면 음악 재생 상태와 프리미엄 재생 설정. */
    object SleepMusic {
        const val LAST_PLAYED_MUSIC_NAME = "last_played_sleep_music_name"
        const val LAST_PLAYED_POSITION_SECONDS = "last_played_sleep_music_position"
        const val WAS_PLAYING = "last_sleep_music_was_playing"

        // 깊은 잠에 들면 음악을 자동으로 끌지. 예전에는 메모리에만 있어서 앱을 껐다 켜면
        // 매번 꺼진 상태로 돌아갔다. 기본값은 켬이다.
        const val AUTO_STOP_ENABLED = "sleep_music_auto_stop_enabled"

        // 측정할 때 수면 음악을 함께 틀지(홈 토글). 기본 켬.
        const val MUSIC_ENABLED = "sleep_music_enabled"

        // 측정 중 음원 위에 모노럴비트 레이어를 겹칠지(프리미엄, 측정 화면 토글). 기본 켬.
    }
    /** 진행 중인 측정 세션(프로세스가 죽었다 살아날 때 복원용). */
    object Session {
        const val KEY_SESSION_ID = "session_id"
        const val KEY_START_TIME = "start_time"
        const val KEY_DURATION = "duration"
        // 저장 키를 "music_title" 에서 바꿨다. 예전에는 여기에 곡 제목이 들어가서
        // 복원된 세션이 sleep_<제목>.ogg 라는 없는 경로를 만들었다. 키를 함께 바꿔
        // 업그레이드 직후 남아 있는 옛 값(제목)은 그냥 무시되게 한다.
        const val KEY_MUSIC_NAME = "music_name"
        /** 이 측정에서 기상 알람이 켜져 있는지. 꺼져 있으면 재부팅 후에도 백업 알람을 다시 걸지 않는다. */
        const val KEY_ALARM_ENABLED = "alarm_enabled"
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

    /** 앱 전역 상태 표시(첫 실행, 가입 직후 페이월, 측정 가이드 노출 여부). */
    object App {
        const val FIRST_LAUNCH = "app_first_launch"
        const val PENDING_SIGNUP_PAYWALL = "app_pending_signup_paywall"
        /** 첫 수면 측정 때 수면 측정 가이드 안내 화면을 이미 보여줬는지. 한 번 보면 다시 끼어들지 않는다. */
        const val MEASUREMENT_GUIDE_SEEN = "app_measurement_guide_seen"
    }

    /** 온보딩 설문 답. [ReportViewModel]이 읽어 데모 리포트의 수면 프로필 가중치(DemoProfileBias)로 쓴다. */
    object Onboarding {
        /** 온보딩 설문 문항별 답의 저장 키. */
        fun surveyAnswerKey(question: String) = "onboarding_survey_$question"
    }

    /** 취침 알림 설정. */
    object Settings {
        const val KEY_REMINDER_ENABLED = "is_sleep_reminder_enabled"
        const val KEY_REMINDER_HOUR = "reminder_hour"
        const val KEY_REMINDER_MINUTE = "reminder_minute"
    }
}
