package it.franco.meteo.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.franco.meteo.domain.excursion.DayOutlookSummary
import it.franco.meteo.domain.excursion.ExcursionActivity
import it.franco.meteo.domain.excursion.GpxPoint
import it.franco.meteo.domain.excursion.GpxProfileEngine
import it.franco.meteo.domain.excursion.GpxSummary
import it.franco.meteo.domain.excursion.RoutePin
import it.franco.meteo.domain.excursion.RouteStage
import it.franco.meteo.domain.excursion.StageEvaluationSummary
import it.franco.meteo.domain.model.RiskLevel
import it.franco.meteo.domain.model.ThemeMode
import it.franco.meteo.ui.theme.LocalMeteoPalette
import it.franco.meteo.ui.theme.MeteoTheme
import it.franco.meteo.ui.theme.MeteoTypography
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun MultiDaySummaryCard(
    stageSummaries: List<StageEvaluationSummary>,
    totalDistanceKm: Double,
    onOpenPlanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoPalette.current
    val subtitle = if (stageSummaries.isEmpty()) {
        "1 giorno · traccia intera (${String.format(Locale.US, "%.1f", totalDistanceKm)} km)"
    } else {
        val first = stageSummaries.first().stage.dateIso.takeLast(5)
        val last = stageSummaries.last().stage.dateIso.takeLast(5)
        "${stageSummaries.size} tappe · dal $first al $last"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .solidGlassSurface(22.dp, palette, elevationTier = GlassTier.STANDARD)
            .clickable(onClick = onOpenPlanner)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DateRange,
                    contentDescription = "Piano multi-giorno",
                    tint = palette.accent,
                    modifier = Modifier.size(18.dp)
                )
                Column {
                    Text(
                        text = "Piano Multi-Giorno",
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(text = subtitle, color = palette.textMuted, fontSize = 11.sp)
                }
            }
            GlassPillChip(
                label = if (stageSummaries.isEmpty()) "Dividi in tappe" else "Modifica",
                selected = stageSummaries.isNotEmpty(),
                onClick = onOpenPlanner
            )
        }

        if (stageSummaries.isEmpty()) {
            Text(
                text = "Dividi la traccia GPX in tratti personalizzati e assegna ciascuna tappa a un giorno e un'ora di partenza.",
                color = palette.textMuted,
                fontSize = 12.sp
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.bgSurfaceLow)
                    .border(1.dp, palette.borderSubtle.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
            ) {
                stageSummaries.forEachIndexed { idx, summary ->
                    if (idx > 0) {
                        HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.45f), thickness = 0.5.dp)
                    }
                    StageSummaryRow(summary = summary)
                }
            }
        }
    }
}

@Composable
private fun StageSummaryRow(summary: StageEvaluationSummary) {
    val palette = LocalMeteoPalette.current
    val rColor = multiDayRiskColor(summary.overallLevel, palette.success, palette.warning, palette.danger)
    val marginText = summary.daylightMarginMin?.let { m ->
        if (m < 0) "Buio $m m" else "+$m m luce"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(rColor))
                Text(
                    text = summary.stage.name,
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = summary.stage.dateIso.takeLast(5),
                style = MeteoTypography.tabularCaption.copy(fontWeight = FontWeight.SemiBold),
                color = palette.accent
            )
        }
        val kmRange = "${String.format(Locale.US, "%.1f", summary.stage.startKm)}–" +
            "${String.format(Locale.US, "%.1f", summary.stage.endKm)} km"
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$kmRange · D+ ${summary.elevationGainM} m · ${summary.startEtaLabel} → ${summary.endEtaLabel}",
                style = MeteoTypography.tabularCaption,
                color = palette.textMuted
            )
            marginText?.let {
                Text(
                    text = it,
                    style = MeteoTypography.tabularCaption.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                    color = if ((summary.daylightMarginMin ?: 0) < 0) palette.danger else palette.success
                )
            }
        }
        val precipStr = if (summary.totalPrecipMm >= 0.2) {
            " · ${String.format(Locale.US, "%.1f", summary.totalPrecipMm)} mm"
        } else {
            ""
        }
        Text(
            text = "${summary.tempMinC.roundToInt()}° / ${summary.tempMaxC.roundToInt()}° · " +
                "Raff. ${summary.maxGustKmh.roundToInt()} km/h$precipStr · ${summary.highlightReason}",
            color = if (summary.overallLevel == RiskLevel.LOW) palette.textMuted else rColor,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultiDayPlannerSheet(
    gpxTrack: GpxSummary,
    activity: ExcursionActivity,
    dayOutlooks: List<DayOutlookSummary>,
    globalCustomAvgSpeedKmh: Double?,
    paceMultiplier: Double,
    onApplyStages: (List<RouteStage>) -> Unit,
    onClearStages: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalMeteoPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.bgSheet,
        contentColor = palette.textPrimary,
        scrimColor = Color(0x99000000)
    ) {
        MultiDayPlannerSheetContent(
            gpxTrack = gpxTrack,
            activity = activity,
            dayOutlooks = dayOutlooks,
            globalCustomAvgSpeedKmh = globalCustomAvgSpeedKmh,
            paceMultiplier = paceMultiplier,
            onApplyStages = onApplyStages,
            onClearStages = onClearStages,
            onDismiss = onDismiss
        )
    }
}

