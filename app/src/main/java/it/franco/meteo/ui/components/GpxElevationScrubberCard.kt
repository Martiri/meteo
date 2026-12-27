package it.franco.meteo.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.franco.meteo.domain.excursion.ExcursionExtendedRiskCalculators
import it.franco.meteo.domain.excursion.GpxCriticalPoint
import it.franco.meteo.domain.excursion.GpxPointEvaluation
import it.franco.meteo.domain.excursion.GpxProfileEngine
import it.franco.meteo.domain.model.RiskLevel
import it.franco.meteo.ui.theme.LocalMeteoPalette
import it.franco.meteo.ui.theme.MeteoTypography
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GpxElevationScrubberCard(
    routeName: String,
    distanceKm: Double,
    gainM: Int,
    evaluations: List<GpxPointEvaluation>,
    criticalPoints: List<GpxCriticalPoint>,
    pinsCount: Int,
    onOpenPins: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (evaluations.size < 2) return
    val palette = LocalMeteoPalette.current
    val haptic = LocalHapticFeedback.current
    val peakIdx = remember(evaluations) {
        evaluations.indices.maxByOrNull { evaluations[it].point.elevationM } ?: 0
    }
    var cursorIdx by remember(evaluations) { mutableIntStateOf(peakIdx) }
    val safeIdx = cursorIdx.coerceIn(0, evaluations.lastIndex)
    val current = evaluations[safeIdx]

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(palette.bgSurface)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(20.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Altimetria GPX & Punti Critici",
                    color = palette.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "$routeName · ${String.format(Locale.US, "%.1f", distanceKm)} km · D+ $gainM m",
                    style = MeteoTypography.tabularCaption,
                    color = palette.textMuted
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.bgSurfaceHigh)
                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(999.dp))
                    .clickable(onClick = onOpenPins)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "Punti ($pinsCount)",
                    color = palette.textMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        CursorInspectorHud(evaluation = current)

        GpxElevationCanvas(
            evaluations = evaluations,
            criticalPoints = criticalPoints,
            cursorIdx = safeIdx,
            onCursorChange = { newIdx -> cursorIdx = newIdx.coerceIn(0, evaluations.lastIndex) }
        )

        Slider(
            value = safeIdx.toFloat(),
            onValueChange = { cursorIdx = it.roundToInt().coerceIn(0, evaluations.lastIndex) },
            valueRange = 0f..evaluations.lastIndex.toFloat()
        )

        if (criticalPoints.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(text = "Salta ai punti critici meteo:", color = palette.textMuted, fontSize = 11.sp)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    criticalPoints.forEach { cp ->
                        val cColor = scrubberRiskColor(cp.level, palette.success, palette.warning, palette.danger)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(cColor.copy(alpha = 0.14f))
                                .border(1.dp, cColor.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    cursorIdx = cp.index.coerceIn(0, evaluations.lastIndex)
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "km ${String.format(Locale.US, "%.1f", cp.distanceKm)} · ${cp.shortLabel}",
                                style = MeteoTypography.tabularCaption.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                                color = palette.textPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CursorInspectorHud(evaluation: GpxPointEvaluation) {
    val palette = LocalMeteoPalette.current
    val rColor = scrubberRiskColor(evaluation.level, palette.success, palette.warning, palette.danger)
    val slopePrefix = if (evaluation.point.slopePercent > 0) "+" else ""
    val precipText = when {
        evaluation.snowfallCm >= 0.1 -> "Neve ${String.format(Locale.US, "%.1f", evaluation.snowfallCm)} cm/h"
        evaluation.precipMm >= 0.1 -> "${String.format(Locale.US, "%.1f", evaluation.precipMm)} mm/h"
        else -> "Asciutto"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.bgSurfaceLow)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(14.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${String.format(Locale.US, "%.2f", evaluation.point.distanceKm)} km",
                    style = MeteoTypography.tabularCaption.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.accent
                )
                Text(
                    text = "${evaluation.point.elevationM} m",
                    style = MeteoTypography.tabularBody.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.textPrimary
                )
                Text(
                    text = "$slopePrefix${evaluation.point.slopePercent}%",
                    style = MeteoTypography.tabularCaption,
                    color = palette.textMuted
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(rColor.copy(alpha = 0.16f))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "${evaluation.etaLabel} · ${evaluation.level.labelIt}",
                    style = MeteoTypography.tabularCaption.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                    color = rColor
                )
            }
        }
        val w80 = evaluation.wind80mKmh?.let { " · 80m ${it.roundToInt()}" }.orEmpty()
        Text(
            text = "${String.format(Locale.US, "%.1f", evaluation.tempC)}° (perc. ${evaluation.apparentTempC.roundToInt()}°) · " +
                "Vento ${evaluation.wind10mKmh.roundToInt()}/${evaluation.gustKmh.roundToInt()} km/h$w80 · $precipText",
            style = MeteoTypography.tabularCaption,
            color = palette.textMuted
        )
        Text(
            text = evaluation.reason,
            color = if (evaluation.level == RiskLevel.LOW) palette.success else rColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun GpxElevationCanvas(
    evaluations: List<GpxPointEvaluation>,
    criticalPoints: List<GpxCriticalPoint>,
    cursorIdx: Int,
    onCursorChange: (Int) -> Unit
) {
    val palette = LocalMeteoPalette.current
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(140.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(palette.bgSurfaceLow)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(14.dp))
            .pointerInput(evaluations) {
                detectTapGestures { offset ->
                    val ratio = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onCursorChange((ratio * evaluations.lastIndex).roundToInt())
                }
            }
            .pointerInput(evaluations) {
                detectHorizontalDragGestures { change, _ ->
                    val ratio = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onCursorChange((ratio * evaluations.lastIndex).roundToInt())
                }
            }
            .padding(horizontal = 8.dp, vertical = 14.dp)
    ) {
        val maxD = max(evaluations.last().point.distanceKm, 0.1)
        val rawMin = evaluations.minOf { it.point.elevationM }.toDouble()
        val rawMax = evaluations.maxOf { it.point.elevationM }.toDouble()
        val minE = floor((rawMin - 25.0) / 10.0) * 10.0
        val maxE = ceil((rawMax + 35.0) / 10.0) * 10.0
        val spanE = max(maxE - minE, 60.0)

        fun xOf(dist: Double): Float = ((dist / maxD) * size.width).toFloat()
        fun yOf(elev: Double): Float = size.height - (((elev - minE) / spanE) * size.height).toFloat()

        val areaPath = Path().apply {
            moveTo(xOf(evaluations.first().point.distanceKm), size.height)
            evaluations.forEach { ev -> lineTo(xOf(ev.point.distanceKm), yOf(ev.point.elevationM.toDouble())) }
            lineTo(xOf(evaluations.last().point.distanceKm), size.height)
            close()
        }
        drawPath(
            path = areaPath,
            brush = Brush.verticalGradient(listOf(palette.accent.copy(alpha = 0.24f), Color.Transparent))
        )

        val freezeRef = evaluations.mapNotNull { it.freezingLevelM }.average()
        if (!freezeRef.isNaN() && freezeRef in minE..maxE) {
            val fy = yOf(freezeRef)
            drawLine(
                color = palette.accent.copy(alpha = 0.85f),
                start = Offset(0f, fy),
                end = Offset(size.width, fy),
                strokeWidth = 1.2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
            )
        }
        val snowRef = evaluations.mapNotNull { it.snowlineM }.average()
        if (!snowRef.isNaN() && snowRef in minE..maxE) {
            val sy = yOf(snowRef)
            drawLine(
                color = palette.textPrimary.copy(alpha = 0.55f),
                start = Offset(0f, sy),
                end = Offset(size.width, sy),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 6f))
            )
        }

        for (i in 1 until evaluations.size) {
            val prev = evaluations[i - 1]
            val curr = evaluations[i]
            drawLine(
                color = scrubberRiskColor(curr.level, palette.success, palette.warning, palette.danger),
                start = Offset(xOf(prev.point.distanceKm), yOf(prev.point.elevationM.toDouble())),
                end = Offset(xOf(curr.point.distanceKm), yOf(curr.point.elevationM.toDouble())),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        criticalPoints.forEach { cp ->
            val ev = evaluations.getOrNull(cp.index) ?: return@forEach
            val cColor = scrubberRiskColor(cp.level, palette.success, palette.warning, palette.danger)
            val center = Offset(xOf(ev.point.distanceKm), yOf(ev.point.elevationM.toDouble()))
            drawCircle(color = cColor.copy(alpha = 0.25f), radius = 8.dp.toPx(), center = center)
            drawCircle(color = cColor, radius = 4.dp.toPx(), center = center)
        }

        val cur = evaluations[cursorIdx]
        val cx = xOf(cur.point.distanceKm)
        val cy = yOf(cur.point.elevationM.toDouble())
        val cCol = scrubberRiskColor(cur.level, palette.success, palette.warning, palette.danger)
        drawLine(
            color = palette.textPrimary.copy(alpha = 0.85f),
            start = Offset(cx, 0f),
            end = Offset(cx, size.height),
            strokeWidth = 1.2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
        )
        drawCircle(color = cCol.copy(alpha = 0.30f), radius = 10.dp.toPx(), center = Offset(cx, cy))
        drawCircle(color = palette.textPrimary, radius = 5.dp.toPx(), center = Offset(cx, cy))
    }
}

@Composable
fun DepartureAndDaylightCard(
    departureHour: Int,
    paceMultiplier: Double,
    estimatedDurationMin: Int,
    sunsetIso: String?,
    onDepartureChange: (Int) -> Unit,
    onPaceChange: (Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoPalette.current
    val sunsetMin = ExcursionExtendedRiskCalculators.parseIsoTimeToMinutes(sunsetIso)
    val startMin = departureHour * 60
    val endMin = startMin + estimatedDurationMin
    val marginMin = sunsetMin?.minus(endMin)
    val barColor = when {
        marginMin == null -> palette.accent
        marginMin < 0 -> palette.danger
        marginMin < 45 -> palette.warning
        else -> palette.success
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(palette.bgSurface)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(20.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(text = "Partenza", color = palette.textMuted, fontSize = 12.sp)
                listOf(6, 8, 10, 12).forEach { h ->
                    val sel = h == departureHour
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (sel) palette.accent.copy(alpha = 0.20f) else palette.bgSurfaceLow)
                            .border(1.dp, if (sel) palette.accent else palette.borderSubtle, RoundedCornerShape(999.dp))
                            .clickable { onDepartureChange(h) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "${h.toString().padStart(2, '0')}",
                            style = MeteoTypography.tabularCaption.copy(fontWeight = FontWeight.SemiBold),
                            color = if (sel) palette.textPrimary else palette.textMuted
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(0.8 to "Vel", 1.0 to "Std", 1.25 to "Calmo").forEach { (pace, label) ->
                    val sel = kotlin.math.abs(paceMultiplier - pace) < 0.05
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (sel) palette.accent.copy(alpha = 0.20f) else palette.bgSurfaceLow)
                            .border(1.dp, if (sel) palette.accent else palette.borderSubtle, RoundedCornerShape(999.dp))
                            .clickable { onPaceChange(pace) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(text = label, color = if (sel) palette.textPrimary else palette.textMuted, fontSize = 11.sp)
                    }
                }
            }
        }

        val endLabel = GpxProfileEngine.formatMinutes(endMin)
        val sunLabel = sunsetMin?.let { GpxProfileEngine.formatMinutes(it) } ?: "N/D"
        val marginText = when {
            marginMin == null -> "Durata ${estimatedDurationMin / 60}h ${(estimatedDurationMin % 60).toString().padStart(2, '0')}m"
            marginMin < 0 -> "Buio ($marginMin min)"
            else -> "Margine +$marginMin min"
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = "Fine: $endLabel · Tramonto $sunLabel",
                style = MeteoTypography.tabularCaption,
                color = palette.textPrimary
            )
            Text(text = marginText, style = MeteoTypography.tabularCaption.copy(fontWeight = FontWeight.SemiBold), color = barColor)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(palette.bgSurfaceLow)
        ) {
            val totalSpan = ((sunsetMin ?: 1080) + 90 - 360).coerceAtLeast(1).toFloat()
            val startFrac = ((startMin - 360) / totalSpan).coerceIn(0f, 0.9f)
            val widthFrac = ((endMin - startMin) / totalSpan).coerceIn(0.05f, 1f - startFrac)
            Box(
                modifier = Modifier
                    .fillMaxWidth(startFrac + widthFrac)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(999.dp))
                    .background(barColor.copy(alpha = 0.85f))
            )
        }
    }
}

private fun scrubberRiskColor(level: RiskLevel, low: Color, mod: Color, ext: Color): Color = when (level) {
    RiskLevel.LOW -> low
    RiskLevel.MODERATE -> mod
    RiskLevel.HIGH -> Color(0xFFF97316)
    RiskLevel.EXTREME -> ext
}
