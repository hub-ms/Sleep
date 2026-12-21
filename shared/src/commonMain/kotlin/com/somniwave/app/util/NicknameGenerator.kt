package com.somniwave.app.util

import kotlin.random.Random

/**
 * 기본 닉네임 생성기: 형용사 + 명사 + 4자리 코드("포근한구름7K2A").
 *
 * 게스트에게 앱이 처음 붙여 주는 닉네임이고, 가입 때 그 닉네임을 쓸 수 없으면(중복·길이 위반)
 * 서버(AuthService)도 이 객체로 새로 만든다 — spring 모듈이 shared 의 JVM 변형으로 쓰므로 지우면 안 된다.
 *
 * 만들 수 있는 가짓수: 형용사 30 × 명사 30 × 코드 804,320(= 32⁴ − 영문만 22⁴ − 숫자만 10⁴)
 * = 723,888,000. 이 공간 안에서 균등하게 뽑는다.
 */
object NicknameGenerator {

    /** 헷갈리는 I·L·O·U 를 뺀 숫자 10 + 영문 대문자 22 = 32자. 회원번호와 같은 문자셋. */
    internal const val CODE_CHARSET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

    internal const val CODE_LENGTH = 4

    /** 단어 하나의 최대 글자 수. 형용사 4 + 명사 4 + 코드 4 = 12 로 서버 닉네임 최대 길이와 맞는다. */
    internal const val MAX_WORD_LENGTH = 4

    internal val adjectives = listOf(
        "포근한", "고요한", "졸린", "꿈꾸는", "느긋한", "말랑한", "잔잔한", "따뜻한", "아늑한", "나른한",
        "보송한", "차분한", "달콤한", "은은한", "몽글한", "폭신한", "다정한", "상냥한", "평온한", "산뜻한",
        "맑은", "조용한", "순한", "너그러운", "푸른", "하얀", "작은", "느린", "온화한", "사뿐한",
    )

    internal val nouns = listOf(
        "구름", "부엉이", "달빛", "별", "이불", "고래", "베개", "양", "고양이", "수달",
        "판다", "코알라", "나무늘보", "달", "별빛", "은하수", "새벽", "노을", "바다", "파도",
        "숲", "호수", "바람", "솜사탕", "곰", "여우", "토끼", "다람쥐", "펭귄", "해파리",
    )

    /** 형용사 + 명사 + 4자리 코드를 무작위로 조합한다. */
    fun generate(random: Random = Random.Default): String =
        adjectives.random(random) + nouns.random(random) + generateCode(random)

    /**
     * 영문·숫자가 각각 하나 이상 섞인 4자리 코드. 문자셋에서 4자를 뽑고 규칙을 어기면 다시 뽑는다
     * (거부 샘플링이라 허용되는 코드 804,320개가 모두 같은 확률로 나온다. 거부 확률은 약 23%).
     */
    internal fun generateCode(random: Random = Random.Default): String {
        while (true) {
            val code = buildString(CODE_LENGTH) {
                repeat(CODE_LENGTH) { append(CODE_CHARSET[random.nextInt(CODE_CHARSET.length)]) }
            }
            if (isValidCode(code)) return code
        }
    }

    /** 문자셋 안의 4자이고 영문과 숫자가 모두 들어 있으면 true. */
    internal fun isValidCode(code: String): Boolean =
        code.length == CODE_LENGTH &&
            code.all { it in CODE_CHARSET } &&
            code.any { it.isDigit() } &&
            code.any { it.isLetter() }
}
