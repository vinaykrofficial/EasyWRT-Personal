package com.easywrt.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontFamily

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
    AMOLED("AMOLED")
}

@Immutable
data class EasyWRTColors(
    val bg: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val border: Color,
    val text1: Color,
    val text2: Color,
    val text3: Color,
    val blue: Color,
    val green: Color,
    val amber: Color,
    val red: Color,
    val download: Color,
    val upload: Color,
    val isDark: Boolean,
    val isAmoled: Boolean
)

val LocalBarPadding = staticCompositionLocalOf { PaddingValues(0.dp) }

val LocalEasyWRTColors = staticCompositionLocalOf {
    EasyWRTColors(
        bg = DarkBg, surface = DarkSurface, surfaceAlt = DarkSurfaceAlt, border = DarkBorder,
        text1 = DarkText1, text2 = DarkText2, text3 = DarkText3,
        blue = UnifiBlueDark, green = UnifiGreenDark, amber = UnifiAmber, red = UnifiRed,
        download = UnifiGreenDark, upload = UnifiBlueDark, isDark = true, isAmoled = false
    )
}

@Composable
fun EasyWRTTheme(
    mode: ThemeMode = ThemeMode.DARK,
    fontFamily: FontFamily = FontFamily.Default,
    content: @Composable () -> Unit
) {
    val sysDark = isSystemInDarkTheme()
    val useDark = when (mode) {
        ThemeMode.SYSTEM -> sysDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
    }
    val useAmoled = mode == ThemeMode.AMOLED

    val ext = when {
        useAmoled -> EasyWRTColors(
            bg = AmoledBg, surface = AmoledSurface, surfaceAlt = AmoledSurfaceAlt, border = AmoledBorder,
            text1 = AmoledText1, text2 = AmoledText2, text3 = AmoledText3,
            blue = UnifiBlueDark, green = UnifiGreenDark, amber = UnifiAmber, red = UnifiRed,
            download = UnifiGreenDark, upload = UnifiBlueDark, isDark = true, isAmoled = true
        )
        useDark -> EasyWRTColors(
            bg = DarkBg, surface = DarkSurface, surfaceAlt = DarkSurfaceAlt, border = DarkBorder,
            text1 = DarkText1, text2 = DarkText2, text3 = DarkText3,
            blue = UnifiBlueDark, green = UnifiGreenDark, amber = UnifiAmber, red = UnifiRed,
            download = UnifiGreenDark, upload = UnifiBlueDark, isDark = true, isAmoled = false
        )
        else -> EasyWRTColors(
            bg = LightBg, surface = LightSurface, surfaceAlt = LightSurfaceAlt, border = LightBorder,
            text1 = LightText1, text2 = LightText2, text3 = LightText3,
            blue = UnifiBlue, green = UnifiGreen, amber = UnifiAmber, red = UnifiRed,
            download = UnifiGreen, upload = UnifiBlue, isDark = false, isAmoled = false
        )
    }

    val m3Scheme = if (useDark) {
        darkColorScheme(
            primary = ext.blue,
            secondary = ext.green,
            tertiary = ext.amber,
            background = ext.bg,
            surface = ext.surface,
            surfaceVariant = ext.surfaceAlt,
            outline = ext.border,
            onPrimary = Color.White,
            onBackground = ext.text1,
            onSurface = ext.text1,
            onSurfaceVariant = ext.text2,
            error = ext.red
        )
    } else {
        lightColorScheme(
            primary = ext.blue,
            secondary = ext.green,
            tertiary = ext.amber,
            background = ext.bg,
            surface = ext.surface,
            surfaceVariant = ext.surfaceAlt,
            outline = ext.border,
            onPrimary = Color.White,
            onBackground = ext.text1,
            onSurface = ext.text1,
            onSurfaceVariant = ext.text2,
            error = ext.red
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val ctrl = WindowCompat.getInsetsController(window, view)
            ctrl.isAppearanceLightStatusBars = !useDark
            ctrl.isAppearanceLightNavigationBars = !useDark
        }
    }

    CompositionLocalProvider(LocalEasyWRTColors provides ext) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = easyWrtTypography(fontFamily),
            content = content
        )
    }
}
