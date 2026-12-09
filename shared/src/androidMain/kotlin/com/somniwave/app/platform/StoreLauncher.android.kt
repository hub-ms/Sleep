package com.somniwave.app.platform

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
actual fun rememberStoreLauncher(): StoreLauncher {
    val context = LocalContext.current
    return remember(context) { AndroidStoreLauncher(context) }
}

private class AndroidStoreLauncher(private val context: Context) : StoreLauncher {
    private val packageName: String get() = context.packageName

    override fun openListing() {
        // Play 앱으로 바로 연다. Play 앱이 없으면(에뮬레이터 등) 웹으로.
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName"))
            .setPackage(PLAY_STORE_PACKAGE)
        if (!start(market)) start(web("https://play.google.com/store/apps/details?id=$packageName"))
    }

    override fun openSubscriptions(productId: String?) {
        val uri = buildString {
            append("https://play.google.com/store/account/subscriptions?")
            if (!productId.isNullOrBlank()) append("sku=").append(Uri.encode(productId)).append('&')
            append("package=").append(packageName)
        }
        // 이 주소는 Play 앱이 직접 받는다(구독 상세 화면). Play 앱이 없으면 브라우저로.
        if (!start(Intent(Intent.ACTION_VIEW, Uri.parse(uri)).setPackage(PLAY_STORE_PACKAGE))) start(web(uri))
    }

    private fun web(url: String) = Intent(Intent.ACTION_VIEW, Uri.parse(url))

    private fun start(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }

    private companion object {
        const val PLAY_STORE_PACKAGE = "com.android.vending"
    }
}
