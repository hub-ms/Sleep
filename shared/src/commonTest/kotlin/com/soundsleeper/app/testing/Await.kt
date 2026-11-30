package com.soundsleeper.app.testing

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * [predicate]를 만족하는 첫 값이 나올 때까지 실제 시간으로 기다린다.
 *
 * Compose Resources의 getString()은 JVM에서 실제 IO 스레드로 리소스를 읽는다. 그래서 runTest의
 * runCurrent()(가상 시간)는 그 작업을 기다려 주지 않고, getString() 뒤에 오는 상태 갱신을 놓친다.
 * 이런 경로를 검증할 때 이 함수를 쓴다. [timeout] 안에 조건을 만족하는 값이 없으면 TimeoutCancellationException으로 실패한다.
 */
suspend fun <T> Flow<T>.awaitFirst(timeout: Duration = 5.seconds, predicate: (T) -> Boolean): T =
    withContext(Dispatchers.Default) { withTimeout(timeout) { first(predicate) } }
