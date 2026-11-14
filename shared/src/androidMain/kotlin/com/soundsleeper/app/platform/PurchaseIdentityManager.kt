package com.soundsleeper.app.platform

import com.revenuecat.purchases.kmp.Purchases
import io.github.aakira.napier.Napier

actual class PurchaseIdentityManager {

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