package com.somniwave.app.platform

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** 창 밝기를 최저(0.01)로 덮어쓰고, 나가면 시스템 밝기(BRIGHTNESS_OVERRIDE_NONE)로 되돌린다. */
@Composable
actual fun DimScreenWhileVisible() {
    val activity = LocalContext.current.findActivity() ?: return
    DisposableEffect(activity) {
        val window = activity.window
        val attrs = window.attributes
        val previous = attrs.screenBrightness
        attrs.screenBrightness = MIN_BRIGHTNESS
        window.attributes = attrs
        onDispose {
            val restore = window.attributes
            restore.screenBrightness =
                if (previous == MIN_BRIGHTNESS) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE else previous
            window.attributes = restore
        }
    }
}

@Composable
actual fun OnAppResumed(onResumed: () -> Unit) {
    val owner = LocalContext.current.findActivity() as? LifecycleOwner ?: return
    val callback = rememberUpdatedState(onResumed)
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) callback.value()
        }
        // addObserver 는 현재 상태까지의 이벤트를 다시 보내므로, 이미 RESUMED 면 바로 한 번 불린다.
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
}

private const val MIN_BRIGHTNESS = 0.01f
