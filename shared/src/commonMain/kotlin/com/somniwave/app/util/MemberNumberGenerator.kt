package com.somniwave.app.util

import kotlin.random.Random

/**
 * 회원번호 생성기: 32자 문자셋(숫자 10 + 헷갈리는 I·L·O·U 를 뺀 영문 대문자 22)으로 만든 8자리
 * 문자열. 가짓수 32⁸ = 1,099,511,627,776 안에서 균등하게 뽑는다.
 *
 * 카카오톡 채널 CS 문의에서 사용자를 찾는 데 쓴다. 서버가 가입 시 발급하고 중복을 확인한다
 * (UserService.ensureMemberNumber). spring 모듈이 이 객체를 쓴다.
 */
object MemberNumberGenerator {

    const val CHARSET = NicknameGenerator.CODE_CHARSET

    const val LENGTH = 8

    /** 회원번호 하나를 무작위로 만든다. */
    fun generate(random: Random = Random.Default): String = buildString(LENGTH) {
        repeat(LENGTH) { append(CHARSET[random.nextInt(CHARSET.length)]) }
    }

    /** 문자셋 안의 8자이면 true. */
    fun isValid(value: String): Boolean = value.length == LENGTH && value.all { it in CHARSET }
}
