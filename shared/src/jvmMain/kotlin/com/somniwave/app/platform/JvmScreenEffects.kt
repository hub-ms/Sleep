package com.somniwave.app.platform

import androidx.compose.runtime.Composable

@Composable
actual fun DimScreenWhileVisible() = Unit

@Composable
actual fun OnAppResumed(onResumed: () -> Unit) = Unit
