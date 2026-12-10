package com.somniwave.app.domain.repository

import com.somniwave.app.domain.model.AuthStatus
import com.somniwave.app.data.remote.dto.response.AuthInfoResponse
import com.somniwave.app.enum_.AuthProvider
import com.somniwave.app.domain.model.User
import io.ktor.client.statement.HttpResponse
import kotlinx.coroutines.flow.Flow

/** 로그인 상태·계정 정보·로그인 수단을 다루는 저장소. 토큰은 TokenRepository, 사용자 캐시는 로컬 DB에 둔다. */
interface AuthRepository {
    /** 지금 사용자가 게스트인지 회원인지(회원이면 이메일·ID·로그인 수단). 세션이 끊겼으면 게스트로 본다. */
    suspend fun getUserContext(): User.AuthInfo
    /** 이미 받은 소셜 토큰으로 서버에 로그인한다. [restore]가 true면 탈퇴 유예 중인 계정을 되살리며 로그인한다. */
    suspend fun socialLogin(provider: AuthProvider, accessToken: String, restore: Boolean = false): Result<AuthInfoResponse>
    /** 로그인한 계정([jwt])에 다른 소셜 로그인 수단을 연결한다. */
    suspend fun connectSocial(
        provider: AuthProvider,
        jwt: String,
        socialToken: String
    ): Result<Unit>
    /** refresh 토큰으로 새 access/refresh 토큰을 받는다. */
    /**
     * 스토어 심사관 전용 로그인. 성공하면 소셜 로그인과 똑같이 토큰·사용자를 저장해 로그인 상태가 된다.
     * 기본 구현은 실패(테스트용 가짜 저장소가 구현하지 않아도 되게).
     */
    suspend fun reviewerLogin(email: String, password: String): Result<AuthInfoResponse> =
        Result.failure(UnsupportedOperationException("reviewerLogin"))

    suspend fun refreshToken(refreshToken: String): Result<AuthInfoResponse>

    /** 서버 로그아웃(토큰 블랙리스트)을 요청하고, 결과와 상관없이 로컬 토큰·사용자 캐시·결제 식별자를 지운다. */
    suspend fun logout(): Result<Unit>
    /** 구글 계정 선택기를 띄워 토큰을 받고 로그인까지 한 번에 한다. */
    suspend fun loginWithGoogle(restore: Boolean = false): Result<AuthInfoResponse>
    /** 카카오톡(없으면 카카오 계정) 로그인을 띄워 토큰을 받고 로그인까지 한 번에 한다. */
    suspend fun loginWithKakao(restore: Boolean = false): Result<AuthInfoResponse>

    /**
     * 탈퇴 후 30일이 지난 계정을 지우고 같은 소셜 계정으로 새로 가입한다("새로운 계정으로 시작하기").
     * 방금 410 을 받은 그 소셜 토큰을 다시 쓴다.
     */
    suspend fun startNewAccount(provider: AuthProvider): Result<AuthInfoResponse> =
        Result.failure(UnsupportedOperationException("startNewAccount"))
    /** 로컬에 캐시된 사용자 정보(없으면 null). */
    suspend fun getUser(): User?

    /**
     * 서버가 보는, 이 계정에 실제로 연결된 로그인 수단.
     *
     * 로컬 DB 에는 캐시하지 않는다(UserEntity.sq 의 upsertUser 가 위치 기반 `VALUES ?` 라
     * 컬럼 추가가 스키마 마이그레이션까지 끌고 들어간다). 계정 화면에 들어올 때와
     * 연결/해제 직후에 다시 물어보면 충분하다.
     */
    suspend fun fetchConnectedProviders(): Result<Set<AuthProvider>>
    /** 사용자 캐시와 토큰 변화를 합쳐 로그인 상태를 흘려보낸다. 로그인·로그아웃·닉네임 변경이 바로 반영된다. */
    fun observeAuthStatus(): Flow<AuthStatus>

    /** 회원 탈퇴를 요청한다. 성공하면 로컬 세션과 캐시를 지운다(서버는 유예 기간 뒤 영구 삭제). */
    suspend fun withdraw(reason: String? = null): Result<Unit>

    /** 소셜 로그인 수단 하나를 해제한다. 마지막 수단이면 LastAuthMethodError로 실패한다. */
    suspend fun disconnectSocial(jwt: String, provider: AuthProvider): Result<HttpResponse>

    /** "데이터 초기화"의 로컬 부분: 로그인 수단 기록을 지우고 첫 실행 표시를 끈다. */
    suspend fun resetLocalUserData(): Result<Unit>

    /** 현재 로그인 수단을 해제한 뒤 남은 수단을 "지금 로그인한 수단"으로 기록한다(같은 계정·같은 토큰). */
    suspend fun switchActiveProvider(provider: AuthProvider) {}
}
