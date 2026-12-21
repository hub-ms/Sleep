package com.somniwave.app.platform

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.google.android.play.core.review.ReviewManagerFactory
import io.github.aakira.napier.Napier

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

    override fun requestReview() {
        val activity = context.findActivity() ?: return openListing()
        val manager = runCatching { ReviewManagerFactory.create(activity) }.getOrElse { return openListing() }
        manager.requestReviewFlow().addOnCompleteListener { request ->
            if (!request.isSuccessful) {
                Napier.w("인앱 리뷰 요청 실패, 스토어로 이동: ${request.exception?.message}")
                openListing()
                return@addOnCompleteListener
            }
            val startedAt = SystemClock.elapsedRealtime()
            manager.launchReviewFlow(activity, request.result).addOnCompleteListener {
                // API 는 창이 떴는지 알려 주지 않는다. 할당량 때문에 창 없이 곧바로 끝났으면
                // 버튼을 눌러도 아무 일이 없어 보이므로 스토어 상세로 보낸다.
                if (SystemClock.elapsedRealtime() - startedAt < REVIEW_SHOWN_MIN_MS) openListing()
            }
        }
    }

    override fun openSubscriptions(productId: String?) {
        // 12-11 QA: `?sku=…&package=…` 상세 링크는 Play 앱에 지금 선택된 계정이 그 구독을 갖고 있지 않으면
        // (다른 계정으로 결제, 기기에 계정 여러 개, 심사관·수동 지급, 환불 직후 등) "항목을 찾을 수 없음"을 띄운다.
        // 결제 라이브러리가 본 계정과 Play 앱의 현재 계정이 다를 수 있어 앱에서 미리 확인할 방법도 없다.
        // 그래서 늘 열리는 구독 목록으로 보낸다(그 계정의 구독이 모두 보이고, 한 번 눌러 상세로 들어간다).
        Napier.i("구독 관리 열기: product=$productId package=$packageName")
        val uri = SUBSCRIPTIONS_URL
        // 이 주소는 Play 앱이 직접 받는다. Play 앱이 없으면 브라우저로.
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
        const val SUBSCRIPTIONS_URL = "https://play.google.com/store/account/subscriptions"
        const val REVIEW_SHOWN_MIN_MS = 800L
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