@Composable
internal fun MultiDayPlannerSheetContent(
    gpxTrack: GpxSummary,
    activity: ExcursionActivity,
    dayOutlooks: List<DayOutlookSummary>,
    globalCustomAvgSpeedKmh: Double?,
    paceMultiplier: Double,
    onApplyStages: (List<RouteStage>) -> Unit,
    onClearStages: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalMeteoPalette.current
    val haptic = LocalHapticFeedback.current
    val totalKm = max(gpxTrack.distanceKm, 0.5)
    val availableDates = remember(dayOutlooks) { dayOutlooks.map { it.dateIso } }

    var draftStages by remember(gpxTrack.name, gpxTrack.stages) {
        mutableStateOf(
            if (gpxTrack.stages.isNotEmpty()) {
                gpxTrack.stages.sortedBy { it.startKm }
            } else {
                listOf(
                    RouteStage(
                        id = "stage_${System.currentTimeMillis()}_1",
                        name = "Tappa 1",
                        startKm = 0.0,
                        endKm = roundToTenth(totalKm),
                        dateIso = availableDates.firstOrNull() ?: "2026-12-28",
                        departureHour = 8,
                        departureMinutes = 8 * 60
                    )
                )
            }
        )
    }

    val autoGlobalSpeed = remember(gpxTrack.profilePoints, activity, paceMultiplier) {
        GpxProfileEngine.defaultEffectiveAvgSpeedKmh(gpxTrack.profilePoints, activity, paceMultiplier)
    }

    fun splitStageAt(stageIdx: Int, splitKmRaw: Double, nextStageName: String? = null) {
        draftStages = splitStageInList(draftStages, availableDates, stageIdx, splitKmRaw, nextStageName)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Pianifica Escursione Multi-Giorno",
                    color = palette.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${gpxTrack.name} · ${String.format(Locale.US, "%.1f", totalKm)} km · D+ ${gpxTrack.elevationGainM} m",
                    style = MeteoTypography.tabularCaption,
                    color = palette.textMuted
                )
            }
            TextButton(onClick = {
                onClearStages()
                onDismiss()
            }) {
                Text("1 giorno", color = palette.textMuted)
            }
        }

        TrackSplitVisualBar(profilePoints = gpxTrack.profilePoints, stages = draftStages)

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 2.dp)
        ) {
            item(key = "add_stage") {
                GlassPillChip(
                    label = "+ Aggiungi tappa",
                    selected = false,
                    icon = Icons.Rounded.Add,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val lastIdx = draftStages.lastIndex
                        val last = draftStages[lastIdx]
                        splitStageAt(lastIdx, (last.startKm + last.endKm) / 2.0)
                    }
                )
            }
            items(gpxTrack.waypoints.filter { it.distanceKm > 0.5 && it.distanceKm < totalKm - 0.5 }, key = { it.id }) { wp ->
                GlassPillChip(
                    label = "Dividi a ${wp.name} (${String.format(Locale.US, "%.1f", wp.distanceKm)} km)",
                    selected = false,
                    onClick = {
                        val idx = draftStages.indexOfFirst { wp.distanceKm > it.startKm + 0.5 && wp.distanceKm < it.endKm - 0.5 }
                        if (idx >= 0) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            splitStageAt(idx, wp.distanceKm, nextStageName = "Da ${wp.name}")
                        }
                    }
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .height(420.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(draftStages, key = { _, st -> st.id }) { idx, stage ->
                val isLast = idx == draftStages.lastIndex
                val maxEndKm = if (isLast) totalKm else draftStages[idx + 1].endKm - 0.5
                val stagePts = gpxTrack.profilePoints.filter { it.distanceKm in stage.startKm..stage.endKm }
                val effectiveSpeed = stage.customAvgSpeedKmh ?: globalCustomAvgSpeedKmh ?: autoGlobalSpeed
                val estDurationMin = estimateStagePreviewDuration(
                    stage = stage,
                    stagePts = stagePts,
                    activity = activity,
                    paceMultiplier = paceMultiplier,
                    globalCustomAvgSpeedKmh = globalCustomAvgSpeedKmh,
                    effectiveSpeed = effectiveSpeed
                )
                val gainM = computeGain(stagePts)

                EditableStageCard(
                    state = StageCardState(
                        index = idx,
                        stage = stage,
                        canDelete = draftStages.size > 1,
                        canSlideEnd = !isLast && maxEndKm > stage.startKm + 0.5,
                        maxEndKm = maxEndKm,
                        elevationGainM = gainM,
                        estDurationMin = estDurationMin,
                        fallbackSpeedKmh = globalCustomAvgSpeedKmh ?: autoGlobalSpeed
                    ),
                    dayOutlooks = dayOutlooks,
                    actions = StageCardActions(
                        onNameChange = { nextName ->
                            draftStages = draftStages.toMutableList().apply { set(idx, stage.copy(name = nextName)) }
                        },
                        onEndKmChange = { newEndRaw ->
                            draftStages = updateStageEndKm(draftStages, idx, newEndRaw, maxEndKm)
                        },
                        onDateChange = { dateIso ->
                            draftStages = draftStages.toMutableList().apply { set(idx, stage.copy(dateIso = dateIso)) }
                        },
                        onDepartureChange = { minutes ->
                            val safeMin = minutes.coerceIn(0, 1439)
                            draftStages = draftStages.toMutableList().apply {
                                set(idx, stage.copy(departureHour = safeMin / 60, departureMinutes = safeMin))
                            }
                        },
                        onCustomSpeedChange = { speed ->
                            draftStages = draftStages.toMutableList().apply { set(idx, stage.copy(customAvgSpeedKmh = speed)) }
                        },
                        onDelete = {
                            draftStages = deleteStageAt(draftStages, idx)
                        }
                    )
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                Text("Annulla")
            }
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onApplyStages(draftStages)
                    onDismiss()
                },
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF09090B)),
                modifier = Modifier.weight(2f).defaultMinSize(minHeight = 48.dp)
            ) {
                Text(
                    text = "Applica piano (${draftStages.size} ${if (draftStages.size == 1) "tappa" else "tappe"})",
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun TrackSplitVisualBar(
    profilePoints: List<GpxPoint>,
    stages: List<RouteStage>
) {
    val palette = LocalMeteoPalette.current
    if (profilePoints.size < 2 || stages.isEmpty()) return
    val stageColors = listOf(
        palette.accent.copy(alpha = 0.30f),
        palette.success.copy(alpha = 0.28f),
        palette.warning.copy(alpha = 0.28f),
        Color(0xFFA78BFA).copy(alpha = 0.28f)
    )
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(palette.bgSurfaceLow)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(14.dp))
            .padding(horizontal = 6.dp, vertical = 8.dp)
    ) {
        val maxD = max(profilePoints.last().distanceKm, 0.1)
        val minE = floor(profilePoints.minOf { it.elevationM }.toDouble() - 20.0)
        val maxE = ceil(profilePoints.maxOf { it.elevationM }.toDouble() + 20.0)
        val spanE = max(maxE - minE, 40.0)

        fun xOf(d: Double): Float = ((d / maxD) * size.width).toFloat()
        fun yOf(e: Double): Float = size.height - (((e - minE) / spanE) * size.height).toFloat()

        stages.forEachIndexed { idx, st ->
            val sx = xOf(st.startKm)
            val ex = xOf(st.endKm)
            drawRect(
                color = stageColors[idx % stageColors.size],
                topLeft = Offset(sx, 0f),
                size = androidx.compose.ui.geometry.Size((ex - sx).coerceAtLeast(1f), size.height)
            )
            if (idx < stages.lastIndex) {
                drawLine(
                    color = palette.textPrimary.copy(alpha = 0.75f),
                    start = Offset(ex, 0f),
                    end = Offset(ex, size.height),
                    strokeWidth = 1.4.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f))
                )
            }
        }

        val linePath = Path().apply {
            moveTo(xOf(profilePoints.first().distanceKm), yOf(profilePoints.first().elevationM.toDouble()))
            profilePoints.drop(1).forEach { pt ->
                lineTo(xOf(pt.distanceKm), yOf(pt.elevationM.toDouble()))
            }
        }
        drawPath(
            path = linePath,
            color = palette.textPrimary.copy(alpha = 0.9f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
        )
    }
}

