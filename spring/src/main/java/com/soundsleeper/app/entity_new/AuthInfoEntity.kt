package com.soundsleeper.app.entity_new

import com.soundsleeper.app.enum_.AuthProvider
import jakarta.persistence.*

@Entity
@Table(
    name = "social_info",
    uniqueConstraints = [
        UniqueConstraint(columnNames = ["social_id", "provider"])
    ]
)
/** 사용자에게 연결된 소셜 로그인 수단 하나(`social_info`). (social_id, provider)는 전체에서 유일하다. */
class AuthInfoEntity(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0L,

    @Enumerated(EnumType.STRING)
    @Column(name = "provider", updatable = false)
    val provider: AuthProvider,

    @Column(name = "social_id", nullable = false)
    val authId: String,

    // var 및 Nullable(? = null) 처리를 해주는 것이 다중 모듈 아키텍처에서 안전합니다.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = true)
    var user: UserEntity? = null
)
