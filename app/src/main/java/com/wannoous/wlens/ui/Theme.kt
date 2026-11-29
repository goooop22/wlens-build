package com.wannoous.wlens.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.wannoous.wlens.settings.Prefs

object WColors {
    val seeds = listOf(
        0xFFD6C0FF, 0xFFECB4EC, 0xFFFFB2BF, 0xFFFFB4A2,
        0xFF86D3E3, 0xFF8CD2F2, 0xFFA2C9FF, 0xFFB9C3FF,
        0xFFC5CF80, 0xFFB0D58C, 0xFFA3D79B, 0xFF86D8C4,
        0xFFC8C8C8, 0xFFE8BDB0, 0xFFFFB77C, 0xFFEFC068
    ).map { Color(it) }

    val fallbackAccent = Color(0xFF3B82F6)

    fun seedAccent(seed: Color, dark: Boolean): Color {
        if (dark) return seed
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(
            android.graphics.Color.rgb(
                (seed.red * 255).toInt(), (seed.green * 255).toInt(), (seed.blue * 255).toInt()
            ), hsv
        )
        hsv[2] = hsv[2] * 0.62f
        hsv[1] = minOf(1f, hsv[1] * 1.3f + 0.1f)
        return Color(android.graphics.Color.HSVToColor(hsv))
    }
}

@Composable
fun WLensTheme(prefs: Prefs, content: @Composable () -> Unit) {
    val dark = when (prefs.themeMode) {
        1 -> false
        2 -> true
        else -> isSystemInDarkTheme()
    }
    val context = LocalContext.current
    val dynamic = prefs.scheme < 0 && Build.VERSION.SDK_INT >= 31

    val base: ColorScheme = when {
        dynamic && dark -> dynamicDarkColorScheme(context)
        dynamic && !dark -> dynamicLightColorScheme(context)
        else -> {
            val accent = if (prefs.scheme in WColors.seeds.indices)
                WColors.seedAccent(WColors.seeds[prefs.scheme], dark) else WColors.fallbackAccent
            if (dark) darkColorScheme(
                primary = accent,
                onPrimary = Color.Black,
                background = if (prefs.pureBlack) Color.Black else Color(0xFF14151C),
                onBackground = Color.White,
                surface = if (prefs.pureBlack) Color(0xFF1C1F26) else Color(0xFF22242D),
                onSurface = Color.White,
                surfaceVariant = if (prefs.pureBlack) Color(0xFF1C1F26) else Color(0xFF22242D),
                onSurfaceVariant = Color(0xFFB9BDC3),
                outline = Color(0xFF444850),
                secondary = Color(0xFFB9BDC3)
            ) else lightColorScheme(
                primary = accent,
                onPrimary = Color.White,
                background = Color(0xFFFBF8FF),
                onBackground = Color(0xFF1B1B21),
                surface = Color(0xFFEEEBF5),
                onSurface = Color(0xFF1B1B21),
                surfaceVariant = Color(0xFFEEEBF5),
                onSurfaceVariant = Color(0xFF6C6F7D),
                outline = Color(0xFFC9CBD6),
                secondary = Color(0xFF6C6F7D)
            )
        }
    }

    val scheme = if (dynamic && dark && prefs.pureBlack) {
        base.copy(background = Color.Black, surface = Color(0xFF1C1F26), surfaceVariant = Color(0xFF1C1F26))
    } else base

    MaterialTheme(colorScheme = scheme, content = content)
}