private data class StageCardState(
    val index: Int,
    val stage: RouteStage,
    val canDelete: Boolean,
    val canSlideEnd: Boolean,
    val maxEndKm: Double,
    val elevationGainM: Int,
    val estDurationMin: Int,
    val fallbackSpeedKmh: Double
)

private data class StageCardActions(
    val onNameChange: (String) -> Unit,
    val onEndKmChange: (Double) -> Unit,
    val onDateChange: (String) -> Unit,
    val onDepartureChange: (Int) -> Unit,
    val onCustomSpeedChange: (Double?) -> Unit,
    val onDelete: () -> Unit
)

@Composable
private fun EditableStageCard(
    state: StageCardState,
    dayOutlooks: List<DayOutlookSummary>,
    actions: StageCardActions
) {
    val index = state.index
    val stage = state.stage
    val canDelete = state.canDelete
    val canSlideEnd = state.canSlideEnd
    val maxEndKm = state.maxEndKm
    val elevationGainM = state.elevationGainM
    val estDurationMin = state.estDurationMin
    val fallbackSpeedKmh = state.fallbackSpeedKmh
    val onNameChange = actions.onNameChange
    val onEndKmChange = actions.onEndKmChange
    val onDateChange = actions.onDateChange
    val onDepartureChange = actions.onDepartureChange
    val onCustomSpeedChange = actions.onCustomSpeedChange
    val onDelete = actions.onDelete
    val palette = LocalMeteoPalette.current
    val legKm = (stage.endKm - stage.startKm).coerceAtLeast(0.0)
    val startMin = stage.effectiveDepartureMinutes
    val arrivalMin = startMin + estDurationMin
    val presetMinutes = remember { listOf(360, 420, 480, 600, 720) }
    var useManualTime by remember(stage.id) { mutableStateOf(startMin !in presetMinutes) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .solidGlassSurface(18.dp, palette, elevationTier = GlassTier.STANDARD)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.accent.copy(alpha = 0.18f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "T${index + 1}",
                    style = MeteoTypography.tabularCaption.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.accent
                )
            }
            OutlinedTextField(
                value = stage.name,
                onValueChange = onNameChange,
                singleLine = true,
                modifier = Modifier.weight(1f),
                textStyle = MeteoTypography.tabularBody.copy(fontSize = 14.sp)
            )
            if (canDelete) {
                IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Rimuovi tappa",
                        tint = palette.danger,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Text(
            text = "Da ${String.format(Locale.US, "%.1f", stage.startKm)} a " +
                "${String.format(Locale.US, "%.1f", stage.endKm)} km " +
                "(${String.format(Locale.US, "%.1f", legKm)} km · D+ $elevationGainM m)",
            style = MeteoTypography.tabularCaption,
            color = palette.textMuted
        )

        if (canSlideEnd) {
            Slider(
                value = stage.endKm.toFloat().coerceIn((stage.startKm + 0.5).toFloat(), maxEndKm.toFloat()),
                onValueChange = { onEndKmChange(it.toDouble()) },
                valueRange = (stage.startKm + 0.5).toFloat()..maxEndKm.toFloat()
            )
        }

        if (dayOutlooks.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(dayOutlooks, key = { it.dateIso }) { day ->
                    val selected = day.dateIso == stage.dateIso
                    val rc = multiDayRiskColor(day.overallLevel, palette.success, palette.warning, palette.danger)
                    Column(
                        modifier = Modifier
                            .width(64.dp)
                            .solidGlassSurface(
                                12.dp,
                                palette,
                                tintColor = if (selected) palette.accent else null,
                                elevationTier = if (selected) GlassTier.TINTED else GlassTier.WELL
                            )
                            .clickable { onDateChange(day.dateIso) }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = day.shortLabel,
                            color = if (selected) palette.accent else palette.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(text = day.subLabel, color = palette.textMuted, fontSize = 9.sp)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(rc))
                            Text(
                                text = "${day.tempMaxC.roundToInt()}°",
                                style = MeteoTypography.tabularCaption.copy(fontSize = 10.sp),
                                color = palette.textPrimary
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = "Partenza", color = palette.textMuted, fontSize = 11.sp)
            GlassPillChip(
                label = if (useManualTime) "Manuale HH:mm" else "Preset",
                selected = useManualTime,
                onClick = { useManualTime = !useManualTime }
            )
        }
        if (!useManualTime) {
            GlassSegmentedControl(
                options = listOf(360 to "06:00", 420 to "07:00", 480 to "08:00", 600 to "10:00", 720 to "12:00"),
                selected = presetMinutes.minByOrNull { kotlin.math.abs(it - startMin) } ?: 480,
                onSelect = onDepartureChange
            )
        } else {
            ManualTimeStepperRow(
                departureMinutes = startMin,
                onDepartureMinutesChange = onDepartureChange
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val isCustom = stage.customAvgSpeedKmh != null
            GlassPillChip(
                label = if (isCustom) "Velocità tappa" else "Velocità globale",
                selected = isCustom,
                onClick = {
                    if (isCustom) onCustomSpeedChange(null) else onCustomSpeedChange(roundToTenth(fallbackSpeedKmh))
                }
            )
            if (isCustom) {
                val curr = stage.customAvgSpeedKmh ?: fallbackSpeedKmh
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    GlassIconButton(
                        icon = Icons.Rounded.Remove,
                        contentDescription = "Riduci velocità tappa",
                        onClick = { onCustomSpeedChange(roundToTenth((curr - 0.5).coerceIn(0.5, 60.0))) }
                    )
                    Text(
                        text = "${String.format(Locale.US, "%.1f", curr)} km/h",
                        style = MeteoTypography.tabularCaption.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.textPrimary
                    )
                    GlassIconButton(
                        icon = Icons.Rounded.Add,
                        contentDescription = "Aumenta velocità tappa",
                        onClick = { onCustomSpeedChange(roundToTenth((curr + 0.5).coerceIn(0.5, 60.0))) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "~${estDurationMin / 60}h ${(estDurationMin % 60).toString().padStart(2, '0')}m · " +
                "Arrivo stimato ${GpxProfileEngine.formatMinutes(arrivalMin)}",
            style = MeteoTypography.tabularCaption.copy(fontWeight = FontWeight.Medium),
            color = palette.accent
        )
    }
}

private fun splitStageInList(
    stages: List<RouteStage>,
    availableDates: List<String>,
    stageIdx: Int,
    splitKmRaw: Double,
    nextStageName: String?
): List<RouteStage> {
    val target = stages.getOrNull(stageIdx) ?: return stages
    val minSplit = target.startKm + 0.5
    val maxSplit = target.endKm - 0.5
    if (maxSplit <= minSplit) return stages
    val splitKm = roundToTenth(splitKmRaw.coerceIn(minSplit, maxSplit))
    val currDateIdx = availableDates.indexOf(target.dateIso)
    val nextDate = availableDates.getOrNull((currDateIdx + 1).coerceAtLeast(0)) ?: target.dateIso
    val firstHalf = target.copy(endKm = splitKm)
    val secondHalf = RouteStage(
        id = "stage_${System.currentTimeMillis()}_${stages.size + 1}",
        name = nextStageName?.takeIf { it.isNotBlank() } ?: "Tappa ${stages.size + 1}",
        startKm = splitKm,
        endKm = target.endKm,
        dateIso = nextDate,
        departureHour = 8,
        departureMinutes = 8 * 60
    )
    return stages.toMutableList().apply {
        set(stageIdx, firstHalf)
        add(stageIdx + 1, secondHalf)
    }
}

private fun updateStageEndKm(
    stages: List<RouteStage>,
    idx: Int,
    newEndRaw: Double,
    maxEndKm: Double
): List<RouteStage> {
    if (idx >= stages.lastIndex) return stages
    val stage = stages[idx]
    val clamped = roundToTenth(newEndRaw.coerceIn(stage.startKm + 0.5, maxEndKm))
    return stages.toMutableList().apply {
        set(idx, stage.copy(endKm = clamped))
        set(idx + 1, get(idx + 1).copy(startKm = clamped))
    }
}

private fun deleteStageAt(stages: List<RouteStage>, idx: Int): List<RouteStage> {
    if (stages.size <= 1) return stages
    val stage = stages[idx]
    val nextList = stages.toMutableList()
    nextList.removeAt(idx)
    if (idx == 0) {
        nextList[0] = nextList[0].copy(startKm = 0.0)
    } else {
        nextList[idx - 1] = nextList[idx - 1].copy(endKm = stage.endKm)
    }
    return nextList
}

private fun estimateStagePreviewDuration(
    stage: RouteStage,
    stagePts: List<GpxPoint>,
    activity: ExcursionActivity,
    paceMultiplier: Double,
    globalCustomAvgSpeedKmh: Double?,
    effectiveSpeed: Double
): Int = if (stagePts.size >= 2) {
    GpxProfileEngine.estimateDurationMin(
        points = stagePts,
        activity = activity,
        paceMultiplier = paceMultiplier,
        customAvgSpeedKmh = stage.customAvgSpeedKmh ?: globalCustomAvgSpeedKmh
    )
} else {
    (((stage.endKm - stage.startKm).coerceAtLeast(0.0) / effectiveSpeed.coerceAtLeast(0.5)) * 60.0).roundToInt()
}

private fun computeGain(points: List<GpxPoint>): Int {
    var gain = 0
    for (i in 1 until points.size) {
        val diff = points[i].elevationM - points[i - 1].elevationM
        if (diff > 0) gain += diff
    }
    return gain
}

private fun roundToTenth(value: Double): Double = (value * 10.0).roundToInt() / 10.0

private fun multiDayRiskColor(level: RiskLevel, low: Color, mod: Color, ext: Color): Color = when (level) {
    RiskLevel.LOW -> low
    RiskLevel.MODERATE -> mod
    RiskLevel.HIGH -> Color(0xFFF97316)
    RiskLevel.EXTREME -> ext
}

@Preview(showBackground = true, backgroundColor = 0xFF09090B, widthDp = 390, heightDp = 360)
@Composable
internal fun MultiDaySummaryCardPreview() {
    val mockSummaries = listOf(
        StageEvaluationSummary(
            stage = RouteStage("s1", "Tappa 1 · Rifugio Duca degli Abruzzi", 0.0, 9.5, "2026-12-28", 8),
            stageIndex = 0,
            distanceKm = 9.5,
            elevationGainM = 620,
            elevationLossM = 210,
            estimatedDurationMin = 210,
            startEtaLabel = "08:00",
            endEtaLabel = "11:30",
            sunsetLabel = "16:45",
            daylightMarginMin = 315,
            tempMinC = 1.0,
            tempMaxC = 5.5,
            maxGustKmh = 28.0,
            totalPrecipMm = 0.0,
            overallLevel = RiskLevel.LOW,
            highlightReason = "Condizioni regolari su questo tratto"
        ),
        StageEvaluationSummary(
            stage = RouteStage("s2", "Tappa 2 · Cresta del Corno", 9.5, 18.0, "2026-12-29", 7),
            stageIndex = 1,
            distanceKm = 8.5,
            elevationGainM = 480,
            elevationLossM = 890,
            estimatedDurationMin = 195,
            startEtaLabel = "07:00",
            endEtaLabel = "10:15",
            sunsetLabel = "16:46",
            daylightMarginMin = 391,
            tempMinC = -3.0,
            tempMaxC = 2.0,
            maxGustKmh = 52.0,
            totalPrecipMm = 2.4,
            overallLevel = RiskLevel.HIGH,
            highlightReason = "Raffiche 52 km/h su tratto esposto"
        )
    )
    MeteoTheme(themeMode = ThemeMode.AMOLED_DARK, weatherCode = 0, isDay = true) {
        Box(modifier = Modifier.background(Color(0xFF09090B)).padding(16.dp)) {
            MultiDaySummaryCard(stageSummaries = mockSummaries, totalDistanceKm = 18.0, onOpenPlanner = {})
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF09090B, widthDp = 390, heightDp = 840)
@Composable
internal fun MultiDayPlannerContentPreview() {
    val pts = (0..18).map { i ->
        val elev = when {
            i < 6 -> 1200 + i * 110
            i < 12 -> 1860 + (i - 6) * 20
            else -> 1980 - (i - 12) * 120
        }
        GpxPoint(44.1 + i * 0.004, 10.8 + i * 0.004, elev, distanceKm = i.toDouble())
    }
    val track = GpxSummary(
        name = "Alta Via Appennino",
        distanceKm = 18.0,
        elevationGainM = 780,
        startPoint = pts.first(),
        peakPoint = pts[12],
        endPoint = pts.last(),
        profilePoints = pts,
        waypoints = listOf(RoutePin("w1", "Rif. Duca", 9.5, 1920, "Pernotto")),
        stages = listOf(
            RouteStage("s1", "Tappa 1", 0.0, 9.5, "2026-12-28", 8),
            RouteStage("s2", "Tappa 2", 9.5, 18.0, "2026-12-29", 7)
        )
    )
    val days = listOf(
        DayOutlookSummary("2026-12-28", "Oggi", "28 Dic", "Oggi 28 Dic", RiskLevel.LOW, 90, 1.0, 6.0, 26.0, 0.0, 0.0, true, true),
        DayOutlookSummary("2026-12-29", "Dom", "29 Dic", "Dom 29 Dic", RiskLevel.MODERATE, 68, -2.0, 3.0, 42.0, 1.5, 1.0, true),
        DayOutlookSummary("2026-12-30", "Mer", "30 Dic", "Mer 30 Dic", RiskLevel.LOW, 84, 0.0, 5.0, 22.0, 0.0, 0.0, false)
    )
    MeteoTheme(themeMode = ThemeMode.AMOLED_DARK, weatherCode = 0, isDay = true) {
        Box(modifier = Modifier.background(Color(0xFF121215)).padding(top = 16.dp)) {
            MultiDayPlannerSheetContent(
                gpxTrack = track,
                activity = ExcursionActivity.TREKKING,
                dayOutlooks = days,
                globalCustomAvgSpeedKmh = null,
                paceMultiplier = 1.0,
                onApplyStages = {},
                onClearStages = {},
                onDismiss = {}
            )
        }
    }
}
