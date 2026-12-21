package com.somniwave.app.platform

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import io.github.aakira.napier.Napier
import java.io.File
import java.security.MessageDigest
import java.util.UUID

/**
 * 얼리버드 창의 기준이 되는 "이 설치"의 키. ANDROID_ID 와 설치마다 새로 만드는 ID 를 합쳐 SHA-256 으로 보낸다
 * (원문은 내보내지 않는다. 광고 ID 아님).
 *
 * 🐛 예전에는 ANDROID_ID 만 썼다. ANDROID_ID 는 재설치해도 같아서, 서버의 기기별 첫 시작 시각이 맨 처음 설치
 * 때로 고정됐고, 다시 설치해 온보딩에서 가입하거나 게스트로 시작해도 24시간 창이 이미 지난 것으로 나와
 * 얼리버드 배너·할인가가 보이지 않았다. 정책(12-10): 게스트로 시작하면 그 시작부터, 온보딩에서 바로 가입하면
 * 가입부터 24시간 — 그래서 설치 단위로 센다. 설치 ID 는 백업되지 않는 폴더에 두어 앱을 지우면 함께 지워진다.
 */
class AndroidDeviceIdentity(
    private val context: Context,
    private val isDebug: Boolean = false,
) : DeviceIdentity {
    private val cached: String? by lazy {
        @SuppressLint("HardwareIds")
        val id = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull()
        val install = runCatching { installId() }.getOrNull()
        val hash = id?.takeIf { it.isNotBlank() }
            ?.let { sha256("somniwave-early-bird:$it:${install.orEmpty()}") }

        if (isDebug) {
            Napier.i("deviceHash=${hash ?: "null"}", tag = "DeviceIdentity")
        }
        hash
    }

    override fun deviceHash(): String? = cached

    private fun installId(): String {
        val file = File(context.noBackupFilesDir, INSTALL_ID_FILE)
        file.takeIf { it.exists() }?.readText()?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        return UUID.randomUUID().toString().also { file.writeText(it) }
    }

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
            .joinToString("") { "%02x".format(it) }

    private companion object {
        const val INSTALL_ID_FILE = "early_bird_install_id"
    }
}
