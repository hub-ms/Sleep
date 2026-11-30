package com.soundsleeper.app.platform

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.core.net.toUri
import com.kakao.sdk.talk.TalkApiClient
import io.github.aakira.napier.Napier

/**
 * 카카오톡 채널 채팅(1:1 문의)을 여는 [ChatSupportManager].
 *
 * 카카오 SDK의 [TalkApiClient.chatChannel] 로 카카오톡 앱의 **채널 채팅방**을 바로 연다.
 * 예전에는 `https://pf.kakao.com/{id}/chat` 웹 주소를 카카오톡 패키지로 열었는데, 카카오톡이 그 주소를
 * 내장 브라우저(채널 웹 페이지)로 띄워 사용자가 "채팅하기"를 한 번 더 눌러야 했다.
 * 카카오톡이 없거나 SDK 호출이 실패할 때만 그 웹 주소로 물러난다.
 */
class AndroidChatSupportManager(
    private val context: Context,
    private val kakaoChannelPublicId: String,
) : ChatSupportManager {

    override fun openChannelChat() {
        if (kakaoChannelPublicId.isBlank()) {
            Napier.w("카카오톡 채널 public ID 가 설정되지 않아 1:1 문의를 열 수 없습니다 (local.properties: kakao.channel.public.id)")
            return
        }
        runCatching {
            TalkApiClient.instance.chatChannel(NewTaskContext(context), kakaoChannelPublicId) { error ->
                if (error != null) {
                    Napier.w("카카오톡 채널 채팅을 열지 못해 웹 주소로 엽니다: ${error.message}")
                    openWebFallback()
                }
            }
        }.onFailure {
            Napier.w("카카오톡 채널 채팅 호출 실패, 웹 주소로 엽니다: ${it.message}")
            openWebFallback()
        }
    }

    /** 카카오톡이 없는 기기 등: 채널 채팅 웹 주소를 브라우저로 연다. */
    private fun openWebFallback() {
        val uri = "https://pf.kakao.com/$kakaoChannelPublicId/chat".toUri()
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            Napier.e("1:1 문의를 열 앱(브라우저)이 없습니다.", e)
        }
    }
}

/**
 * SDK 는 받은 Context 로 `startActivity` 를 FLAG_ACTIVITY_NEW_TASK 없이 부른다. 여기서는 Koin 의
 * Application Context 를 쓰므로 그대로 넘기면 AndroidRuntimeException 으로 실패한다 → 플래그를 덧붙여 준다.
 */
private class NewTaskContext(base: Context) : ContextWrapper(base) {
    override fun startActivity(intent: Intent) {
        super.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
