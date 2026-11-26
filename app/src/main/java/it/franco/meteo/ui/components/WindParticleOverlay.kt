package it.franco.meteo.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import it.franco.meteo.domain.model.WindGridPoint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private class WindParticle(
    var nx: Float,
    var ny: Float,
    var life: Float,
    val maxLife: Float
)

@Composable
fun WindParticleOverlay(
    points: List<WindGridPoint>,
    modifier: Modifier = Modifier
) {
    if (points.isEmpty()) return

    val particles = remember {
        List(90) {
            WindParticle(
                nx = Random.nextFloat(),
                ny = Random.nextFloat(),
                life = Random.nextFloat(),
                maxLife = 0.6f + Random.nextFloat() * 0.6f
            )
        }
    }

    var frameTime by remember { mutableLongStateOf(0L) }
    LaunchedEffect(points) {
        while (true) {
            withFrameNanos { frameTime = it }
        }
    }

    val minLat = remember(points) { points.minOf { it.lat } }
    val maxLat = remember(points) { points.maxOf { it.lat }.coerceAtLeast(minLat + 0.01) }
    val minLon = remember(points) { points.minOf { it.lon } }
    val maxLon = remember(points) { points.maxOf { it.lon }.coerceAtLeast(minLon + 0.01) }

    Canvas(modifier = modifier) {
        // Touch frameTime to trigger 60/120fps redraw
        @Suppress("UNUSED_VARIABLE")
        val tick = frameTime
        val w = size.width
        val h = size.height

        for (p in particles) {
            val lon = minLon + p.nx * (maxLon - minLon)
            val lat = maxLat - p.ny * (maxLat - minLat)

            val nearest = points.minByOrNull { gp ->
                val dLat = gp.lat - lat
                val dLon = gp.lon - lon
                dLat * dLat + dLon * dLon
            } ?: continue

            val rad = (nearest.directionDeg + 180.0 - 90.0) * PI / 180.0
            val speedFactor = (nearest.speedKmh.toFloat() / 60f).coerceIn(0.15f, 1.5f)
            val dx = (cos(rad) * 0.004f * speedFactor).toFloat()
            val dy = (sin(rad) * 0.004f * speedFactor).toFloat()

            val start = Offset(p.nx * w, p.ny * h)
            val end = Offset((p.nx + dx * 4f) * w, (p.ny + dy * 4f) * h)

            val color = when {
                nearest.speedKmh >= 50.0 -> Color(0xFFEF4444)
                nearest.speedKmh >= 30.0 -> Color(0xFFF59E0B)
                else -> Color(0xFF38BDF8)
            }.copy(alpha = (1f - p.life / p.maxLife).coerceIn(0.1f, 0.85f))

            drawLine(
                color = color,
                start = start,
                end = end,
                strokeWidth = 2.2f,
                cap = StrokeCap.Round
            )

            p.nx += dx
            p.ny += dy
            p.life += 0.016f
            if (p.life >= p.maxLife || p.nx < 0f || p.nx > 1f || p.ny < 0f || p.ny > 1f) {
                p.nx = Random.nextFloat()
                p.ny = Random.nextFloat()
                p.life = 0f
            }
        }
    }
}
