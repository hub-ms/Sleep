package com.somniwave.app.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalUriHandler

private const val DESKTOP_PACKAGE = "com.somniwave.app"

@Composable
actual fun rememberStoreLauncher(): StoreLauncher {
    val uriHandler = LocalUriHandler.current
    return remember(uriHandler) {
        object : StoreLauncher {
            override fun openListing() =
                uriHandler.openUri("https://play.google.com/store/apps/details?id=$DESKTOP_PACKAGE")

            override fun requestReview() = openListing()

            override fun openSubscriptions(productId: String?) {
                val sku = productId?.takeIf { it.isNotBlank() }?.let { "sku=$it&" }.orEmpty()
                uriHandler.openUri("https://play.google.com/store/account/subscriptions?${sku}package=$DESKTOP_PACKAGE")
            }
        }
    }
}
