package com.somniwave.app.platform

/**
 * 이 기기를 가리키는 안정적인 키의 SHA-256(hex 64자). 얼리버드 24시간 창을 기기에 묶는 데만 쓴다 —
 * 앱을 지웠다 깔아도 같은 값이어야 창이 다시 열리지 않는다. 원문 ID 는 서버로 보내지 않는다.
 * 얻을 수 없으면 null(서버는 가입 시각부터 창을 연다).
 */
fun interface DeviceIdentity {
    fun deviceHash(): String?
}
