package com.soundsleeper.app.platform

/** 1:1 문의 창구(카카오톡 채널 채팅)를 여는 창구. */
interface ChatSupportManager {
    /** 카카오톡 채널 채팅방을 연다(카카오톡이 없으면 브라우저로). 채널 ID가 설정되지 않았으면 아무것도 하지 않는다. */
    fun openChannelChat()
}