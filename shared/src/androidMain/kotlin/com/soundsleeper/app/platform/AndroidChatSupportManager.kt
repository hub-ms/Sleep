package com.soundsleeper.app.platform

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import io.github.aakira.napier.Napier

class AndroidChatSupportManager(
    private val context: Context,
    private val kakaoChannelPublicId: String,
) : ChatSupportManager {

    override fun openChannelChat() {
        if (kakaoChannelPublicId.isBlank()) {
            Napier.w("카카오톡 채널 public ID 가 설정되지 않아 1:1 문의를 열 수 없습니다 (local.properties: kakao.channel.public.id)")
            return
        }
        val uri = "https://pf.kakao.com/$kakaoChannelPublicId/chat".toUri()
        // 카카오톡 앱을 명시적으로 지정해 바로 앱으로 열리게 하고, 앱이 없으면(App Link
        // 미등록 기기 포함) 패키지 지정 없는 ACTION_VIEW로 떨어져 브라우저로 폴백한다.
        val appIntent = Intent(Intent.ACTION_VIEW, uri)
            .setPackage("com.kakao.talk")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(appIntent)
        } catch (e: ActivityNotFoundException) {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}