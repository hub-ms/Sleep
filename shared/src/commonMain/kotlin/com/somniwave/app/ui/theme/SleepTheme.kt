package com.somniwave.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.somniwave.app.enum_.SleepStageType

@Immutable
data class SleepStageColors(
    val awake: Color = Color(0xFFF59E0B),
    val light: Color = Color(0xFF7DD3FC),
    val rem: Color = Color(0xFF93C5FD),
    val deep: Color = Color(0xFFC889FF),
)

fun SleepStageColors.getColorForStage(stageType: SleepStageType): Color = when (stageType) {
    SleepStageType.AWAKE -> awake
    SleepStageType.LIGHT -> light
    SleepStageType.REM -> rem
    SleepStageType.DEEP -> deep
}

// Brand
internal val PrimaryDark = Color(0xFFA5B4FC)
internal val OnPrimaryDark = Color(0xFF0F132E)
internal val PrimaryContainerDark = Color(0xFF232952)
internal val OnPrimaryContainerDark = Color(0xFFE0E7FF)
internal val SecondaryDark = Color(0xFFF7E39C)
internal val OnSecondaryDark = Color(0xFF1A1608)

// Surface
internal val BackgroundDark = Color(0xFF0D0F1A)
internal val SurfaceDark = Color(0xFF16192B)
internal val SurfaceDimDark = Color(0xFF080910)
internal val ScrimDark = Color(0xBF000000)
internal val ErrorDark = Color(0xFFFBBF24)
internal val DestructiveDark = Color(0xFFF87171)

// Text
internal val TextPrimaryDark = Color(0xFFF3F4F8)
internal val TextSecondaryDark = Color(0xFFB8BDD0)
internal val TextTertiaryDark = Color(0xFF9EA4BC)
internal val TextDisabledDark = Color(0xFF4E536B)

val SleepDarkColors = darkColorScheme(
    background = BackgroundDark,
    surface = SurfaceDark,
    surfaceDim = SurfaceDimDark,
    primary = PrimaryDark,
    onPrimary = OnPrimaryDark,
    primaryContainer = PrimaryContainerDark,
    onPrimaryContainer = OnPrimaryContainerDark,
    secondary = SecondaryDark,
    onSecondary = OnSecondaryDark,
    error = ErrorDark,
    onError = OnPrimaryDark,
    onBackground = TextPrimaryDark,
    onSurface = TextPrimaryDark,
    onSurfaceVariant = TextTertiaryDark,
    scrim = ScrimDark,
)

val DefaultSleepStageColors = SleepStageColors()
val LocalSleepStageColors = staticCompositionLocalOf { DefaultSleepStageColors }

@Composable
fun SleepAppTheme(
    content: @Composable () -> Unit
) {
    val systemDensity = LocalDensity.current
    val appDensity = Density(systemDensity.density, systemDensity.fontScale.coerceIn(1.0f, 1.2f))
    CompositionLocalProvider(LocalDensity provides appDensity) {
        MaterialTheme(
            colorScheme = SleepDarkColors,
            typography = sleepTypography(),
        ) {
            CompositionLocalProvider(
                LocalSleepStageColors provides DefaultSleepStageColors,
                content = content
            )
        }
    }
}

object SleepTheme {
    val primary: Color
        @Composable get() = MaterialTheme.colorScheme.primary
    val onPrimary: Color
        @Composable get() = MaterialTheme.colorScheme.onPrimary
    val primaryContainer: Color
        @Composable get() = MaterialTheme.colorScheme.primaryContainer
    val onPrimaryContainer: Color
        @Composable get() = MaterialTheme.colorScheme.onPrimaryContainer
    val secondary: Color
        @Composable get() = MaterialTheme.colorScheme.secondary
    val onSecondary: Color
        @Composable get() = MaterialTheme.colorScheme.onSecondary

    val background: Color
        @Composable get() = MaterialTheme.colorScheme.background
    val surface: Color
        @Composable get() = MaterialTheme.colorScheme.surface
    val surfaceDim: Color
        @Composable get() = MaterialTheme.colorScheme.surfaceDim
    val scrim: Color
        @Composable get() = MaterialTheme.colorScheme.scrim
    val warning: Color
        @Composable get() = MaterialTheme.colorScheme.error
    val error: Color
        @Composable get() = DestructiveDark

    val textPrimary: Color
        @Composable get() = TextPrimaryDark
    val textSecondary: Color
        @Composable get() = TextSecondaryDark
    val textTertiary: Color
        @Composable get() = TextTertiaryDark
    val textDisabled: Color
        @Composable get() = TextDisabledDark

    val iconPrimary: Color
        @Composable get() = TextPrimaryDark
    val iconSecondary: Color
        @Composable get() = TextSecondaryDark

    val stage: SleepStageColors
        @Composable get() = LocalSleepStageColors.current
}
