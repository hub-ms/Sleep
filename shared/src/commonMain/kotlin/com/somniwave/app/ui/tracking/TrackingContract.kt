package com.somniwave.app.ui.tracking

import com.somniwave.app.domain.model.EnvironmentFeature
import com.somniwave.app.enum_.PredictionStageType
import kotlinx.datetime.LocalDateTime


/** 수면 측정 흐름의 MVI 계약. */
object TrackingContract {
    /** 측정 중 여부, 세션 정보, 현재 단계, 환경 기록, 알람 울림, mock 데이터 여부. */
    data class State(
        val isFinished: Boolean = false,
        val finishedSessionId: String? = null,
        val isTracking: Boolean = false,
        val trackingStartTime: LocalDateTime = LocalDateTime(2000, 1, 1, 23, 0, 0),
        val trackingEndTime: LocalDateTime = LocalDateTime(2000, 1, 2, 7, 0, 0),
        val isAlarmTriggered: Boolean = false,
        /**
         * 이 측정에서 기상 알람을 울릴지. 측정 시작 시 저장된 알람 설정으로 정해지고, 측정 중 켜고 끌 수 있다.
         * false 면 종료 시각이 와도·스마트 알람 판정이 나와도 울리지 않는다.
         */
        val isWakeAlarmEnabled: Boolean = true,
        val musicName: String? = null,

        val sleepLatencyMinutes: Int = 0,

        val elapsedMillis: Long = 0,
        val durationMillis: Long = 0,
        val sessionId: String? = null,
        val currentSleepStageType: PredictionStageType = PredictionStageType.AWAKE,
        /** 측정 중 화면 표시용 단계([com.somniwave.app.util.LiveStageStabilizer]). 알람·음악 로직은 위 원래 단계를 쓴다. */
        val displaySleepStageType: PredictionStageType = PredictionStageType.AWAKE,

        val avgNoise: Float = 32f,
        val isNoiseDanger: Boolean = false,

        val environmentHistory: List<EnvironmentFeature.Snapshot> = emptyList(),

        val permissionDenied: Boolean = false,

        /** 실제 모델이 없어 mock 수면단계로 측정 중/완료됐는지. 내부테스트 안전배지 표시용. */
        val isMockData: Boolean = false,

        /**
         * 측정은 끝났지만(리포트 저장 완료) 기상 알람만 기다리는 "알람 대기 모드". 기상 시각 전에
         * 측정 종료를 눌렀거나 알람을 켠 채로 끝냈을 때 들어간다. 알람을 끄면 풀린다.
         */
        val isAlarmStandby: Boolean = false,
        /** 배터리가 부족해 수면 분석(마이크·센서)을 멈추고 알람만 지키는 중. */
        val isLowBatteryMode: Boolean = false,
    )

    /** 측정 화면이 TrackingViewModel에 보낼 수 있는 요청들. */
    sealed class Intent {
        /** 홈 화면 "수면 시작" 버튼에서 보내는, 측정을 실제로 시작하는 요청. */
        data class StartTracking(val durationMillis: Long, val musicName: String?) : Intent()
        /** 측정을 저장하지 않고 취소하는 요청(종료 다이얼로그에서 5분 미만일 때). */
        /** 측정을 정상적으로 끝내고 분석/저장까지 진행하는 요청. */
        object FinishTracking : Intent()
    }

    /** TrackingViewModel이 UI(네비게이션)에 보내는 화면 전환 신호들. */
    sealed class Effect {
        /** 측정이 실제로 시작되어 측정 화면으로 이동해야 할 때. */
        data class NavigateToTracking(val durationMillis: Long, val sessionId: String) : Effect()
        /** 측정/분석이 끝나 리포트 화면으로 이동해야 할 때(sessionId는 분석 실패 시 null일 수 있음). */
        data class NavigateToReport(val sessionId: String?) : Effect()

        /** 측정을 취소했거나 세션이 너무 짧아 홈으로 돌아가야 할 때. */
        object NavigateToHome: Effect()
        /** 알람 시각이 되어 기상 화면으로 이동해야 할 때. */
        data class NavigateToWakeUp(val sessionId: String) : Effect()

        /** 측정 시작 시 마이크(RECORD_AUDIO) 권한이 없어 측정을 시작하지 못했을 때. 홈 화면이 권한 안내 대화상자를 띄운다. */
        object NavigateToPermissionGuide : Effect()

        /** 프로세스가 강제 종료되어 지난 측정이 중단된 채로 다시 열렸을 때, 사용자에게 안내해야 할 때. */
        object ShowInterruptedSessionNotice : Effect()
    }
}

/**
 * 실제 측정 시각이 들어왔는지. 기본값(2000년 23:00~07:00)이 먼저 그려지면 원형 타이머가 8시간 기준으로
 * 차올랐다 실제 값으로 되돌아가고 알람 시각도 07:00에서 튀었다 — 실제 값이 오기 전엔 둘 다 그리지 않는다.
 */
val TrackingContract.State.isTimeLoaded: Boolean
    get() = trackingStartTime.year > 2000
