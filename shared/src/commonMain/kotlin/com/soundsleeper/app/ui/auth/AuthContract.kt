package com.soundsleeper.app.ui.auth

import com.soundsleeper.app.domain.model.User
import com.soundsleeper.app.enum_.AuthProvider

/** 로그인·계정·탈퇴 흐름의 MVI 계약. */
object AuthContract {
    /** 로그인 상태, 사용자, 연결된 로그인 수단, 각종 안내 문구와 진행 상태. */
    data class State(
        val user: User? = null,
        val token: String?  = null,
        val from: String? = null,
        val isLoading: Boolean = false,
        val isAuthenticated: Boolean = false,
        /**
         * observeAuthStatus() 파이프라인이 앱 시작 후 최초 1회라도 상태를 흘렸는지.
         * SplashScreen이 "아직 세션 복원 중인지"와 "복원됐지만 게스트인지"를 구분하는 데 쓴다 —
         * isLoading은 이 파이프라인에서 실질적으로 쓰이지 않아(AuthStatus.Loading이 resolve()에서
         * 나오지 않음) 이 용도로 쓸 수 없다.
         */
        val hasResolvedInitialAuthStatus: Boolean = false,
        val message: String? = null,
        val userType: User.AuthInfo = User.AuthInfo.Guest,
        val primaryProvider: AuthProvider? = null,
        val connectedProviders: Set<AuthProvider > = emptySet(),
        /** 서버가 마지막 로그인 수단 해제를 거부했을 때(409) 띄우는 차단 안내 문구. */
        val lastAuthMethodBlockMessage: String? = null,
        /**
         * 탈퇴한 계정으로 로그인했을 때 띄울 안내. 유예 기간이 남았으면 복구 여부를 묻고,
         * 지났으면 다시 가입하라고만 알린다.
         */
        val withdrawnAccountMessage: String? = null,
        /** 복구가 가능한 상태인지. 복구 버튼을 보여줄지 결정한다. */
        val isWithdrawnAccountRestorable: Boolean = false,
        /** 복구 확인을 받고 다시 로그인할 때 쓸 provider. */
        val withdrawnAccountProvider: AuthProvider? = null,
        val isProfileImageUploading: Boolean = false,

        val withdrawStep: WithdrawStep = WithdrawStep.NONE,
        val withdrawReason: String? = null,
        /** "데이터 초기화" 확인 다이얼로그를 띄울지. */
        val showResetDataDialog: Boolean = false,
        /** 데이터 초기화가 실패한 이유. null 이 아니면 실패 안내 팝업을 띄운다. */
        val resetDataError: String? = null,
        /** 닉네임 변경 요청이 서버에서 처리 중인지(편집 대화상자의 저장 버튼을 막는다). */
        val isUpdatingNickname: Boolean = false,
        /** 마지막 닉네임 변경이 실패한 이유. null 이 아니면 실패 안내 팝업을 띄우고, 닫거나 다시 입력하면 지운다. */
        val nicknameError: String? = null,
        /** 오늘(또는 어제)부터 거슬러 연속으로 수면을 측정한 날수. 계정 화면 닉네임 카드에 보여 준다. */
        val sleepStreakDays: Int = 0,
        /** 최근 1년 측정한 날 → 그날 점수. 계정 화면 연속 측정 배지 아래 달력이 쓴다. */
        val sleepCalendarScores: Map<kotlinx.datetime.LocalDate, Int> = emptyMap(),
    )
    /** 로그인·계정 화면의 사용자 동작. */
    sealed class Intent {
        // 소셜 로그인
        data class SocialLoginClicked(val provider: AuthProvider) : Intent()
        // 다른 소셜 계정 연결
        data class SocialConnectClicked(val provider: AuthProvider) : Intent()
        // 다른 소셜 계정 해제
        data class SocialDisConnectClicked(val provider: AuthProvider) : Intent()
        // 게스트 로그인
        object GuestLoginClicked: Intent()
        // 스토어 심사 계정 로그인(가입 화면 3탭). 자격증명은 빌드에 주입된 AppConfig 값이다.
        data class ReviewerLoginSubmitted(val email: String, val password: String) : Intent()

        // 계정 복구 취소
        object WithdrawnAccountDismissed : Intent()
        // 계정 복구
        object WithdrawnAccountRestoreConfirmed : Intent()

        // 닉네임 변경(계정 설정 화면의 편집 대화상자에서 저장)
        data class UpdateNickname(val nickname: String) : Intent()
        // 닉네임 편집 대화상자를 닫거나 다시 입력하기 시작해 이전 오류 문구를 지운다
        data object NicknameErrorCleared : Intent()

        // 로그아웃
        object LogoutClicked: Intent()
        // 회원탈퇴 이유 선택
        data class SelectWithdrawReason(val reason: String) : Intent()
        // 탈퇴 대안 중 "수면 리포트가 정확하지 않은 것 같아요" 선택 → 수면 측정 가이드로.
        object AlternativeGuideClicked: Intent()
        // 1:1 문의하기 클릭
        object AlternativeSupportClicked: Intent()
        // 탈퇴 대안 중 "개인정보/데이터 보안이 걱정돼요" 선택 → 계정은 두고 데이터만
        // 초기화할 수 있는 계정 화면으로 보낸다.
        object AlternativePrivacyClicked: Intent()
        // 회원탈퇴 확인
        object WithdrawConfirmed : Intent()
        // 데이터 초기화 버튼 클릭 (확인 다이얼로그를 띄운다)
        data object ResetDataClicked : Intent()
        // 데이터 초기화 확인
        data object ResetDataConfirmed : Intent()
        // 데이터 초기화 취소
        data object ResetDataCancelled : Intent()
        /** 데이터 초기화 실패 팝업을 닫는다. */
        data object ResetDataErrorDismissed : Intent()

        // 토스트/에러 문구를 한 번 보여준 뒤 지운다
        data object MessageShown : Intent()
        // 마지막 로그인 수단 해제 차단 안내를 닫는다
        data object LastAuthMethodBlockDismissed : Intent()
        /** 계정 화면에 들어왔다(서버에서 연결된 로그인 수단을 다시 받는다). */
        data object AccountScreenShown : Intent()
    }

    /** 로그인·탈퇴 뒤의 화면 이동. */
    sealed class Effect {
        /** 홈으로 간다(로그인·로그아웃·게스트 시작 후). */
        object NavigateToHome : Effect()
        /** 신규 가입 직후 환영 로딩 화면으로 간다. */
        object NavigateToSignUpLoading : Effect()
        /** 탈퇴 대안으로 수면 측정 가이드를 연다. */
        object NavigateToSleepGuide : Effect()
        /** 탈퇴 대안으로 데이터 초기화가 있는 계정 화면을 연다. */
        object NavigateToDataReset : Effect()
        /** "데이터 초기화"가 끝났다 — 화면이 리포트/캘린더를 새로 읽어야 한다. */
        object DataResetCompleted : Effect()
    }
}
/** 회원탈퇴 요청의 진행 상태. 탈퇴 화면이 DONE을 보면 완료 화면으로 넘어간다. */
enum class WithdrawStep {
    /** 아직 요청하지 않았거나 초기화된 상태. */
    NONE,
    /** 서버 탈퇴 요청 성공. */
    DONE,
    /** 서버 탈퇴 요청 실패(화면에 오류 안내). */
    FAILED,
}