package com.soundsleeper.app.ui.auth

import com.soundsleeper.app.domain.model.User
import com.soundsleeper.app.enum_.AuthProvider

object AuthContract {
    data class State(
        val user: User? = null,
        val token: String?  = null,
        val from: String? = null,
        val isLoading: Boolean = false,
        val isAuthenticated: Boolean = false,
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
        /** 이메일 연결이 끝났을 때 띄울 성공 안내. */
        val emailConnectedMessage: String? = null,
        /** 복구 확인을 받고 다시 로그인할 때 쓸 provider. */
        val withdrawnAccountProvider: AuthProvider? = null,
        val isProfileImageUploading: Boolean = false,

        val withdrawStep: WithdrawStep = WithdrawStep.NONE,
        val withdrawReason: String? = null,
        /** "데이터 초기화" 확인 다이얼로그를 띄울지. */
        val showResetDataDialog: Boolean = false,
    )
    sealed class Intent {
        // 소셜 로그인
        data class SocialLoginClicked(val provider: AuthProvider) : Intent()
        // 다른 소셜 계정 연결
        data class SocialConnectClicked(val provider: AuthProvider) : Intent()
        // 다른 소셜 계정 해제
        data class SocialDisConnectClicked(val provider: AuthProvider) : Intent()
        // 게스트 로그인
        object GuestLoginClicked: Intent()

        // 계정 복구 취소
        object WithdrawnAccountDismissed : Intent()
        // 계정 복구
        object WithdrawnAccountRestoreConfirmed : Intent()

        // 닉네임 변경
        data class UpdateNickname(val nickname: String) : Intent()

        // 로그아웃
        object LogoutClicked: Intent()
        // 로그아웃 확인
        object LogoutConfirmed: Intent()
        // 로그아웃 취소
        object LogoutCancelled: Intent()
        // 회원탈퇴
        object WithdrawClicked: Intent()
        // 회원탈퇴 이유 선택
        data class SelectWithdrawReason(val reason: String) : Intent()
        // 탈퇴 대안 중 "원하는 수면 개선 효과를 보지 못했어요" 선택 → 수면 루틴 가이드로.
        object AlternativeTipClicked: Intent()
        // 탈퇴 대안 중 "수면 리포트가 정확하지 않은 것 같아요" 선택 → 수면 측정 가이드로.
        object AlternativeGuideClicked: Intent()
        // 1:1 문의하기 클릭
        object AlternativeSupportClicked: Intent()
        // 탈퇴 대안 중 "개인정보/데이터 보안이 걱정돼요" 선택 → 계정은 두고 데이터만
        // 초기화할 수 있는 계정 화면으로 보낸다.
        object AlternativePrivacyClicked: Intent()
        // 회원탈퇴 확인
        object WithdrawConfirmed : Intent()
        // 회원탈퇴 취소
        object WithdrawCancelled: Intent()
        // 데이터 초기화 버튼 클릭 (확인 다이얼로그를 띄운다)
        data object ResetDataClicked : Intent()
        // 데이터 초기화 확인
        data object ResetDataConfirmed : Intent()
        // 데이터 초기화 취소
        data object ResetDataCancelled : Intent()

        // 토스트/에러 문구를 한 번 보여준 뒤 지운다
        data object MessageShown : Intent()
        // 마지막 로그인 수단 해제 차단 안내를 닫는다
        data object LastAuthMethodBlockDismissed : Intent()
        data object AccountScreenShown : Intent()
    }

    sealed class Effect {
        object NavigateToHome : Effect()
        object NavigateToSignUpLoading : Effect()
        object LaunchInAppReview : Effect()
        object NavigateToSleepGuide : Effect()
        object NavigateToDataReset : Effect()
    }
}
enum class WithdrawStep {
    NONE,           // 기본
    WARNING,
    DONE,           // 탈퇴 성공
    FAILED          // 탈퇴 실패
}