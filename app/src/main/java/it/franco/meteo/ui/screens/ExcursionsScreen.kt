package it.franco.meteo.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.DownhillSkiing
import androidx.compose.material.icons.rounded.Hiking
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.PedalBike
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Terrain
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.franco.meteo.domain.excursion.AvalancheBulletin
import it.franco.meteo.domain.excursion.ExcursionActivity
import it.franco.meteo.domain.excursion.ExcursionReport
import it.franco.meteo.domain.excursion.ExcursionTarget
import it.franco.meteo.domain.excursion.ExpertScaleId
import it.franco.meteo.domain.excursion.ExpertScalesCatalog
import it.franco.meteo.domain.excursion.RiskItem
import it.franco.meteo.domain.model.SavedLocation
import it.franco.meteo.ui.components.ExpertScaleInfoSheet
import it.franco.meteo.ui.theme.LocalMeteoPalette
import it.franco.meteo.ui.theme.MeteoTypography
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ExcursionsScreen(
    target: ExcursionTarget?,
    activity: ExcursionActivity,
    report: ExcursionReport?,
    isLoading: Boolean,
    errorMessage: String?,
    searchResults: List<SavedLocation>,
    actions: ExcursionActions,
    modifier: Modifier = Modifier
) {
    val onSelectActivity = actions.onSelectActivity
    val onUpdateElevation = actions.onUpdateElevation
    val onSearchPlaces = actions.onSearchPlaces
    val onSelectPlace = actions.onSelectPlace
    val onImportGpx = actions.onImportGpx
    val onRefresh = actions.onRefresh
    val palette = LocalMeteoPalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    var activeScaleInfo by remember { mutableStateOf<ExpertScaleId?>(null) }
    var showSearchSheet by remember { mutableStateOf(false) }

    val gpxLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { xml ->
                onImportGpx(xml, uri.lastPathSegment?.substringAfterLast("/") ?: "Percorso GPX")
            }
        }
    }

    LaunchedEffect(target?.name, target?.peakElevationM, activity) {
        if (target != null && report == null && !isLoading) {
            onRefresh()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Escursioni",
                    color = palette.textPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Analisi multi-modello e rischi in quota",
                    color = palette.textMuted,
                    fontSize = 12.sp
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { gpxLauncher.launch(arrayOf("application/gpx+xml", "text/xml", "application/octet-stream", "*/*")) }) {
                    Icon(
                        imageVector = Icons.Rounded.UploadFile,
                        contentDescription = "Importa traccia GPX",
                        tint = palette.textPrimary
                    )
                }
                IconButton(onClick = onRefresh) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Aggiorna analisi",
                        tint = palette.textPrimary
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Zone / Route + Elevation selector
            item(key = "target_card") {
                SurfaceCard(title = "Zona o percorso") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.bgTop.copy(alpha = 0.45f))
                            .border(1.dp, palette.borderSubtle, RoundedCornerShape(14.dp))
                            .clickable { showSearchSheet = true }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Cerca cima o rifugio",
                            tint = palette.accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = target?.name ?: "Cerca località, cima o rifugio",
                                color = palette.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            val sub = target?.gpxTrack?.let {
                                "GPX: ${String.format(Locale.US, "%.1f", it.distanceKm)} km · D+ ${it.elevationGainM} m"
                            } ?: target?.region?.ifBlank { "Tocca per cambiare zona o importa .gpx" } ?: ""
                            if (sub.isNotBlank()) {
                                Text(text = sub, color = palette.textMuted, fontSize = 12.sp)
                            }
                        }
                    }

                    if (target != null) {
                        var sliderVal by remember(target.peakElevationM) {
                            mutableFloatStateOf(target.peakElevationM.toFloat())
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Quota target / vetta",
                                    color = palette.textMuted,
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = "${sliderVal.roundToInt()} m s.l.m.",
                                    style = MeteoTypography.tabularBody,
                                    color = palette.accent
                                )
                            }
                            Slider(
                                value = sliderVal,
                                onValueChange = { sliderVal = it },
                                onValueChangeFinished = {
                                    onUpdateElevation((sliderVal / 50f).roundToInt() * 50)
                                },
                                valueRange = 0f..4500f
                            )
                        }
                    }
                }
            }

            // Activity Selector (8 sports)
            item(key = "activity_selector") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp)
                ) {
                    items(ExcursionActivity.entries, key = { it.name }) { item ->
                        val selected = item == activity
                        FilterChip(
                            selected = selected,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectActivity(item)
                            },
                            label = { Text(item.label, fontSize = 13.sp) },
                            leadingIcon = {
                                Icon(
                                    imageVector = activityIcon(item),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                }
            }

            if (isLoading) {
                item(key = "loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = palette.accent, modifier = Modifier.size(28.dp))
                    }
                }
            } else if (errorMessage != null && report == null) {
                item(key = "error") {
                    SurfaceCard(title = "Stato analisi") {
                        Text(text = errorMessage, color = palette.textMuted, fontSize = 14.sp)
                    }
                }
            } else if (report != null) {
                // Overall Verdict
                item(key = "verdict") {
                    val vColor = riskColor(report.overallLevel)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(vColor.copy(alpha = 0.14f))
                            .border(1.dp, vColor.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Rischio complessivo: ${report.overallLevel.labelIt}",
                                color = palette.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            IconButton(
                                onClick = { activeScaleInfo = ExpertScaleId.MULTI_MODEL_CONSENSUS },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = "Info consenso multi-modello",
                                    tint = palette.textPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Text(text = report.overallSummary, color = palette.textPrimary, fontSize = 13.sp)
                        if (report.modelsContributing.isNotEmpty()) {
                            val list = report.modelsContributing.joinToString(", ") { shortModelName(it) }
                            Text(
                                text = "Modelli attivi (${report.modelsContributing.size}): $list",
                                color = palette.textMuted,
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                // Official Avalanche Bulletin Highlight (when available)
                if (report.avalanche.isOfficial) {
                    item(key = "avalanche_official") {
                        AvalancheOfficialCard(
                            bulletin = report.avalanche,
                            onInfoClick = { activeScaleInfo = ExpertScaleId.AVALANCHE_EAWS }
                        )
                    }
                }

                // Expert Risk Cards
                items(report.risks, key = { it.id }) { risk ->
                    RiskMetricCard(
                        item = risk,
                        onInfoClick = { activeScaleInfo = risk.scaleId }
                    )
                }
            }
        }
    }

    activeScaleInfo?.let { scaleId ->
        ExpertScaleInfoSheet(
            doc = ExpertScalesCatalog.get(scaleId),
            onDismiss = { activeScaleInfo = null }
        )
    }

    if (showSearchSheet) {
        PlaceSearchSheet(
            results = searchResults,
            onSearch = onSearchPlaces,
            onSelect = {
                onSelectPlace(it)
                showSearchSheet = false
            },
            onDismiss = { showSearchSheet = false }
        )
    }
}

@Composable
private fun AvalancheOfficialCard(
    bulletin: AvalancheBulletin,
    onInfoClick: () -> Unit
) {
    val palette = LocalMeteoPalette.current
    val lvl = bulletin.dangerLevel ?: 0
    val badgeColor = when (lvl) {
        1 -> palette.success
        2 -> palette.warning
        3 -> androidx.compose.ui.graphics.Color(0xFFF97316)
        4, 5 -> palette.danger
        else -> palette.textMuted
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(palette.bgSurface)
            .border(1.dp, badgeColor.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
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
                    text = "Bollettino ufficiale · ${bulletin.sourceName}",
                    color = palette.textMuted,
                    fontSize = 11.sp
                )
                Text(
                    text = "EAWS Grado $lvl · ${bulletin.dangerLabel}",
                    style = MeteoTypography.cardValue.copy(fontSize = 18.sp),
                    color = badgeColor
                )
            }
            IconButton(onClick = onInfoClick) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = "Info scala EAWS",
                    tint = palette.textMuted
                )
            }
        }
        if (!bulletin.elevationBound.isNullOrBlank()) {
            Text(
                text = "Zona: ${bulletin.regionName} · Fascia: ${bulletin.elevationBound}",
                color = palette.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }
        if (bulletin.problems.isNotEmpty()) {
            Text(
                text = "Problemi valanghivi: ${bulletin.problems.joinToString(" · ")}",
                color = palette.textPrimary,
                fontSize = 12.sp
            )
        }
        Text(text = bulletin.summary, color = palette.textMuted, fontSize = 12.sp, lineHeight = 17.sp)
        if (bulletin.attribution.isNotBlank()) {
            Text(text = bulletin.attribution, color = palette.textMuted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun RiskMetricCard(
    item: RiskItem,
    onInfoClick: () -> Unit
) {
    val palette = LocalMeteoPalette.current
    val color = riskColor(item.level)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(palette.bgSurface)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = item.title, color = palette.textMuted, fontSize = 12.sp)
                Text(
                    text = item.primaryValue,
                    style = MeteoTypography.cardValue.copy(fontSize = 17.sp),
                    color = palette.textPrimary
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(color.copy(alpha = 0.16f))
                    .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = item.level.labelIt,
                    color = color,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            IconButton(
                onClick = onInfoClick,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = "Info su ${item.title}",
                    tint = palette.textMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Text(text = item.detail, color = palette.textPrimary, fontSize = 13.sp)
        if (item.modelNote.isNotBlank()) {
            Text(text = item.modelNote, color = palette.textMuted, fontSize = 11.sp)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaceSearchSheet(
    results: List<SavedLocation>,
    onSearch: (String) -> Unit,
    onSelect: (SavedLocation) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalMeteoPalette.current
    var query by remember { mutableStateOf("") }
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
            Text(
                text = "Cerca cima, rifugio o località",
                color = palette.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    onSearch(it)
                },
                placeholder = { Text("Es. Cortina, Rifugio Lagazuoi, Gran Sasso") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            results.forEachIndexed { idx, loc ->
                if (idx > 0) {
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.45f), thickness = 0.5.dp)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable { onSelect(loc) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = loc.name, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        val sub = listOf(loc.region, loc.country).filter { it.isNotBlank() }.joinToString(", ")
                        Text(text = sub, color = palette.textMuted, fontSize = 12.sp)
                    }
                    loc.elevationM?.let {
                        Text(
                            text = "$it m",
                            style = MeteoTypography.tabularCaption,
                            color = palette.accent
                        )
                    }
                }
            }
            if (query.length >= 2 && results.isEmpty()) {
                Text(
                    text = "Nessun risultato trovato.",
                    color = palette.textMuted,
                    fontSize = 13.sp
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                Text("Chiudi")
            }
        }
    }
}

data class ExcursionActions(
    val onSelectActivity: (ExcursionActivity) -> Unit,
    val onUpdateElevation: (Int) -> Unit,
    val onSearchPlaces: (String) -> Unit,
    val onSelectPlace: (SavedLocation) -> Unit,
    val onImportGpx: (String, String) -> Unit,
    val onRefresh: () -> Unit
)

private fun activityIcon(activity: ExcursionActivity): ImageVector = when (activity) {
    ExcursionActivity.TREKKING -> Icons.Rounded.Hiking
    ExcursionActivity.SKI_TOURING -> Icons.Rounded.Terrain
    ExcursionActivity.PISTE_SKI -> Icons.Rounded.DownhillSkiing
    ExcursionActivity.SNOWSHOEING -> Icons.Rounded.AcUnit
    ExcursionActivity.ALPINISM -> Icons.Rounded.Landscape
    ExcursionActivity.TRAIL_RUNNING -> Icons.AutoMirrored.Rounded.DirectionsRun
    ExcursionActivity.RUNNING -> Icons.AutoMirrored.Rounded.DirectionsRun
    ExcursionActivity.MTB -> Icons.Rounded.PedalBike
}

private fun shortModelName(modelId: String): String = when (modelId) {
    "italia_meteo_arpae_icon_2i" -> "ICON-2I"
    "meteoswiss_icon_ch1" -> "ICON-CH1"
    "icon_d2" -> "ICON-D2"
    "meteofrance_arome_france_hd" -> "AROME"
    "ecmwf_ifs025" -> "ECMWF"
    "gfs_seamless" -> "GFS"
    else -> modelId
}
