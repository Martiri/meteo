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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.franco.meteo.domain.excursion.ExcursionExtendedRiskCalculators
import it.franco.meteo.domain.excursion.GpxCriticalPoint
import it.franco.meteo.domain.excursion.GpxPointEvaluation
import it.franco.meteo.domain.excursion.GpxProfileEngine
import it.franco.meteo.domain.excursion.StageEvaluationSummary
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
    modifier: Modifier = Modifier,
    stageSummaries: List<StageEvaluationSummary> = emptyList()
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
            .solidGlassSurface(22.dp, palette, elevationTier = GlassTier.STANDARD)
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
            GlassPillChip(
                label = "Punti ($pinsCount)",
                selected = false,
                onClick = onOpenPins
            )
        }

        CursorInspectorHud(evaluation = current)

        GpxElevationCanvas(
            evaluations = evaluations,
            criticalPoints = criticalPoints,
            stageSummaries = stageSummaries,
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
                        GlassPillChip(
                            label = "km ${String.format(Locale.US, "%.1f", cp.distanceKm)} · ${cp.shortLabel}",
                            selected = safeIdx == cp.index,
                            accentColor = cColor,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                cursorIdx = cp.index.coerceIn(0, evaluations.lastIndex)
                            }
                        )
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
            val stagePrefix = if (evaluation.stageIndex != null) {
                "T${evaluation.stageIndex + 1} · ${evaluation.dateIso.takeLast(5)} · "
            } else {
                ""
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(rColor.copy(alpha = 0.16f))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "$stagePrefix${evaluation.etaLabel} · ${evaluation.level.labelIt}",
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
    stageSummaries: List<StageEvaluationSummary>,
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

        if (stageSummaries.size > 1) {
            stageSummaries.dropLast(1).forEach { summary ->
                val sx = xOf(summary.stage.endKm)
                drawLine(
                    color = palette.accent.copy(alpha = 0.7f),
                    start = Offset(sx, 0f),
                    end = Offset(sx, size.height),
                    strokeWidth = 1.4.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                )
            }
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
    departureMinutes: Int,
    paceMultiplier: Double,
    estimatedDurationMin: Int,
    sunsetIso: String?,
    onDepartureChange: (Int) -> Unit,
    onPaceChange: (Double) -> Unit,
    modifier: Modifier = Modifier,
    customAvgSpeedKmh: Double? = null,
    autoEffectiveSpeedKmh: Double = 3.5,
    isMultiDay: Boolean = false,
    onCustomAvgSpeedChange: (Double?) -> Unit = {}
) {
    val palette = LocalMeteoPalette.current
    val sunsetMin = ExcursionExtendedRiskCalculators.parseIsoTimeToMinutes(sunsetIso)
    val startMin = departureMinutes.coerceIn(0, 1439)
    val endMin = startMin + estimatedDurationMin
    val marginMin = sunsetMin?.minus(endMin)
    val barColor = when {
        marginMin == null -> palette.accent
        marginMin < 0 -> palette.danger
        marginMin < 45 -> palette.warning
        else -> palette.success
    }
    var useManualSpeed by remember(customAvgSpeedKmh != null) { mutableStateOf(customAvgSpeedKmh != null) }
    var speedText by remember(customAvgSpeedKmh) {
        mutableStateOf(String.format(Locale.US, "%.1f", customAvgSpeedKmh ?: autoEffectiveSpeedKmh))
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .solidGlassSurface(22.dp, palette, elevationTier = GlassTier.STANDARD)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!isMultiDay) {
            DepartureTimeSelectorSection(
                startMin = startMin,
                onDepartureChange = onDepartureChange
            )
        }

        Text(
            text = if (isMultiDay) "Velocità media globale (ereditata dalle tappe)" else "Velocità media stimata",
            color = palette.textMuted,
            fontSize = 11.sp
        )
        GlassSegmentedControl(
            options = listOf(false to "Auto", true to "Manuale km/h"),
            selected = useManualSpeed,
            onSelect = { manual ->
                useManualSpeed = manual
                if (manual) {
                    val parsed = speedText.replace(",", ".").toDoubleOrNull()?.coerceIn(0.5, 60.0) ?: autoEffectiveSpeedKmh
                    speedText = String.format(Locale.US, "%.1f", parsed)
                    onCustomAvgSpeedChange(parsed)
                } else {
                    onCustomAvgSpeedChange(null)
                }
            }
        )

        if (!useManualSpeed) {
            GlassSegmentedControl(
                options = listOf(0.8 to "Veloce", 1.0 to "Standard", 1.25 to "Calmo"),
                selected = listOf(0.8, 1.0, 1.25).minByOrNull { kotlin.math.abs(it - paceMultiplier) } ?: 1.0,
                onSelect = onPaceChange
            )
            Text(
                text = "Media stimata: ${String.format(Locale.US, "%.1f", autoEffectiveSpeedKmh)} km/h (pesata D+/D-)",
                style = MeteoTypography.tabularCaption,
                color = palette.textMuted
            )
        } else {
            ManualSpeedStepperRow(
                speedText = speedText,
                onSpeedTextChange = { next ->
                    speedText = next
                    val parsed = next.replace(",", ".").toDoubleOrNull()
                    if (parsed != null && parsed in 0.5..60.0) onCustomAvgSpeedChange(parsed)
                },
                onStep = { delta ->
                    val curr = speedText.replace(",", ".").toDoubleOrNull() ?: autoEffectiveSpeedKmh
                    val next = ((curr + delta) * 10.0).roundToInt() / 10.0
                    val clamped = next.coerceIn(0.5, 60.0)
                    speedText = String.format(Locale.US, "%.1f", clamped)
                    onCustomAvgSpeedChange(clamped)
                }
            )
            Text(
                text = "Pesata su salite e discese · Durata totale = km / media",
                color = palette.textMuted,
                fontSize = 11.sp
            )
        }

        if (isMultiDay) {
            Text(
                text = "Durata totale stimata: ${estimatedDurationMin / 60}h ${(estimatedDurationMin % 60).toString().padStart(2, '0')}m",
                style = MeteoTypography.tabularCaption.copy(fontWeight = FontWeight.SemiBold),
                color = palette.textPrimary
            )
        } else {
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
                val dayOrigin = minOf(360, startMin)
                val totalSpan = ((sunsetMin ?: 1080) + 90 - dayOrigin).coerceAtLeast(1).toFloat()
                val startFrac = ((startMin - dayOrigin) / totalSpan).coerceIn(0f, 0.9f)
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
}

@Composable
private fun ManualSpeedStepperRow(
    speedText: String,
    onSpeedTextChange: (String) -> Unit,
    onStep: (Double) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        GlassIconButton(
            icon = Icons.Rounded.Remove,
            contentDescription = "Riduci velocità 0.5 km/h",
            onClick = { onStep(-0.5) }
        )
        OutlinedTextField(
            value = speedText,
            onValueChange = onSpeedTextChange,
            label = { Text("Velocità media") },
            suffix = { Text("km/h", style = MeteoTypography.tabularCaption) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            textStyle = MeteoTypography.tabularBody.copy(fontWeight = FontWeight.SemiBold),
            modifier = Modifier.weight(1f)
        )
        GlassIconButton(
            icon = Icons.Rounded.Add,
            contentDescription = "Aumenta velocità 0.5 km/h",
            onClick = { onStep(0.5) }
        )
    }
}

@Composable
private fun DepartureTimeSelectorSection(
    startMin: Int,
    onDepartureChange: (Int) -> Unit
) {
    val palette = LocalMeteoPalette.current
    val presetMinutes = remember { listOf(360, 480, 600, 720) }
    var useManualTime by remember { mutableStateOf(startMin !in presetMinutes) }

    Text(text = "Partenza", color = palette.textMuted, fontSize = 11.sp)
    GlassSegmentedControl(
        options = listOf(false to "Preset", true to "Manuale HH:mm"),
        selected = useManualTime,
        onSelect = { manual ->
            useManualTime = manual
            if (!manual) {
                val nearest = presetMinutes.minByOrNull { kotlin.math.abs(it - startMin) } ?: 480
                onDepartureChange(nearest)
            }
        }
    )
    if (!useManualTime) {
        GlassSegmentedControl(
            options = listOf(360 to "06:00", 480 to "08:00", 600 to "10:00", 720 to "12:00"),
            selected = presetMinutes.minByOrNull { kotlin.math.abs(it - startMin) } ?: 480,
            onSelect = onDepartureChange
        )
    } else {
        ManualTimeStepperRow(
            departureMinutes = startMin,
            onDepartureMinutesChange = onDepartureChange
        )
        Text(
            text = "Formato HH:mm (es. 05:30, 14:15) · Step ±15 min",
            color = palette.textMuted,
            fontSize = 11.sp
        )
    }
}

@Composable
internal fun ManualTimeStepperRow(
    departureMinutes: Int,
    onDepartureMinutesChange: (Int) -> Unit
) {
    var timeText by remember { mutableStateOf(GpxProfileEngine.formatMinutes(departureMinutes)) }
    LaunchedEffect(departureMinutes) {
        if (GpxProfileEngine.parseTimeToMinutes(timeText) != departureMinutes) {
            timeText = GpxProfileEngine.formatMinutes(departureMinutes)
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        GlassIconButton(
            icon = Icons.Rounded.Remove,
            contentDescription = "Anticipa partenza 15 min",
            onClick = {
                val next = (departureMinutes - 15).coerceIn(0, 1439)
                timeText = GpxProfileEngine.formatMinutes(next)
                onDepartureMinutesChange(next)
            }
        )
        OutlinedTextField(
            value = timeText,
            onValueChange = { raw ->
                val filtered = raw.filter { it.isDigit() || it == ':' || it == '.' }.take(5)
                timeText = filtered
                GpxProfileEngine.parseTimeToMinutes(filtered)?.let(onDepartureMinutesChange)
            },
            label = { Text("Orario partenza") },
            placeholder = { Text("07:30") },
            singleLine = true,
            textStyle = MeteoTypography.tabularBody.copy(fontWeight = FontWeight.SemiBold),
            modifier = Modifier.weight(1f)
        )
        GlassIconButton(
            icon = Icons.Rounded.Add,
            contentDescription = "Posticipa partenza 15 min",
            onClick = {
                val next = (departureMinutes + 15).coerceIn(0, 1439)
                timeText = GpxProfileEngine.formatMinutes(next)
                onDepartureMinutesChange(next)
            }
        )
    }
}

private fun scrubberRiskColor(level: RiskLevel, low: Color, mod: Color, ext: Color): Color = when (level) {
    RiskLevel.LOW -> low
    RiskLevel.MODERATE -> mod
    RiskLevel.HIGH -> Color(0xFFF97316)
    RiskLevel.EXTREME -> ext
}
