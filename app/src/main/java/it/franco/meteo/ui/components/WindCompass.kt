package it.franco.meteo.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import it.franco.meteo.ui.theme.LocalMeteoPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun WindCompass(
    directionDeg: Int,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp
) {
    val palette = LocalMeteoPalette.current
    Canvas(modifier = modifier.size(size)) {
        val radius = this.size.minDimension / 2f - 4.dp.toPx()
        val center = Offset(this.size.width / 2f, this.size.height / 2f)

        drawCircle(
            color = palette.borderSubtle,
            radius = radius,
            center = center,
            style = Stroke(width = 1.5.dp.toPx())
        )

        val rad = (directionDeg - 90.0) * PI / 180.0
        val tip = Offset(
            x = center.x + (radius * 0.75f * cos(rad)).toFloat(),
            y = center.y + (radius * 0.75f * sin(rad)).toFloat()
        )
        val tail = Offset(
            x = center.x - (radius * 0.45f * cos(rad)).toFloat(),
            y = center.y - (radius * 0.45f * sin(rad)).toFloat()
        )

        drawLine(
            color = palette.accent,
            start = tail,
            end = tip,
            strokeWidth = 2.5.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawCircle(
            color = palette.accent,
            radius = 3.5.dp.toPx(),
            center = tip
        )
    }
}

fun windDirectionLabel(deg: Int): String {
    val dirs = listOf("N", "NE", "E", "SE", "S", "SO", "O", "NO")
    val index = (((deg % 360) + 360) % 360 + 22) / 45 % 8
    return dirs[index]
}
