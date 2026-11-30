package com.soundsleeper.app.platform

/** JVM에는 결제 SDK가 없어 아무것도 하지 않는다. */
actual class PurchaseIdentityManager {
    /** 아무것도 하지 않는다. */
    actual fun identify(userId: String) {}
    /** 아무것도 하지 않는다. */
    actual fun reset() {}
}
