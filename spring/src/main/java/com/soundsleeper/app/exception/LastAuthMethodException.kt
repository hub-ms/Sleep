package com.soundsleeper.app.exception

/** 마지막 남은 로그인 수단을 해제하려 할 때. 계정이 잠기지 않도록 409로 막는다. */
class LastAuthMethodException(
    message: String = "마지막 로그인 수단은 해제할 수 없습니다."
) : RuntimeException(message)