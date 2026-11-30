package com.soundsleeper.app.platform

import android.app.Activity
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.os.StatFs
import androidx.core.content.ContextCompat
import com.soundsleeper.app.util.qa.QaEvent
import com.soundsleeper.app.util.qa.QaLog
import java.util.TimeZone

/** 알림·위젯 PendingIntent 에 실어 MainActivity 가 진입 경로(NOTI_OPEN)를 남기게 하는 extra. */
object QaIntentSource {
    const val EXTRA = "qa_entry_source"
    const val BEDTIME_NOTIFICATION = "bedtime_notification"
    /** 측정 중 상시 알림·기상 알람 알림(같은 requestCode 를 공유해 구분하지 않는다). */
    const val SERVICE_NOTIFICATION = "service_notification"
}

/**
 * QA 로그 전용 시스템 관찰자. 앱 동작은 바꾸지 않고 시스템 상태 변화만 SomniQA 로 남긴다.
 * [QaLog.isEnabled] 가 false(프로덕션 release)면 아무것도 등록하지 않는다.
 *
 * 남기는 것: APP_START, APP_VISIBILITY, SCREEN_STATE, TIME_CHANGE, NET_CHANGE, AUDIO_MODE,
 * AUDIO_DEVICE, POWER_STATE, THERMAL.
 */
object QaSystemObserver {
    private var installed = false

    /**
     * 시스템 콜백(브로드캐스트·오디오·발열)은 전부 이 전용 스레드에서 받는다.
     * 메인 스레드로 받으면 앱 시작처럼 메인이 바쁜 순간 SCREEN_ON 같은 브로드캐스트 처리가 밀려
     * 시스템이 ANR 로 판정한다(에뮬레이터 검증에서 실제로 발생). 로그 한 줄이라 순서만 지키면 충분하다.
     */
    private val handler: Handler by lazy {
        Handler(HandlerThread("SomniQA-observer").apply { start() }.looper)
    }
    private val executor = java.util.concurrent.Executor { handler.post(it) }

    fun install(app: Application, versionName: String, versionCode: Long) {
        if (installed || !QaLog.isEnabled) return
        installed = true
        logAppStart(app, versionName, versionCode)
        registerVisibility(app)
        registerSystemBroadcasts(app)
        registerNetwork(app)
        registerAudio(app)
        registerThermal(app)
    }

    private fun logAppStart(context: Context, versionName: String, versionCode: Long) {
        val freeMb = runCatching { StatFs(context.filesDir.absolutePath).availableBytes / (1024 * 1024) }.getOrNull()
        val rt = Runtime.getRuntime()
        QaLog.log(
            QaEvent.APP_START,
            "versionName" to versionName,
            "versionCode" to versionCode,
            "sdk" to Build.VERSION.SDK_INT,
            "android" to Build.VERSION.RELEASE,
            "model" to Build.MODEL,
            "freeStorageMb" to freeMb,
            "heapUsedMb" to (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024),
            "tz" to TimeZone.getDefault().id,
        )
    }

