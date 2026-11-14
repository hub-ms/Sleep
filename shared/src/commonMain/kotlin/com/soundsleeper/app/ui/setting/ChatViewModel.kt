package com.soundsleeper.app.ui.setting

import com.soundsleeper.app.ui.common.AppScopedScreenModel
import com.soundsleeper.app.platform.ChatSupportManager

class ChatViewModel(
    private val chatSupportManager: ChatSupportManager,
) : AppScopedScreenModel() {

    fun openChat() = chatSupportManager.openChannelChat()
}
