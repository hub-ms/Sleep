package com.soundsleeper.app.platform

import com.revenuecat.purchases.kmp.Purchases
import io.github.aakira.napier.Napier

/** RevenueCat에 앱 사용자 ID를 로그인·로그아웃시키는 창구. RevenueCat이 설정되지 않았으면 아무것도 하지 않는다. */
actual class PurchaseIdentityManager {

    /** RevenueCat에 [userId]로 로그인한다. */
    actual fun identify(userId: String) {
        if (!Purchases.isConfigured) return

        Purchases.sharedInstance.logIn(
            newAppUserID = userId,
            onError = { error ->
                Napier.e(
                    "RevenueCat logIn failed: ${error.message}"
                )
            },
            onSuccess = { _, created ->
                Napier.d(
                    "RevenueCat logIn success. created=$created"
                )
            }
        )
    }

    /** RevenueCat에서 로그아웃한다(익명 사용자로 돌아간다). */
    actual fun reset() {
        if (!Purchases.isConfigured) return

        Purchases.sharedInstance.logOut(
            onError = { error ->
                Napier.e(
                    "RevenueCat logOut failed: ${error.message}"
                )
            },
            onSuccess = {
                Napier.d(
                    "RevenueCat logOut success"
                )
            }
        )
    }
}