    private fun registerVisibility(app: Application) {
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            private var started = 0
            override fun onActivityStarted(activity: Activity) {
                if (started++ == 0) QaLog.log(QaEvent.APP_VISIBILITY, "state" to "foreground")
            }
            override fun onActivityStopped(activity: Activity) {
                if (--started == 0) {
                    QaLog.log(QaEvent.APP_VISIBILITY, "state" to "background", "finishing" to activity.isFinishing)
                }
            }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    private fun registerSystemBroadcasts(app: Application) {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_LOW)
            addAction(Intent.ACTION_BATTERY_OKAY)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            addAction(PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val pm = context.getSystemService(PowerManager::class.java)
                when (intent.action) {
                    Intent.ACTION_SCREEN_ON -> QaLog.log(QaEvent.SCREEN_STATE, "state" to "on")
                    Intent.ACTION_SCREEN_OFF -> QaLog.log(QaEvent.SCREEN_STATE, "state" to "off")
                    Intent.ACTION_USER_PRESENT -> QaLog.log(QaEvent.SCREEN_STATE, "state" to "unlocked")
                    Intent.ACTION_TIME_CHANGED -> QaLog.log(
                        QaEvent.TIME_CHANGE, "kind" to "time_set", "nowEpochMs" to System.currentTimeMillis(),
                        "tz" to TimeZone.getDefault().id,
                    )
                    Intent.ACTION_TIMEZONE_CHANGED -> QaLog.log(
                        QaEvent.TIME_CHANGE, "kind" to "timezone", "tz" to intent.getStringExtra("time-zone"),
                        "nowEpochMs" to System.currentTimeMillis(),
                    )
                    Intent.ACTION_POWER_CONNECTED -> QaLog.log(QaEvent.POWER_STATE, "kind" to "charger", "plugged" to true)
                    Intent.ACTION_POWER_DISCONNECTED -> QaLog.log(QaEvent.POWER_STATE, "kind" to "charger", "plugged" to false)
                    Intent.ACTION_BATTERY_LOW -> QaLog.log(QaEvent.POWER_STATE, "kind" to "battery", "low" to true)
                    Intent.ACTION_BATTERY_OKAY -> QaLog.log(QaEvent.POWER_STATE, "kind" to "battery", "low" to false)
                    PowerManager.ACTION_POWER_SAVE_MODE_CHANGED ->
                        QaLog.log(QaEvent.POWER_STATE, "kind" to "power_save", "on" to pm?.isPowerSaveMode)
                    PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED ->
                        QaLog.log(QaEvent.POWER_STATE, "kind" to "doze", "on" to pm?.isDeviceIdleMode)
                }
            }
        }
        ContextCompat.registerReceiver(app, receiver, filter, null, handler, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private fun registerNetwork(app: Application) {
        val cm = app.getSystemService(ConnectivityManager::class.java) ?: return
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val caps = cm.getNetworkCapabilities(network)
                    val transport = when {
                        caps == null -> "unknown"
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cell"
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
                        else -> "other"
                    }
                    QaLog.log(QaEvent.NET_CHANGE, "online" to true, "transport" to transport)
                }
                override fun onLost(network: Network) {
                    QaLog.log(QaEvent.NET_CHANGE, "online" to false)
                }
            }, handler)
        }.onFailure { QaLog.log(QaEvent.NET_CHANGE, "observer" to "register_failed") }
    }

    private fun registerAudio(app: Application) {
        val am = app.getSystemService(AudioManager::class.java) ?: return
        // minSdk 32 이므로 모드 변경 리스너(API 31+)를 그대로 쓴다.
        am.addOnModeChangedListener(executor) { mode ->
            val name = when (mode) {
                AudioManager.MODE_IN_CALL -> "IN_CALL"
                AudioManager.MODE_IN_COMMUNICATION -> "IN_COMMUNICATION"
                AudioManager.MODE_RINGTONE -> "RINGTONE"
                AudioManager.MODE_NORMAL -> "NORMAL"
                else -> "MODE_$mode"
            }
            QaLog.log(QaEvent.AUDIO_MODE, "mode" to name)
        }
        am.registerAudioDeviceCallback(object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                addedDevices.filter { it.isExternal() }.forEach {
                    QaLog.log(QaEvent.AUDIO_DEVICE, "action" to "added", "type" to it.typeName(), "sink" to it.isSink)
                }
            }
            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                removedDevices.filter { it.isExternal() }.forEach {
                    QaLog.log(QaEvent.AUDIO_DEVICE, "action" to "removed", "type" to it.typeName(), "sink" to it.isSink)
                }
            }
        }, handler)
    }

    private fun AudioDeviceInfo.isExternal(): Boolean = type in EXTERNAL_TYPES

    private fun AudioDeviceInfo.typeName(): String = when (type) {
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> "wired_headset"
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "wired_headphones"
        AudioDeviceInfo.TYPE_USB_HEADSET -> "usb_headset"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "bt_a2dp"
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "bt_sco"
        AudioDeviceInfo.TYPE_BLE_HEADSET -> "ble_headset"
        else -> "type_$type"
    }

    private val EXTERNAL_TYPES = setOf(
        AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET,
    )

    private fun registerThermal(app: Application) {
        val pm = app.getSystemService(PowerManager::class.java) ?: return
        pm.addThermalStatusListener(executor) { status ->
            QaLog.log(QaEvent.THERMAL, "status" to status, "statusName" to thermalName(status))
        }
    }

    private fun thermalName(status: Int): String = when (status) {
        PowerManager.THERMAL_STATUS_NONE -> "NONE"
        PowerManager.THERMAL_STATUS_LIGHT -> "LIGHT"
        PowerManager.THERMAL_STATUS_MODERATE -> "MODERATE"
        PowerManager.THERMAL_STATUS_SEVERE -> "SEVERE"
        PowerManager.THERMAL_STATUS_CRITICAL -> "CRITICAL"
        PowerManager.THERMAL_STATUS_EMERGENCY -> "EMERGENCY"
        PowerManager.THERMAL_STATUS_SHUTDOWN -> "SHUTDOWN"
        else -> "S$status"
    }
}
