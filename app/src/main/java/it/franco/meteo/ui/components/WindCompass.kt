package it.franco.meteo.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.franco.meteo.ui.theme.LocalMeteoPalette
import it.franco.meteo.ui.theme.MeteoTypography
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

@Composable
fun WindCompassLarge(
    directionDeg: Int,
    speedText: String,
    gustsText: String,
    modifier: Modifier = Modifier,
    size: Dp = 196.dp
) {
    val palette = LocalMeteoPalette.current
    val animatedDeg by animateFloatAsState(
        targetValue = directionDeg.toFloat(),
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = 0.72f),
        label = "wind_compass_angle"
    )

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val radius = this.size.minDimension / 2f - 20.dp.toPx()
            val center = Offset(this.size.width / 2f, this.size.height / 2f)

            drawCircle(
                color = palette.borderSubtle,
                radius = radius,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )
            drawCircle(
                color = palette.borderSubtle.copy(alpha = 0.4f),
                radius = radius * 0.68f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )

            // 16 ticks around the dial
            for (i in 0 until 16) {
                val angle = (i * 22.5 - 90.0) * PI / 180.0
                val isCardinal = i % 4 == 0
                val innerR = if (isCardinal) radius - 10.dp.toPx() else radius - 5.dp.toPx()
                val start = Offset(
                    x = center.x + (innerR * cos(angle)).toFloat(),
                    y = center.y + (innerR * sin(angle)).toFloat()
                )
                val end = Offset(
                    x = center.x + (radius * cos(angle)).toFloat(),
                    y = center.y + (radius * sin(angle)).toFloat()
                )
                drawLine(
                    color = if (isCardinal) palette.textPrimary.copy(alpha = 0.8f) else palette.textMuted.copy(alpha = 0.4f),
                    start = start,
                    end = end,
                    strokeWidth = if (isCardinal) 2.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Animated needle pointing to origin direction
            val rad = (animatedDeg - 90.0) * PI / 180.0
            val tip = Offset(
                x = center.x + (radius * 0.92f * cos(rad)).toFloat(),
                y = center.y + (radius * 0.92f * sin(rad)).toFloat()
            )
            val tail = Offset(
                x = center.x - (radius * 0.92f * cos(rad)).toFloat(),
                y = center.y - (radius * 0.92f * sin(rad)).toFloat()
            )
            drawLine(
                color = palette.accent.copy(alpha = 0.35f),
                start = tail,
                end = center,
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = palette.accent,
                start = center,
                end = tip,
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawCircle(
                color = palette.accent,
                radius = 5.dp.toPx(),
                center = tip
            )
        }

        Text(
            text = "N",
            style = MeteoTypography.tabularCaption.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
            color = palette.accent,
            modifier = Modifier.align(Alignment.TopCenter)
        )
        Text(
            text = "E",
            style = MeteoTypography.tabularCaption.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
            color = palette.textMuted,
            modifier = Modifier.align(Alignment.CenterEnd)
        )
        Text(
            text = "S",
            style = MeteoTypography.tabularCaption.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
            color = palette.textMuted,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
        Text(
            text = "O",
            style = MeteoTypography.tabularCaption.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
            color = palette.textMuted,
            modifier = Modifier.align(Alignment.CenterStart)
        )

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = speedText,
                style = MeteoTypography.cardValue.copy(fontSize = 24.sp, fontWeight = FontWeight.SemiBold),
                color = palette.textPrimary
            )
            Text(
                text = "Raffiche $gustsText",
                style = MeteoTypography.tabularCaption.copy(fontSize = 11.sp),
                color = palette.textMuted
            )
        }
    }
}

fun windDirectionLabel(deg: Int): String {
    val dirs = listOf("N", "NE", "E", "SE", "S", "SO", "O", "NO")
    val index = (((deg % 360) + 360) % 360 + 22) / 45 % 8
    return dirs[index]
}
