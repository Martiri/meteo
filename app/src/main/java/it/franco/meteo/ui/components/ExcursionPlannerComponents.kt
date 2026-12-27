package it.franco.meteo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.franco.meteo.domain.excursion.DayOutlookSummary
import it.franco.meteo.domain.excursion.EmiliaRomagnaAlertSummary
import it.franco.meteo.domain.excursion.ExcursionMode
import it.franco.meteo.domain.excursion.ExcursionTarget
import it.franco.meteo.domain.excursion.NearestSnowStation
import it.franco.meteo.domain.excursion.RiskItem
import it.franco.meteo.domain.excursion.RoutePin
import it.franco.meteo.domain.excursion.SavedExcursionRoute
import it.franco.meteo.domain.model.ObservedStationReading
import it.franco.meteo.domain.model.RiskLevel
import it.franco.meteo.ui.theme.LocalMeteoPalette
import it.franco.meteo.ui.theme.MeteoTypography
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ExcursionModeSwitch(
    mode: ExcursionMode,
    onModeChange: (ExcursionMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.bgSurfaceLow)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(16.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        listOf(ExcursionMode.PLACE to "Luogo / Cima", ExcursionMode.GPX to "Percorso GPX").forEach { (item, label) ->
            val selected = item == mode
            Box(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 38.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .then(
                        if (selected) {
                            Modifier
                                .background(palette.accent.copy(alpha = 0.20f))
                                .border(1.dp, palette.accent.copy(alpha = 0.55f), RoundedCornerShape(13.dp))
                        } else {
                            Modifier
                        }
                    )
                    .clickable { onModeChange(item) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (selected) palette.textPrimary else palette.textMuted,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                )
            }
        }
    }
}

@Composable
fun SevenDayOutlookStrip(
    outlooks: List<DayOutlookSummary>,
    selectedDateIso: String?,
    onSelectDate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (outlooks.isEmpty()) return
    val palette = LocalMeteoPalette.current
    val active = outlooks.firstOrNull { it.dateIso == selectedDateIso } ?: outlooks.first()
    val overallColor = plannerRiskColor(active.overallLevel, palette.success, palette.warning, palette.danger)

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
            Text(
                text = "Confronto 7 giorni · da Oggi",
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(overallColor.copy(alpha = 0.16f))
                    .border(1.dp, overallColor.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(text = active.overallLevel.labelIt, color = overallColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 2.dp)) {
            items(outlooks, key = { it.dateIso }) { day ->
                val selected = day.dateIso == active.dateIso
                val rc = plannerRiskColor(day.overallLevel, palette.success, palette.warning, palette.danger)
                Column(
                    modifier = Modifier
                        .width(74.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) palette.bgSurfaceHigh else palette.bgSurfaceLow)
                        .border(1.dp, if (selected) palette.accent else palette.borderSubtle, RoundedCornerShape(14.dp))
                        .clickable { onSelectDate(day.dateIso) }
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = day.shortLabel,
                        color = if (selected) palette.accent else palette.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(text = day.subLabel, color = palette.textMuted, fontSize = 10.sp)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(rc))
                        Text(
                            text = "${day.tempMaxC.roundToInt()}°",
                            style = MeteoTypography.tabularCaption.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.textPrimary
                        )
                    }
                    Text(
                        text = if (day.isBestDay) "★ Best" else "${day.maxGustKmh.roundToInt()} km/h",
                        color = if (day.isBestDay) palette.success else palette.textMuted,
                        fontSize = 10.sp,
                        fontWeight = if (day.isBestDay) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }
        if (active.summaryNote.isNotBlank()) {
            Text(text = active.summaryNote, color = palette.textMuted, fontSize = 11.sp)
        }
    }
}

@Composable
fun PresetsAndSavedRoutesBar(
    presets: List<ExcursionTarget>,
    savedRoutes: List<SavedExcursionRoute>,
    activeName: String?,
    onSelectPreset: (ExcursionTarget) -> Unit,
    onSelectSaved: (SavedExcursionRoute) -> Unit,
    onDeleteSaved: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoPalette.current
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 2.dp)
    ) {
        items(savedRoutes, key = { "saved_${it.id}" }) { saved ->
            val sel = saved.name == activeName
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (sel) palette.accent.copy(alpha = 0.22f) else palette.bgSurfaceLow)
                    .border(1.dp, if (sel) palette.accent else palette.borderSubtle, RoundedCornerShape(999.dp))
                    .clickable { onSelectSaved(saved) }
                    .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(text = saved.name, color = if (sel) palette.textPrimary else palette.textMuted, fontSize = 12.sp)
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Elimina percorso salvato",
                    tint = palette.textMuted,
                    modifier = Modifier
                        .size(16.dp)
                        .clickable { onDeleteSaved(saved.id) }
                )
            }
        }
        items(presets, key = { "preset_${it.name}" }) { preset ->
            val sel = preset.name == activeName
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (sel) palette.accent.copy(alpha = 0.22f) else palette.bgSurfaceLow)
                    .border(1.dp, if (sel) palette.accent else palette.borderSubtle, RoundedCornerShape(999.dp))
                    .clickable { onSelectPreset(preset) }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text(
                    text = preset.name,
                    color = if (sel) palette.textPrimary else palette.textMuted,
                    fontSize = 12.sp,
                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RegionalAlertsCard(
    alert: EmiliaRomagnaAlertSummary,
    onInfoClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoPalette.current
    val color = erAlertColor(alert.maxSeverity, palette.success, palette.warning, palette.danger)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(palette.bgSurface)
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            .clickable(onClick = onInfoClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Allerta Meteo ER · Zona ${alert.zoneCode}",
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(text = alert.zoneLabel, color = palette.textMuted, fontSize = 11.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = erAlertLabel(alert.maxSeverity),
                    color = color,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Icon(imageVector = Icons.Rounded.Info, contentDescription = "Info allerta ER", tint = palette.textMuted, modifier = Modifier.size(16.dp))
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            alert.hazards.entries.take(6).forEach { (key, lvl) ->
                val hc = erAlertColor(lvl, palette.success, palette.warning, palette.danger)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.bgSurfaceLow)
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(999.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(hc))
                    Text(text = erHazardLabel(key), color = palette.textPrimary, fontSize = 11.sp)
                }
            }
        }
    }
}

