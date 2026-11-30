package com.soundsleeper.app.util.qa

/**
 * QA 로그(SomniQA) 이벤트 카탈로그. 테스트 목록 엑셀의 328개 시나리오 ID 와 1:N 으로 연결된다.
 * 엑셀의 '실행방식 > [로그캣]' 줄은 이 파일을 파싱해 생성하므로, ID 를 바꾸면 엑셀도 다시 만든다.
 * 모든 시나리오 ID 가 이벤트 또는 [EXTERNAL_ONLY] 에 최소 1번 나오는지는 QaEventCatalogTest 가 검사한다.
 */
enum class QaEvent(val description: String, vararg val scenarioIds: String) {
    /** 프로세스 시작(버전·OS·기기·여유 저장공간·힙) */
    APP_START(
        "프로세스 시작(버전·OS·기기·여유 저장공간·힙)",
        "AUTH01-01", "AUTH01-05", "AUTH03-01", "AUTH03-04", "AUTH04-07", "INSTALL01-01",
        "INSTALL01-02", "INSTALL01-03", "INSTALL01-04", "INSTALL01-06", "OS01-01", "OS01-05",
        "OS01-06", "SUPPORT01-04", "STAB01-08", "EDGE01-01", "EDGE01-06", "REC01-07",
        "REC01-08", "MEM01-01", "STORE01-01",
    ),
    /** 앱 포그라운드/백그라운드 전환 */
    APP_VISIBILITY(
        "앱 포그라운드/백그라운드 전환",
        "AUTH03-02", "AUTH03-03", "AUTH06-04", "SLEEP02-05", "SLEEP02-06", "NIGHT01-06",
        "NIGHT01-07", "MUSIC03-02", "MUSIC03-03", "STAB01-06", "STAB01-07", "ALARM01-03",
        "NOTIFY01-02",
    ),
    /** 화면 켜짐/꺼짐/잠금 해제 */
    SCREEN_STATE(
        "화면 켜짐/꺼짐/잠금 해제",
        "SLEEP02-04", "NIGHT01-05", "NIGHT01-08", "ALARM01-02", "AUTH03-03", "MUSIC03-01",
        "MUSICFAIL01-03",
    ),
    /** 화면 진입(라우트·하단 탭) */
    SCREEN(
        "화면 진입(라우트·하단 탭)",
        "AUTH01-01", "AUTH01-02", "AUTH01-03", "AUTH01-04", "AUTH04-03", "AUTH11-01",
        "SLEEP01-01", "MUSIC01-01", "REPORT01-01", "DEVICE01-01", "DEVICE01-02", "DEVICE01-03",
        "DEVICE01-04", "DEVICE01-05", "DEVICE01-06", "UX01-01", "UX01-05", "UX01-08",
        "STORE01-02", "STORE01-07", "MEM01-06", "STAB01-05", "SUPPORT01-01", "SUPPORT01-04",
        "PAY01-05", "PRIV01-05",
    ),
    /** 시스템 시각/시간대 변경 감지(현재 예약 알람 시각 포함) */
    TIME_CHANGE(
        "시스템 시각/시간대 변경 감지(현재 예약 알람 시각 포함)",
        "ALARM01-06", "ALARM01-07",
    ),
    /** 네트워크 연결 변화(online·transport) */
    NET_CHANGE(
        "네트워크 연결 변화(online·transport)",
        "AUTH07-01", "AUTH07-03", "AUTH07-04", "NET01-01", "NET01-02", "NET01-03",
        "NET01-04", "NET01-05", "NET01-06", "SYNC01-04", "MUSIC04-03", "MUSICFAIL01-06",
        "BILL04-06", "ANALYSIS01-08",
    ),
    /** 오디오 모드 변화(통화 중 등) */
    AUDIO_MODE(
        "오디오 모드 변화(통화 중 등)",
        "AUDIO01-01", "AUDIO01-02", "SLEEP02-07", "MUSIC03-04",
    ),
    /** 유선/블루투스 오디오 장치 연결·해제 */
    AUDIO_DEVICE(
        "유선/블루투스 오디오 장치 연결·해제",
        "AUDIO01-05", "AUDIO01-06",
    ),
    /** 충전 연결·해제, 절전 모드, 배터리 부족 */
    POWER_STATE(
        "충전 연결·해제, 절전 모드, 배터리 부족",
        "EDGE01-02", "BAT01-04", "BAT01-05", "SLEEPFAIL01-07",
    ),
    /** 기기 발열 상태 변화 */
    THERMAL(
        "기기 발열 상태 변화",
        "BAT01-04", "BAT01-06", "BAT01-07",
    ),
    /** API 응답(method·path·status·ms) — 헤더/바디는 기록하지 않음 */
    HTTP(
        "API 응답(method·path·status·ms) — 헤더/바디는 기록하지 않음",
        "AUTH02-03", "AUTH02-06", "AUTH04-06", "AUTH05-01", "AUTH05-02", "AUTH05-04",
        "AUTH05-05", "AUTH07-05", "AUTH08-03", "AUTH08-04", "AUTH08-05", "AUTH09-03",
        "AUTH11-05", "SEC01-04", "SEC01-05", "PRIV01-03", "PRIV01-06", "ANALYSIS01-07",
        "OPS01-01", "OPS01-03", "DATA01-04", "SLEEP03-03", "SYNC01-02", "SYNC01-03",
        "NET01-08",
    ),
    /** API 예외(cause=timeout/offline/other) */
    HTTP_FAIL(
        "API 예외(cause=timeout/offline/other)",
        "AUTH07-01", "AUTH07-02", "AUTH07-03", "NET01-01", "NET01-07", "OPS01-01",
        "OPS01-02", "ANALYSIS01-02", "RFAIL01-02", "RFAIL01-03", "UX01-04",
    ),
    /** 인증 상태 전이(LoggedIn/NotLoggedIn/TokenExpired) */
    AUTH_STATE(
        "인증 상태 전이(LoggedIn/NotLoggedIn/TokenExpired)",
        "AUTH01-02", "AUTH01-05", "AUTH02-08", "AUTH03-01", "AUTH03-04", "AUTH03-05",
        "AUTH04-01", "AUTH04-07", "AUTH06-04", "AUTH09-04", "AUTH09-05", "INSTALL01-03",
    ),
    /** 소셜 로그인 시작/결과(provider·newUser·reason) */
    LOGIN(
        "소셜 로그인 시작/결과(provider·newUser·reason)",
        "AUTH02-01", "AUTH02-02", "AUTH02-03", "AUTH02-04", "AUTH02-05", "AUTH02-06",
        "AUTH02-07", "AUTH02-08", "AUTH04-09", "AUTH06-05", "AUTH07-01", "AUTH07-02",
        "AUTH07-05", "AUTH08-02", "AUTH08-05", "AUTH09-01", "AUTH09-02", "AUTH10-07",
        "AUTH11-06", "UX01-03", "STORE01-01", "SUPPORT01-01",
    ),
    /** 로그인 버튼 연속 터치 차단 */
    LOGIN_DUP_BLOCKED(
        "로그인 버튼 연속 터치 차단",
        "AUTH07-06", "UX01-04",
    ),
    /** 소셜 로그인 취소 */
    SOCIAL_CANCEL(
        "소셜 로그인 취소",
        "AUTH08-01",
    ),
    /** 토큰 갱신 결과(status·result) */
    TOKEN_REFRESH(
        "토큰 갱신 결과(status·result)",
        "AUTH05-02", "AUTH05-03", "AUTH05-04", "AUTH05-05", "AUTH06-01", "AUTH06-02",
        "AUTH06-03", "AUTH04-08", "AUTH09-05",
    ),
    /** 로컬 토큰 삭제(reason) */
    SESSION_CLEARED(
        "로컬 토큰 삭제(reason)",
        "AUTH04-04", "AUTH04-05", "AUTH06-01", "AUTH06-02", "AUTH06-03", "AUTH06-04",
        "AUTH11-04", "PRIV01-03",
    ),
    /** 로그아웃(서버 결과·로컬 정리) */
    LOGOUT(
        "로그아웃(서버 결과·로컬 정리)",
        "AUTH04-02", "AUTH04-04", "AUTH04-05", "AUTH09-04",
    ),
    /** 소셜 계정 연결/해제/목록 */
    SOCIAL_LINK(
        "소셜 계정 연결/해제/목록",
        "AUTH10-01", "AUTH10-02", "AUTH10-03", "AUTH10-04", "AUTH10-05", "AUTH10-06",
    ),
    /** 회원 탈퇴 단계(enter/cancel/ok/fail/restore) */
    WITHDRAW(
        "회원 탈퇴 단계(enter/cancel/ok/fail/restore)",
        "AUTH11-01", "AUTH11-02", "AUTH11-03", "AUTH11-04", "AUTH11-05", "AUTH11-06",
        "AUTH11-07", "PRIV01-03", "PRIV01-04", "DATA01-06", "SEC01-05",
    ),
    /** 로컬 데이터 정리 범위(남은 수면 기록 수 포함) */
    DATA_CLEARED(
        "로컬 데이터 정리 범위(남은 수면 기록 수 포함)",
        "DATA01-05", "DATA01-06", "DATA01-09", "PRIV01-02", "AUTH11-07", "EDGE01-06",
        "ANALYSIS01-07",
    ),
    /** 권한 상태/요청 결과(type·granted) */
    PERM_RESULT(
        "권한 상태/요청 결과(type·granted)",
        "SLEEP01-02", "SLEEP01-03", "SLEEP01-04", "SLEEP01-05", "PERM01-02", "PERM01-03",
        "PERM01-04", "PRIV01-01", "UX01-01", "UX01-02", "NOTIFY01-04", "NOTIFY01-05",
        "OS01-02", "STORE01-07",
    ),
    /** 수면 측정 시작(sessionId·startAt·mock) */
    TRACK_START(
        "수면 측정 시작(sessionId·startAt·mock)",
        "SLEEP01-03", "SLEEP02-01", "SLEEP02-02", "SLEEPFAIL01-01", "SLEEPFAIL01-02", "SLEEPFAIL01-08",
        "NIGHT01-01", "NIGHT01-02", "NIGHT01-03", "NIGHT01-04", "PERM01-04", "DATA01-03",
        "NET01-01", "UX01-05", "STORE01-02", "OS01-03", "OS01-04", "EDGE01-02",
    ),
    /** 측정 시작 차단(reason) */
    TRACK_BLOCKED(
        "측정 시작 차단(reason)",
        "SLEEP01-04", "PRIV01-01", "PERM01-02", "PERM01-03", "SLEEPFAIL01-01", "SUPPORT01-03",
    ),
    /** Foreground Service 생명주기(create/start/sticky_restart/task_removed/destroy) */
    FGS(
        "Foreground Service 생명주기(create/start/sticky_restart/task_removed/destroy)",
        "SLEEPFAIL01-02", "SLEEPFAIL01-04", "OS01-03", "OS01-04", "REC01-01", "REC01-02",
        "NIGHT01-06",
    ),
    /** 마이크 녹음 시작/실패/중지(fileWrite=false) */
    MIC(
        "마이크 녹음 시작/실패/중지(fileWrite=false)",
        "SLEEP02-03", "SLEEPFAIL01-03", "PERM01-01", "AUDIO01-01", "AUDIO01-02", "AUDIO01-04",
        "AUDIO01-05", "AUDIO01-06", "SLEEP03-04", "DATA01-07", "PRIV01-01",
    ),
    /** 측정 중 10분 하트비트(elapsedMin·windows·heapMb·mic) */
    TRACK_HEARTBEAT(
        "측정 중 10분 하트비트(elapsedMin·windows·heapMb·mic)",
        "NIGHT01-01", "NIGHT01-02", "NIGHT01-03", "NIGHT01-04", "NIGHT01-05", "NIGHT01-06",
        "NIGHT01-07", "NIGHT01-08", "NIGHT01-10", "BAT01-01", "BAT01-02", "BAT01-03",
        "BAT01-04", "BAT01-05", "BAT01-06", "BAT01-07", "MEM01-02", "MEM01-03",
        "MEM01-04", "MEM01-05", "STAB01-01", "STAB01-02", "STAB01-03", "STAB01-04",
        "SLEEP02-04", "SLEEP02-05", "SLEEP02-06", "NET01-02", "NET01-03", "EDGE01-02",
        "OS01-04", "AUDIO01-03", "NOTI01-01", "DEVICE01-06",
    ),
    /** 수면 측정 종료(startAt·endAt·durMin·result) */
    TRACK_STOP(
        "수면 측정 종료(startAt·endAt·durMin·result)",
        "SLEEP03-01", "SLEEP03-02", "SLEEPFAIL01-05", "SLEEPFAIL01-06", "NIGHT01-09", "NIGHT01-10",
        "DATA01-03", "REC01-04", "NET01-04", "ANALYSIS01-03", "ANALYSIS01-04", "ANALYSIS01-05",
        "MEM01-05", "STAB01-07",
    ),
    /** 중단 세션 복구 판정(result) */
    RECOVER(
        "중단 세션 복구 판정(result)",
        "REC01-01", "REC01-02", "REC01-03", "REC01-07", "REC01-09", "SLEEPFAIL01-04",
        "SLEEPFAIL01-07", "SLEEPFAIL01-08",
    ),
    /** 재부팅 후 알람·알림 재등록 */
    BOOT_REARM(
        "재부팅 후 알람·알림 재등록",
        "ALARM01-05", "EDGE01-05", "REC01-03",
    ),
    /** 수면 분석 결과(ok/fail·reason) */
    ANALYZE(
        "수면 분석 결과(ok/fail·reason)",
        "SLEEP04-01", "SLEEP04-02", "SLEEP04-03", "ANALYSIS01-01", "ANALYSIS01-02", "ANALYSIS01-03",
        "ANALYSIS01-04", "ANALYSIS01-05", "ANALYSIS01-06", "REC01-05", "NIGHT01-09", "SLEEPFAIL01-06",
        "UX01-06", "RFAIL01-01",
    ),
    /** 수면 기록 로컬 저장·서버 동기화(step·result) */
    SESSION_SAVE(
        "수면 기록 로컬 저장·서버 동기화(step·result)",
        "SLEEP03-03", "DATA01-01", "DATA01-02", "DATA01-04", "DATA01-08", "SYNC01-01",
        "SYNC01-02", "SYNC01-03", "SYNC01-04", "SYNC01-05", "NET01-04", "NET01-05",
        "NET01-06", "REC01-04", "REC01-06", "REC01-09", "NIGHT01-09",
    ),
    /** 리포트/기록 조회(range·count·state) */
    REPORT_LOAD(
        "리포트/기록 조회(range·count·state)",
        "REPORT01-01", "REPORT01-02", "REPORT01-03", "REPORT01-04", "REPORT02-01", "REPORT02-02",
        "REPORT02-03", "REPORT02-04", "REPORT02-05", "REPORT03-01", "REPORT03-02", "REPORT03-03",
        "REPORT03-04", "REPORT03-05", "REPORT03-06", "REPORT03-07", "RFAIL01-01", "RFAIL01-02",
        "RFAIL01-03", "RFAIL01-04", "RFAIL01-05", "RFAIL01-06", "RFAIL01-07", "RFAIL01-08",
        "SYNC01-01", "SYNC01-06", "INSTALL01-04", "REC01-08", "AUTH01-04", "UX01-06",
        "ANALYSIS01-01", "ANALYSIS01-08", "STAB01-08",
    ),
    /** 기상 알람 예약(at·exact) */
    ALARM_SCHEDULE(
        "기상 알람 예약(at·exact)",
        "ALARM01-01", "ALARM01-05", "ALARM01-06", "ALARM01-07", "ALARM01-09", "ALARM01-10",
        "EDGE01-04", "EDGE01-05",
    ),
    /** 기상 알람 취소 */
    ALARM_CANCEL(
        "기상 알람 취소",
        "ALARM01-10",
    ),
    /** 기상 알람 실행(path·scheduledAt·deltaSec) */
    ALARM_FIRE(
        "기상 알람 실행(path·scheduledAt·deltaSec)",
        "ALARM01-01", "ALARM01-02", "ALARM01-03", "ALARM01-04", "ALARM01-05", "ALARM01-06",
        "ALARM01-07", "ALARM01-08", "ALARM01-09", "AUDIO01-03", "EDGE01-02", "EDGE01-03",
        "EDGE01-04", "EDGE01-05", "OS01-05",
    ),
    /** 알람 실행 생략(reason) */
    ALARM_SKIP(
        "알람 실행 생략(reason)",
        "ALARM01-07", "ALARM01-09", "ALARM01-10",
    ),
    /** 알람 끄기 */
    ALARM_STOP(
        "알람 끄기",
        "ALARM01-01", "ALARM01-10",
    ),
    /** 취침 알림 예약/취소 */
    NOTI_SCHEDULE(
        "취침 알림 예약/취소",
        "NOTIFY01-01", "NOTIFY01-05", "NOTIFY01-06", "EDGE01-04", "EDGE01-05",
    ),
    /** 알림 표시 */
    NOTI_POST(
        "알림 표시",
        "NOTIFY01-01", "NOTIFY01-02", "NOTIFY01-03", "NOTIFY01-05", "NOTIFY01-06", "NOTI01-01",
        "EDGE01-03",
    ),
    /** 알림 권한 없음으로 미표시 */
    NOTI_SUPPRESSED(
        "알림 권한 없음으로 미표시",
        "NOTIFY01-04",
    ),
    /** 알림/위젯 탭으로 진입(source) */
    NOTI_OPEN(
        "알림/위젯 탭으로 진입(source)",
        "NOTIFY01-07",
    ),
    /** 구독 상품 조회(ids·tier) */
    BILL_PRODUCTS(
        "구독 상품 조회(ids·tier)",
        "BILL01-01", "BILL01-02", "BILL01-03", "BILL01-04", "PAY01-01", "PAY01-02",
        "STORE01-08",
    ),
    /** 결제창 실행(planId) */
    BILL_LAUNCH(
        "결제창 실행(planId)",
        "BILL02-01", "BILL02-02", "BILL04-02",
    ),
    /** 결제 결과(ok/cancel/pending/error) */
    BILL_RESULT(
        "결제 결과(ok/cancel/pending/error)",
        "BILL02-03", "BILL02-04", "BILL03-01", "BILL04-02", "PAY01-03", "UX01-07",
        "SUPPORT01-02",
    ),
    /** 서버 구매 검증 결과 */
    BILL_VERIFY(
        "서버 구매 검증 결과",
        "BILL03-02", "BILL03-03", "PAY01-04", "BILL04-06",
    ),
    /** 구매 복원 결과 */
    BILL_RESTORE(
        "구매 복원 결과",
        "BILL04-01", "BILL04-06", "PAY01-03", "PAY01-04", "SUPPORT01-02",
    ),
    /** 프리미엄 권한 변화(premium) */
    PREMIUM_CHANGED(
        "프리미엄 권한 변화(premium)",
        "BILL03-01", "BILL03-04", "BILL04-03", "BILL04-04", "BILL04-05", "MUSIC01-04",
        "MUSICFAIL01-07",
    ),
    /** 음악 재생/일시정지/변경/오류 */
    MUSIC_PLAYER(
        "음악 재생/일시정지/변경/오류",
        "MUSIC01-02", "MUSIC01-03", "MUSIC02-01", "MUSIC02-02", "MUSIC02-03", "MUSIC02-04",
        "MUSIC02-05", "MUSIC02-06", "MUSIC03-01", "MUSIC03-02", "MUSIC03-03", "MUSIC03-04",
        "MUSIC04-03", "MUSICFAIL01-01", "MUSICFAIL01-02", "MUSICFAIL01-03", "MUSICFAIL01-06",
    ),
    /** 수면 음악 타이머 설정/만료 */
    MUSIC_TIMER(
        "수면 음악 타이머 설정/만료",
        "MUSIC04-01", "MUSIC04-02", "MUSICFAIL01-04", "MUSICFAIL01-05",
    ),
    /** 프리미엄 잠금으로 재생 차단 */
    MUSIC_LOCKED(
        "프리미엄 잠금으로 재생 차단",
        "MUSIC01-04", "MUSICFAIL01-07",
    ),
    /** 고객지원 채널 열기 */
    SUPPORT_OPEN(
        "고객지원 채널 열기",
        "SUPPORT01-01", "SUPPORT01-02", "SUPPORT01-03", "SUPPORT01-05",
    ),
    /** 약관·개인정보처리방침 열기 */
    LEGAL_OPEN(
        "약관·개인정보처리방침 열기",
        "STORE01-03", "STORE01-04",
    );

    companion object {
        /** 앱 코드에 판정 지점이 없어 로그캣으로는 확인할 수 없는 시나리오(외부 콘솔·서버·스토어). */
        val EXTERNAL_ONLY: Map<String, String> = mapOf(
            "STORE01-05" to "Play Console Data safety 선언 대조",
            "STORE01-06" to "Play Console Health apps 선언 대조",
            "STORE01-09" to "외부 웹 계정 삭제 페이지",
            "OPS01-04" to "Crashlytics 콘솔",
            "OPS01-05" to "DB 백업·복구(서버)",
            "INSTALL01-05" to "Play 스토어 업데이트 과정",
            "SEC01-01" to "앱 전체 로그 검사(qa_adb.sh logscan)",
            "SEC01-02" to "앱 전체 로그 검사(qa_adb.sh logscan)",
            "SEC01-03" to "앱 전체 로그 검사(qa_adb.sh logscan)",
            "SEC01-06" to "서버(Cloud Run) 로그",
            "DATA01-10" to "서버 DB·스토리지·로그",
        )
    }
}
