package com.soundsleeper.app.ui.setting

import com.soundsleeper.app.ui.common.AppScopedScreenModel
import com.soundsleeper.app.platform.ChatSupportManager
import com.soundsleeper.app.util.qa.QaEvent
import com.soundsleeper.app.util.qa.QaLog

/** 마이페이지의 1:1 문의 버튼을 처리하는 ViewModel. */
class ChatViewModel(
    private val chatSupportManager: ChatSupportManager,
) : AppScopedScreenModel() {

    /** 카카오톡 채널 채팅을 연다. */
    fun openChat() {
        QaLog.log(QaEvent.SUPPORT_OPEN, "channel" to "kakao_channel_chat")
        chatSupportManager.openChannelChat()
    }
}
