package com.somniwave.app.service_new

import com.somniwave.app.entity_new.UserEntity
import com.somniwave.app.repository_new.UserJpaRepository
import com.somniwave.app.util.MemberNumberGenerator
import org.springframework.stereotype.Component

/**
 * 회원번호가 없는 사용자에게 겹치지 않는 회원번호를 붙인다.
 *
 * AuthService(가입)와 UserService(계정 조회) 둘 다 쓰는데, UserService 가 AuthService 를 주입받으므로
 * 순환을 피하려고 따로 뺐다. 저장은 호출하는 쪽 트랜잭션이 한다.
 */
@Component
class MemberNumberAssigner(
    private val userJpaRepository: UserJpaRepository,
) {
    /** [user] 에 회원번호가 없으면 새로 발급해 넣는다. 붙였으면 true. */
    fun ensure(user: UserEntity): Boolean {
        if (user.memberNumber != null) return false
        user.memberNumber = generateUnique()
        return true
    }

    private fun generateUnique(): String {
        // 가짓수가 1조 개라 실제로 겹칠 일은 거의 없다. 그래도 무한 반복은 막는다.
        repeat(MAX_ATTEMPTS) {
            val candidate = MemberNumberGenerator.generate()
            if (!userJpaRepository.existsByMemberNumber(candidate)) return candidate
        }
        error("회원번호를 ${MAX_ATTEMPTS}번 만들었지만 모두 이미 쓰이고 있습니다.")
    }

    private companion object {
        const val MAX_ATTEMPTS = 10
    }
}
