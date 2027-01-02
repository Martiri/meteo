package it.franco.meteo.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.franco.meteo.domain.consensus.ConsensusEngine
import it.franco.meteo.domain.model.HourlyForecast
import it.franco.meteo.domain.model.ObservedStationReading
import it.franco.meteo.ui.theme.LocalMeteoPalette
import it.franco.meteo.ui.theme.MeteoTypography
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun HomeConsensusBadge(
    activeModelCount: Int,
    tempSpreadC: Double?,
    modifier: Modifier = Modifier
) {
    if (activeModelCount <= 0) return
    val palette = LocalMeteoPalette.current
    val dotColor = when {
        tempSpreadC == null -> palette.accent
        tempSpreadC <= ConsensusEngine.SPREAD_LOW_MAX_C -> palette.success
        tempSpreadC <= ConsensusEngine.SPREAD_MODERATE_MAX_C -> palette.warning
        else -> palette.danger
    }
    val spreadText = tempSpreadC?.let { " · Spread ±${String.format(Locale.US, "%.1f", it)}°" }.orEmpty()
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(palette.bgSurfaceLow)
            .border(1.dp, palette.accent.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = "ICON-2I / High-Res · $activeModelCount modelli$spreadText",
            style = MeteoTypography.tabularCaption.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
            color = palette.accent
        )
    }
}

@Composable
fun ObservedStationChip(
    station: ObservedStationReading,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoPalette.current
    val metrics = buildList {
        station.temperatureC?.let { add("${String.format(Locale.US, "%.1f", it)}°C") }
        station.humidityPercent?.let { add("UR $it%") }
        station.windSpeedKmh?.let { add("${it.roundToInt()} km/h") }
        station.rain1hMm?.takeIf { it > 0.0 }?.let { add("${String.format(Locale.US, "%.1f", it)} mm/h") }
    }
    if (metrics.isEmpty()) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.bgSurfaceLow)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Live ${station.source}: ${station.stationName} (${String.format(Locale.US, "%.1f", station.distanceKm)} km)",
            color = palette.textMuted,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Text(
            text = metrics.joinToString(" · "),
            style = MeteoTypography.tabularCaption.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
            color = palette.textPrimary
        )
    }
}

@Composable
fun HourlyTemperatureSparkline(
    hours: List<HourlyForecast>,
    modifier: Modifier = Modifier
) {
    if (hours.size < 2) return
    val palette = LocalMeteoPalette.current
    val slice = hours.take(12)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .padding(horizontal = 4.dp, vertical = 4.dp)
    ) {
        val temps = slice.map { it.temperatureC }
        val minT = temps.min()
        val maxT = temps.max()
        val span = max(maxT - minT, 1.0)
        val stepX = size.width / (slice.size - 1).coerceAtLeast(1)

        val linePath = Path()
        slice.forEachIndexed { idx, hour ->
            val x = idx * stepX
            val y = size.height - (((hour.temperatureC - minT) / span) * (size.height - 8f)).toFloat() - 4f
            if (idx == 0) linePath.moveTo(x, y) else linePath.lineTo(x, y)
        }
        drawPath(
            path = linePath,
            color = palette.accent,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        slice.firstOrNull()?.let { first ->
            val y0 = size.height - (((first.temperatureC - minT) / span) * (size.height - 8f)).toFloat() - 4f
            drawCircle(color = palette.accent, radius = 3.5.dp.toPx(), center = Offset(0f, y0))
        }
    }
}

@Composable
fun DailyTempRangeBar(
    dayMinC: Double,
    dayMaxC: Double,
    weekMinC: Double,
    weekMaxC: Double,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoPalette.current
    val span = max(weekMaxC - weekMinC, 1.0)
    val startFrac = ((dayMinC - weekMinC) / span).toFloat().coerceIn(0f, 0.9f)
    val endFrac = ((dayMaxC - weekMinC) / span).toFloat().coerceIn(startFrac + 0.08f, 1f)
    Canvas(
        modifier = modifier
            .height(6.dp)
            .clip(RoundedCornerShape(999.dp))
    ) {
        drawRect(color = palette.bgSurfaceLow, size = size)
        val xStart = size.width * startFrac
        val xEnd = size.width * endFrac
        drawRoundRect(
            brush = Brush.horizontalGradient(
                colors = listOf(palette.accent, palette.warning),
                startX = xStart,
                endX = xEnd
            ),
            topLeft = Offset(xStart, 0f),
            size = androidx.compose.ui.geometry.Size(max(xEnd - xStart, 6f), size.height)
        )
    }
}

@Composable
fun UvScaleBar(
    uvIndex: Double,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoPalette.current
    val frac = (uvIndex / 11.0).toFloat().coerceIn(0.05f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(palette.bgSurfaceLow)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(frac)
                .fillMaxHeight()
                .clip(RoundedCornerShape(999.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(palette.success, palette.warning, palette.danger)
                    )
                )
        )
    }
}
