package com.soundsleeper.app.ui.common

import cafe.adriel.voyager.core.model.ScreenModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** ViewModel 공통 부모. 화면이 아니라 앱 수명 스코프(SupervisorJob + Main)를 쓰고, 테스트는 [scope]를 넘긴다. */
abstract class AppScopedScreenModel(scope: CoroutineScope? = null) : ScreenModel {
    protected val modelScope: CoroutineScope = scope ?: CoroutineScope(SupervisorJob() + Dispatchers.Main)
}
