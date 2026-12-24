package it.franco.meteo.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import it.franco.meteo.domain.model.ThemeMode
import it.franco.meteo.domain.model.WmoCodeMapper

@Immutable
data class MeteoPalette(
    val bgTop: Color,
    val bgBottom: Color,
    val bgSurface: Color,
    val bgSheet: Color,
    val bgGlass: Color,
    val borderSubtle: Color,
    val borderGlass: Color,
    val textPrimary: Color,
    val textMuted: Color,
    val accent: Color,
    val success: Color,
    val warning: Color,
    val danger: Color
) {
    val backgroundBrush: Brush
        get() = Brush.verticalGradient(listOf(bgTop, bgBottom))
}

val LocalMeteoPalette = staticCompositionLocalOf {
    amoledPalette()
}

fun amoledPalette(): MeteoPalette = MeteoPalette(
    bgTop = Color(0xFF09090B),
    bgBottom = Color(0xFF09090B),
    bgSurface = Color(0xFF121215),
    bgSheet = Color(0xFF121215),
    bgGlass = Color(0xB8121215),
    borderSubtle = Color(0xFF27272A),
    borderGlass = Color(0x14FFFFFF),
    textPrimary = Color(0xFFFAFAFA),
    textMuted = Color(0xFFA1A1AA),
    accent = Color(0xFF38BDF8),
    success = Color(0xFF10B981),
    warning = Color(0xFFF59E0B),
    danger = Color(0xFFEF4444)
)

fun atmosphericPalette(weatherCode: Int, isDay: Boolean): MeteoPalette {
    val (top, bottom, accent) = when {
        WmoCodeMapper.isStorm(weatherCode) -> Triple(
            Color(0xFF111827),
            Color(0xFF090B10),
            Color(0xFF60A5FA)
        )
        WmoCodeMapper.isPrecipitation(weatherCode) -> Triple(
            Color(0xFF0E1F38),
            Color(0xFF090D16),
            Color(0xFF38BDF8)
        )
        !isDay -> Triple(
            Color(0xFF0B1324),
            Color(0xFF070A12),
            Color(0xFF7DD3FC)
        )
        weatherCode in 2..3 || weatherCode in 45..48 -> Triple(
            Color(0xFF1E293B),
            Color(0xFF0F172A),
            Color(0xFF93C5FD)
        )
        else -> Triple(
            Color(0xFF0C2D4D),
            Color(0xFF0A1628),
            Color(0xFF38BDF8)
        )
    }

    return MeteoPalette(
        bgTop = top,
        bgBottom = bottom,
        bgSurface = Color(0x14FFFFFF),
        bgSheet = Color(0x14FFFFFF).compositeOver(bottom),
        bgGlass = Color(0xB8121215),
        borderSubtle = Color(0x1FFFFFFF),
        borderGlass = Color(0x1FFFFFFF),
        textPrimary = Color(0xFFFAFAFA),
        textMuted = Color(0xFFCBD5E1),
        accent = accent,
        success = Color(0xFF10B981),
        warning = Color(0xFFF59E0B),
        danger = Color(0xFFEF4444)
    )
}

object MeteoTypography {
    val heroTemp = TextStyle(
        fontSize = 72.sp,
        fontWeight = FontWeight.Light,
        letterSpacing = (-2).sp,
        fontFeatureSettings = "tnum"
    )
    val cardValue = TextStyle(
        fontSize = 22.sp,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum"
    )
    val tabularBody = TextStyle(
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum"
    )
    val tabularCaption = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Normal,
        fontFeatureSettings = "tnum"
    )
}

@Composable
fun MeteoTheme(
    themeMode: ThemeMode,
    weatherCode: Int = 0,
    isDay: Boolean = true,
    content: @Composable () -> Unit
) {
    val palette = if (themeMode == ThemeMode.AMOLED_DARK) {
        amoledPalette()
    } else {
        atmosphericPalette(weatherCode, isDay)
    }

    CompositionLocalProvider(LocalMeteoPalette provides palette) {
        androidx.compose.material3.MaterialTheme(
            colorScheme = androidx.compose.material3.darkColorScheme(
                primary = palette.accent,
                background = palette.bgBottom,
                surface = palette.bgSheet,
                onPrimary = Color(0xFF09090B),
                onBackground = palette.textPrimary,
                onSurface = palette.textPrimary
            ),
            content = content
        )
    }
}
