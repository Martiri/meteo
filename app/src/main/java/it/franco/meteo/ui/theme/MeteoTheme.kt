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
    val bgSurfaceLow: Color,
    val bgSurfaceHigh: Color,
    val bgSheet: Color,
    val bgGlass: Color,
    val borderSubtle: Color,
    val borderGlass: Color,
    val textPrimary: Color,
    val textMuted: Color,
    val accent: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val orbPrimary: Color = Color(0x3338BDF8),
    val orbSecondary: Color = Color(0x18FBBF24)
) {
    val backgroundBrush: Brush
        get() = Brush.verticalGradient(
            0.0f to bgTop,
            0.45f to Color(0xFF0B1116).compositeOver(bgBottom),
            1.0f to bgBottom
        )
}

val LocalMeteoPalette = staticCompositionLocalOf {
    amoledPalette()
}

fun amoledPalette(): MeteoPalette = MeteoPalette(
    bgTop = Color(0xFF09090B),
    bgBottom = Color(0xFF09090B),
    bgSurface = Color(0xFF121215),
    bgSurfaceLow = Color(0xFF0D0D10),
    bgSurfaceHigh = Color(0xFF1C1C21),
    bgSheet = Color(0xFF121215),
    bgGlass = Color(0xE0121215),
    borderSubtle = Color(0xFF27272A),
    borderGlass = Color(0x1FFFFFFF),
    textPrimary = Color(0xFFFAFAFA),
    textMuted = Color(0xFFA1A1AA),
    accent = Color(0xFF38BDF8),
    success = Color(0xFF34D399),
    warning = Color(0xFFFBBF24),
    danger = Color(0xFFFB7185),
    orbPrimary = Color(0x2238BDF8),
    orbSecondary = Color(0x1434D399)
)

fun atmosphericPalette(weatherCode: Int, isDay: Boolean): MeteoPalette {
    val (top, bottom, accent) = when {
        WmoCodeMapper.isStorm(weatherCode) -> Triple(
            Color(0xFF142132),
            Color(0xFF0A0F14),
            Color(0xFF8ED5FF)
        )
        WmoCodeMapper.isPrecipitation(weatherCode) -> Triple(
            Color(0xFF0F2B44),
            Color(0xFF0A0F14),
            Color(0xFF8ED5FF)
        )
        !isDay -> Triple(
            Color(0xFF0E1D2F),
            Color(0xFF0A0F14),
            Color(0xFF8ED5FF)
        )
        weatherCode in 2..3 || weatherCode in 45..48 -> Triple(
            Color(0xFF182A3B),
            Color(0xFF0A0F14),
            Color(0xFF8ED5FF)
        )
        else -> Triple(
            Color(0xFF0D3350),
            Color(0xFF0A0F14),
            Color(0xFF8ED5FF)
        )
    }
    val (orb1, orb2) = when {
        WmoCodeMapper.isStorm(weatherCode) -> Color(0x307DD3FC) to Color(0x28F97316)
        WmoCodeMapper.isSnow(weatherCode) -> Color(0x38BAE6FD) to Color(0x28818CF8)
        WmoCodeMapper.isPrecipitation(weatherCode) -> Color(0x3838BDF8) to Color(0x2414B8A6)
        !isDay -> Color(0x2E38BDF8) to Color(0x226366F1)
        else -> Color(0x4038BDF8) to Color(0x22FBBF24)
    }

    return MeteoPalette(
        bgTop = top,
        bgBottom = bottom,
        bgSurface = Color(0xE6131C26),
        bgSurfaceLow = Color(0xCC0E151D),
        bgSurfaceHigh = Color(0xFF1C2733),
        bgSheet = Color(0xFF121A23),
        bgGlass = Color(0xEB101820),
        borderSubtle = Color(0xFF263340),
        borderGlass = Color(0x24FFFFFF),
        textPrimary = Color(0xFFF1F5F9),
        textMuted = Color(0xFF94A3B8),
        accent = accent,
        success = Color(0xFF34D399),
        warning = Color(0xFFFBBF24),
        danger = Color(0xFFFB7185),
        orbPrimary = orb1,
        orbSecondary = orb2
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
fun AtmosphericGlassBackdrop(modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier) {
    val palette = LocalMeteoPalette.current
    androidx.compose.foundation.Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette.orbPrimary, Color.Transparent),
                center = androidx.compose.ui.geometry.Offset(w * 0.14f, h * 0.06f),
                radius = w * 0.95f
            ),
            radius = w * 0.95f,
            center = androidx.compose.ui.geometry.Offset(w * 0.14f, h * 0.06f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette.orbSecondary, Color.Transparent),
                center = androidx.compose.ui.geometry.Offset(w * 0.94f, h * 0.28f),
                radius = w * 0.78f
            ),
            radius = w * 0.78f,
            center = androidx.compose.ui.geometry.Offset(w * 0.94f, h * 0.28f)
        )
    }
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
