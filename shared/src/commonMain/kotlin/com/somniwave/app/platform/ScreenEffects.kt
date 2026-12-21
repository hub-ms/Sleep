package com.somniwave.app.platform

import androidx.compose.runtime.Composable

/** 이 컴포저블이 화면에 있는 동안 화면 밝기를 최저로 낮춘다(나가면 시스템 밝기로 돌아간다). */
@Composable
expect fun DimScreenWhileVisible()

/** 앱(화면)이 다시 앞으로 올 때마다 [onResumed]를 부른다. 처음 보일 때도 한 번 부른다. */
@Composable
expect fun OnAppResumed(onResumed: () -> Unit)
