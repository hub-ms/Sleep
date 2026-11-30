package com.soundsleeper.app.platform

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent

/**
 * 홈 화면 위젯(androidApp 모듈의 SleepWidgetProvider)에 갱신을 요청한다.
 *
 * 위젯 클래스는 앱 모듈에 있어 shared에서 타입으로 참조할 수 없으므로 클래스 이름으로 찾는다.
 * 위젯을 하나도 놓지 않았으면 아무것도 하지 않는다.
 */
object HomeWidgetRefresher {
    private const val PROVIDER_CLASS = "com.soundsleeper.app.widget.SleepWidgetProvider"

    /** 놓여 있는 위젯이 있으면 ACTION_APPWIDGET_UPDATE 브로드캐스트를 보낸다. */
    fun refresh(context: Context) {
        val component = ComponentName(context.packageName, PROVIDER_CLASS)
        val ids = runCatching { AppWidgetManager.getInstance(context).getAppWidgetIds(component) }
            .getOrNull()
        if (ids == null || ids.isEmpty()) return
        context.sendBroadcast(
            Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                .setComponent(component)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
        )
    }
}
