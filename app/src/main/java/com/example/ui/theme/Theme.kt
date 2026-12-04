package com.example.ui.theme

import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.preferences.AppThemeOption

@Immutable
data class ShimakuExtendedColors(
    val activeCardSurface: Color,
    val activeCardBorder: Color,
    val inactiveCardSurface: Color,
    val floatingRailContainer: Color,
    val floatingRailContent: Color,
    val scrubberColor: Color,
    val isDark: Boolean
)

val LocalShimakuExtendedColors = staticCompositionLocalOf {
    ShimakuExtendedColors(
        activeCardSurface = MochaActiveCard,
        activeCardBorder = MochaYellow,
        inactiveCardSurface = MochaSurface0,
        floatingRailContainer = MochaSurface1,
        floatingRailContent = MochaText,
        scrubberColor = MochaPeach,
        isDark = true
    )
}

private val CatppuccinMochaColorScheme: ColorScheme = darkColorScheme(
    primary = MochaMauve,
    onPrimary = MochaCrust,
    primaryContainer = MochaSurface1,
    onPrimaryContainer = MochaText,
    secondary = MochaYellow,
    onSecondary = MochaCrust,
    secondaryContainer = MochaSurface0,
    onSecondaryContainer = MochaYellow,
    tertiary = MochaPeach,
    onTertiary = MochaCrust,
    background = MochaBase,
    onBackground = MochaText,
    surface = MochaBase,
    onSurface = MochaText,
    surfaceVariant = MochaSurface0,
    onSurfaceVariant = MochaSubtext0,
    surfaceContainerLowest = MochaCrust,
    surfaceContainerLow = MochaMantle,
    surfaceContainer = MochaSurface0,
    surfaceContainerHigh = MochaSurface1,
    outline = MochaSurface2,
    error = MochaRed,
    onError = MochaCrust
)

private val CatppuccinLatteColorScheme: ColorScheme = lightColorScheme(
    primary = LatteMauve,
    onPrimary = Color.White,
    primaryContainer = LatteSurface0,
    onPrimaryContainer = LatteText,
    secondary = LatteYellow,
    onSecondary = Color.White,
    secondaryContainer = LatteActiveCard,
    onSecondaryContainer = LatteText,
    tertiary = LattePeach,
    onTertiary = Color.White,
    background = LatteBase,
    onBackground = LatteText,
    surface = LatteBase,
    onSurface = LatteText,
    surfaceVariant = LatteSurface0,
    onSurfaceVariant = LatteSubtext0,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = LatteMantle,
    surfaceContainer = LatteSurface0,
    surfaceContainerHigh = LatteSurface1,
    outline = LatteSurface2,
    error = LatteRed,
    onError = Color.White
)

private val WarmCreamColorScheme: ColorScheme = lightColorScheme(
    primary = CreamPrimary,
    onPrimary = Color.White,
    primaryContainer = CreamActiveCard,
    onPrimaryContainer = CreamInk,
    secondary = CreamAmber,
    onSecondary = Color.White,
    secondaryContainer = CreamActiveCard,
    onSecondaryContainer = CreamInk,
    tertiary = CreamAmber,
    onTertiary = Color.White,
    background = CreamBackground,
    onBackground = CreamInk,
    surface = CreamBackground,
    onSurface = CreamInk,
    surfaceVariant = CreamSurfaceLow,
    onSurfaceVariant = CreamMutedInk,
    surfaceContainerLowest = CreamInactiveCard,
    surfaceContainerLow = CreamSurfaceLow,
    surfaceContainer = CreamInactiveCard,
    surfaceContainerHigh = CreamActiveCard,
    outline = CreamOutline,
    error = CreamError,
    onError = Color.White
)

private val ShimakuShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ShimakuTheme(
    themeOption: AppThemeOption = AppThemeOption.CATPPUCCIN_MOCHA,
    reduceMotionPreference: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val systemReduceMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }
    val reduceMotion = reduceMotionPreference || systemReduceMotion

    val (colorScheme, extendedColors) = when (themeOption) {
        AppThemeOption.CATPPUCCIN_MOCHA -> CatppuccinMochaColorScheme to ShimakuExtendedColors(
            activeCardSurface = MochaActiveCard,
            activeCardBorder = MochaYellow.copy(alpha = 0.7f),
            inactiveCardSurface = MochaSurface0,
            floatingRailContainer = MochaSurface1,
            floatingRailContent = MochaText,
            scrubberColor = MochaPeach,
            isDark = true
        )

        AppThemeOption.CATPPUCCIN_LATTE -> CatppuccinLatteColorScheme to ShimakuExtendedColors(
            activeCardSurface = LatteActiveCard,
            activeCardBorder = LatteYellow.copy(alpha = 0.8f),
            inactiveCardSurface = Color.White,
            floatingRailContainer = LatteSurface0,
            floatingRailContent = LatteText,
            scrubberColor = LattePeach,
            isDark = false
        )

        AppThemeOption.WARM_CREAM -> WarmCreamColorScheme to ShimakuExtendedColors(
            activeCardSurface = CreamActiveCard,
            activeCardBorder = CreamAmber.copy(alpha = 0.65f),
            inactiveCardSurface = CreamInactiveCard,
            floatingRailContainer = CreamRailBg,
            floatingRailContent = CreamRailIcon,
            scrubberColor = CreamAmber,
            isDark = false
        )

        AppThemeOption.DYNAMIC -> {
            val scheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (systemDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                if (systemDark) CatppuccinMochaColorScheme else CatppuccinLatteColorScheme
            }
            scheme to ShimakuExtendedColors(
                activeCardSurface = scheme.secondaryContainer,
                activeCardBorder = scheme.secondary.copy(alpha = 0.65f),
                inactiveCardSurface = scheme.surfaceContainer,
                floatingRailContainer = scheme.surfaceContainerHigh,
                floatingRailContent = scheme.onSurface,
                scrubberColor = scheme.tertiary,
                isDark = systemDark
            )
        }
    }

    CompositionLocalProvider(
        LocalShimakuExtendedColors provides extendedColors,
        LocalReduceMotion provides reduceMotion
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ShimakuTypography,
            shapes = ShimakuShapes,
            content = content
        )
    }
}
