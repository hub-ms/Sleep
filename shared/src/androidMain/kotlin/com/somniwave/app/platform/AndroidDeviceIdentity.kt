package com.somniwave.app.platform

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import java.security.MessageDigest

/**
 * ANDROID_ID 기반 [DeviceIdentity]. Android 8 이상에서 ANDROID_ID 는 (앱 서명 키 × 사용자 × 기기)마다 고정이라
 * 재설치해도 같고 공장 초기화 때만 바뀐다. 광고 ID 가 아니고 원문은 내보내지 않는다(SHA-256 만).
 */
class AndroidDeviceIdentity(private val context: Context) : DeviceIdentity {
    private val cached: String? by lazy {
        @SuppressLint("HardwareIds")
        val id = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull()
        id?.takeIf { it.isNotBlank() }?.let { sha256("somniwave-early-bird:$it") }
    }

    override fun deviceHash(): String? = cached

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
            .joinToString("") { "%02x".format(it) }
}
