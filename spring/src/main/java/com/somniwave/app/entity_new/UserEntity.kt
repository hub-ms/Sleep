package com.somniwave.app.entity_new

// ❌ shared 모듈 엔티티 임포트 절대 금지 (삭제)
// import com.somniwave.app.data.local.AuthInfoEntity

import com.somniwave.app.enum_.AuthProvider
import jakarta.persistence.*
import java.time.LocalDateTime

@Entity
@Table(
    name = "users",
    indexes = [Index(name = "email_idx", columnList = "email", unique = true)]
)
/** 사용자 계정(`users`). 탈퇴하면 바로 지우지 않고 isDeleted/deleteAfter로 유예 기간을 둔다. */
class UserEntity(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val userId: Long = 0L,

    @Column(nullable = false, unique = true, length = 30)
    var nickname: String,

    /**
     * 닉네임을 마지막으로 바꾼 시각. 변경 쿨다운(NICKNAME_CHANGE_COOLDOWN_DAYS) 판정에 쓴다.
     * null 이면 가입 후 한 번도 바꾸지 않은 것이므로 바로 바꿀 수 있다.
     */
    var nicknameUpdatedAt: LocalDateTime? = null,

    /**
     * 회원번호(8자리, MemberNumberGenerator). 카카오톡 채널 CS 문의에서 사용자를 찾는 데 쓴다.
     * 2026-12-07 이전 가입자는 null 로 시작해 계정 정보를 처음 조회할 때 발급된다(MemberNumberAssigner).
     */
    @Column(unique = true, length = 8)
    var memberNumber: String? = null,

    var email: String? = null,

    @Column(nullable = false)
    var isActive: Boolean = true,

    @Column(nullable = false)
    var isPremium: Boolean = false,

    /**
     * 파운더스 특별가(얼리버드, 1년) 창의 시작 시각(EarlyBirdService). 가입 때 한 번 정해지고 바뀌지 않는다.
     * 게스트로 먼저 시작한 기기면 그 기기의 첫 시작 시각이다. 2026-12-08 이전 가입자는 null(대상 아님).
     */
    var earlyBirdStartedAt: LocalDateTime? = null,
    var lastLoginAt: LocalDateTime? = null,

    @OneToMany(mappedBy = "user", cascade = [CascadeType.ALL], fetch = FetchType.LAZY)
    val authInfo: MutableList<AuthInfoEntity> = mutableListOf(),

    @Column(nullable = false, updatable = false)
    val createdAt: LocalDateTime = LocalDateTime.now(),

    @Column(nullable = false)
    var updatedAt: LocalDateTime = LocalDateTime.now(),

    var deletedAt: LocalDateTime? = null,
    var deleteAfter: LocalDateTime? = null,

    @Column(nullable = false)
    var isDeleted: Boolean = false,

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
        name = "user_connected_providers",
        joinColumns = [JoinColumn(name = "user_id")]
    )
    @Column(name = "provider")
    @Enumerated(EnumType.STRING)
    var connectedProviders: MutableSet<AuthProvider> = mutableSetOf(),
)