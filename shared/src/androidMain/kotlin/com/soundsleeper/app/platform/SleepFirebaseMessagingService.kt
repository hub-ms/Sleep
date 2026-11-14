package com.soundsleeper.app.platform

import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class SleepFirebaseMessagingService : FirebaseMessagingService() {

    @Deprecated("Deprecated in Java", ReplaceWith(
        "super.onNewToken(token)",
        "com.google.firebase.messaging.FirebaseMessagingService"
    )
    )
    override fun onNewToken(token: String) {
        super.onNewToken(token)
    }
    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        Log.d(TAG, "Received push message: ${remoteMessage.data}")
    }

    companion object {
        private const val TAG = "SleepFcmService"
    }
}