private fun erAlertColor(level: String, low: Color, mod: Color, ext: Color): Color = when (level) {
    "red" -> ext
    "orange" -> Color(0xFFF97316)
    "yellow" -> mod
    else -> low
}

private fun erAlertLabel(level: String): String = when (level) {
    "red" -> "Rossa"
    "orange" -> "Arancione"
    "yellow" -> "Gialla"
    else -> "Verde"
}

private fun erHazardLabel(key: String): String = when (key) {
    "idrogeologica" -> "Idrogeol."
    "idraulica" -> "Piene"
    "temporali" -> "Temporali"
    "vento" -> "Vento"
    "neve" -> "Neve"
    "ghiaccio_pioggia_gela" -> "Ghiaccio"
    else -> "Temp."
}

@Composable
fun MeteomontStationCard(
    station: NearestSnowStation,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoPalette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.bgSurfaceLow)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = "Stazione Meteomont vicina: ${station.name} (${station.elevationM} m · ${String.format(Locale.US, "%.1f", station.distanceKm)} km)",
            color = palette.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "Neve HS ${station.snowDepthCm} · Fresca 24h ${station.freshSnow24hCm} · " +
                "T ${station.tempMinC} / ${station.tempMaxC}",
            style = MeteoTypography.tabularCaption,
            color = palette.textMuted
        )
        if (station.windNote.isNotBlank()) {
            Text(text = station.windNote, color = palette.textMuted, fontSize = 11.sp)
        }
    }
}

@Composable
fun ArpaeLiveStationCard(
    station: ObservedStationReading,
    modifier: Modifier = Modifier
) {
    ObservedStationChip(station = station, modifier = modifier)
}

@Composable
fun ExpertRiskGrid(
    risks: List<RiskItem>,
    onSelectRisk: (RiskItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoPalette.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "Valutazioni esperte", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(text = "Tocca una card per ⓘ dettagli", color = palette.textMuted, fontSize = 11.sp)
        }
        risks.chunked(2).forEach { pair ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { item ->
                    val rColor = plannerRiskColor(item.level, palette.success, palette.warning, palette.danger)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 84.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(palette.bgSurface)
                            .border(1.dp, palette.borderSubtle, RoundedCornerShape(18.dp))
                            .clickable { onSelectRisk(item) }
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = item.title,
                                color = palette.textMuted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(rColor))
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = "Info su ${item.title}",
                                    tint = palette.textMuted,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        Text(
                            text = item.primaryValue,
                            style = MeteoTypography.tabularBody.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = item.detail,
                            color = if (item.level == RiskLevel.LOW) palette.textMuted else rColor,
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (pair.size == 1) {
                    Box(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserPinsSheet(
    routeName: String,
    pins: List<RoutePin>,
    maxDistanceKm: Double,
    onAddPin: (RoutePin) -> Unit,
    onDeletePin: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalMeteoPalette.current
    var name by remember { mutableStateOf("") }
    var distText by remember { mutableStateOf(String.format(Locale.US, "%.1f", maxDistanceKm / 2.0)) }
    var note by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.bgSheet,
        contentColor = palette.textPrimary,
        scrimColor = Color(0x99000000)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(text = "Punti utente (Opzionale)", color = palette.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = "$routeName · Segnalibri o <wpt> GPX senza divisione forzata del percorso.",
                color = palette.textMuted,
                fontSize = 12.sp
            )
            pins.forEachIndexed { idx, pin ->
                if (idx > 0) HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.45f), thickness = 0.5.dp)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = pin.name, color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text(
                            text = "km ${String.format(Locale.US, "%.1f", pin.distanceKm)} · ${pin.note}",
                            style = MeteoTypography.tabularCaption,
                            color = palette.textMuted
                        )
                    }
                    IconButton(onClick = { onDeletePin(pin.id) }) {
                        Icon(imageVector = Icons.Rounded.Close, contentDescription = "Elimina punto", tint = palette.danger, modifier = Modifier.size(18.dp))
                    }
                }
            }
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = { Text("Nome (es. Rifugio, Bivio, Fonte)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = distText,
                    onValueChange = { distText = it },
                    label = { Text("km") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Nota") },
                    singleLine = true,
                    modifier = Modifier.weight(2f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onDismiss) { Text("Chiudi") }
                TextButton(
                    onClick = {
                        if (name.isNotBlank()) {
                            val d = distText.replace(",", ".").toDoubleOrNull()?.coerceIn(0.0, maxDistanceKm) ?: 0.0
                            onAddPin(RoutePin("pin_${System.currentTimeMillis()}", name.trim(), d, note = note.trim().ifBlank { "Segnalibro" }))
                            name = ""
                            note = ""
                        }
                    }
                ) {
                    Text("Aggiungi punto")
                }
            }
        }
    }
}

private fun plannerRiskColor(level: RiskLevel, low: Color, mod: Color, ext: Color): Color = when (level) {
    RiskLevel.LOW -> low
    RiskLevel.MODERATE -> mod
    RiskLevel.HIGH -> Color(0xFFF97316)
    RiskLevel.EXTREME -> ext
}
