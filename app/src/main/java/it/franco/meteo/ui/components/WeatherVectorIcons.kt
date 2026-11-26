package it.franco.meteo.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import it.franco.meteo.domain.model.WmoCodeMapper

@Composable
fun WeatherVectorIcon(
    weatherCode: Int,
    isDay: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 28.dp
) {
    val sunColor = Color(0xFFFBBF24)
    val moonColor = Color(0xFFCBD5E1)
    val cloudColor = Color(0xFFE2E8F0)
    val rainColor = Color(0xFF38BDF8)
    val stormColor = Color(0xFFF59E0B)
    val snowColor = Color(0xFFBAE6FD)

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.08f, cap = StrokeCap.Round)

        when {
            weatherCode == 0 || weatherCode == 1 -> {
                if (isDay) {
                    drawCircle(
                        color = sunColor,
                        radius = w * 0.28f,
                        center = Offset(w * 0.5f, h * 0.5f)
                    )
                } else {
                    drawCircle(
                        color = moonColor,
                        radius = w * 0.26f,
                        center = Offset(w * 0.48f, h * 0.5f),
                        style = stroke
                    )
                }
            }
            weatherCode == 2 -> {
                if (isDay) {
                    drawCircle(
                        color = sunColor,
                        radius = w * 0.19f,
                        center = Offset(w * 0.34f, h * 0.36f)
                    )
                }
                drawCloud(w, h, cloudColor, offsetY = 0.08f)
            }
            WmoCodeMapper.isStorm(weatherCode) -> {
                drawCloud(w, h, cloudColor, offsetY = -0.06f)
                val bolt = Path().apply {
                    moveTo(w * 0.52f, h * 0.56f)
                    lineTo(w * 0.42f, h * 0.74f)
                    lineTo(w * 0.53f, h * 0.74f)
                    lineTo(w * 0.45f, h * 0.92f)
                }
                drawPath(bolt, color = stormColor, style = stroke)
            }
            WmoCodeMapper.isSnow(weatherCode) -> {
                drawCloud(w, h, cloudColor, offsetY = -0.06f)
                for (x in listOf(0.35f, 0.5f, 0.65f)) {
                    drawCircle(
                        color = snowColor,
                        radius = w * 0.045f,
                        center = Offset(w * x, h * 0.80f)
                    )
                }
            }
            WmoCodeMapper.isPrecipitation(weatherCode) -> {
                drawCloud(w, h, cloudColor, offsetY = -0.06f)
                for (x in listOf(0.35f, 0.5f, 0.65f)) {
                    drawLine(
                        color = rainColor,
                        start = Offset(w * x, h * 0.68f),
                        end = Offset(w * (x - 0.05f), h * 0.86f),
                        strokeWidth = w * 0.07f,
                        cap = StrokeCap.Round
                    )
                }
            }
            else -> {
                drawCloud(w, h, cloudColor, offsetY = 0.02f)
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCloud(
    w: Float,
    h: Float,
    color: Color,
    offsetY: Float
) {
    val cy = h * (0.55f + offsetY)
    drawCircle(color = color, radius = w * 0.18f, center = Offset(w * 0.36f, cy))
    drawCircle(color = color, radius = w * 0.22f, center = Offset(w * 0.53f, cy - h * 0.06f))
    drawCircle(color = color, radius = w * 0.16f, center = Offset(w * 0.68f, cy + h * 0.02f))
    drawLine(
        color = color,
        start = Offset(w * 0.34f, cy + h * 0.10f),
        end = Offset(w * 0.68f, cy + h * 0.10f),
        strokeWidth = w * 0.20f,
        cap = StrokeCap.Round
    )
}
