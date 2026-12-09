package com.somniwave.app.platform

import android.os.Build

actual val systemShowsClipboardConfirmation: Boolean
    get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
