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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DirectionsBike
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
import it.franco.meteo.domain.excursion.ExcursionMode
import it.franco.meteo.domain.excursion.ExcursionReport
import it.franco.meteo.domain.excursion.ExcursionTarget
import it.franco.meteo.domain.excursion.ExcursionTimeBandForecast
import it.franco.meteo.domain.excursion.ExcursionTomorrowForecast
import it.franco.meteo.domain.excursion.ExpertScaleId
import it.franco.meteo.domain.excursion.ExpertScalesCatalog
import it.franco.meteo.domain.excursion.GpxProfileEngine
import it.franco.meteo.domain.excursion.RoutePin
import it.franco.meteo.domain.excursion.RoutePresetsCatalog
import it.franco.meteo.domain.excursion.RouteStage
import it.franco.meteo.domain.excursion.SavedExcursionRoute
import it.franco.meteo.domain.model.RiskLevel
import it.franco.meteo.domain.model.SavedLocation
import it.franco.meteo.ui.components.ArpaeLiveStationCard
import it.franco.meteo.ui.components.DepartureAndDaylightCard
import it.franco.meteo.ui.components.ExcursionBandDetailSheet
import it.franco.meteo.ui.components.ExcursionModeSwitch
import it.franco.meteo.ui.components.ExpertRiskGrid
import it.franco.meteo.ui.components.ExpertScaleInfoSheet
import it.franco.meteo.ui.components.GlassIconButton
import it.franco.meteo.ui.components.GlassPillChip
import it.franco.meteo.ui.components.GlassTier
import it.franco.meteo.ui.components.GpxElevationScrubberCard
import it.franco.meteo.ui.components.solidGlassSurface
import it.franco.meteo.ui.components.MeteomontStationCard
import it.franco.meteo.ui.components.MultiDayPlannerSheet
import it.franco.meteo.ui.components.MultiDaySummaryCard
import it.franco.meteo.ui.components.PresetsAndSavedRoutesBar
import it.franco.meteo.ui.components.RegionalAlertsCard
import it.franco.meteo.ui.components.SevenDayOutlookStrip
import it.franco.meteo.ui.components.UserPinsSheet
import it.franco.meteo.ui.components.WeatherVectorIcon
import it.franco.meteo.ui.theme.LocalMeteoPalette
import it.franco.meteo.ui.theme.MeteoTypography
import java.util.Locale
import kotlin.math.roundToInt

private data class ActiveScaleModal(
    val scaleId: ExpertScaleId,
    val currentValue: String? = null,
    val currentLevel: RiskLevel? = null
)

data class ExcursionUiState(
    val mode: ExcursionMode,
    val target: ExcursionTarget?,
    val activity: ExcursionActivity,
    val report: ExcursionReport?,
    val isLoading: Boolean,
    val errorMessage: String?,
    val searchResults: List<SavedLocation>,
    val savedRoutes: List<SavedExcursionRoute>,
    val selectedDateIso: String?,
    val departureMinutes: Int,
    val paceMultiplier: Double,
    val customAvgSpeedKmh: Double? = null
)

data class ExcursionActions(
    val onModeChange: (ExcursionMode) -> Unit,
    val onSelectActivity: (ExcursionActivity) -> Unit,
    val onUpdateElevation: (Int) -> Unit,
    val onSearchPlaces: (String) -> Unit,
    val onSelectPlace: (SavedLocation) -> Unit,
    val onSelectPreset: (ExcursionTarget) -> Unit,
    val onSelectSavedRoute: (SavedExcursionRoute) -> Unit,
    val onSaveCurrentRoute: () -> Unit,
    val onDeleteSavedRoute: (Long) -> Unit,
    val onAddPin: (RoutePin) -> Unit,
    val onDeletePin: (String) -> Unit,
    val onSelectDate: (String) -> Unit,
    val onDepartureChange: (Int) -> Unit,
    val onPaceChange: (Double) -> Unit,
    val onCustomAvgSpeedChange: (Double?) -> Unit = {},
    val onUpdateStages: (List<RouteStage>) -> Unit = {},
    val onClearStages: () -> Unit = {},
    val onImportGpx: (String, String) -> Unit,
    val onRefresh: () -> Unit
)

@Composable
fun ExcursionsScreen(
    uiState: ExcursionUiState,
    actions: ExcursionActions,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoPalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val target = uiState.target
    val report = uiState.report

    var activeScaleModal by remember { mutableStateOf<ActiveScaleModal?>(null) }
    var showSearchSheet by remember { mutableStateOf(false) }
    var showPinsSheet by remember { mutableStateOf(false) }
    var showMultiDaySheet by remember { mutableStateOf(false) }
    var selectedBandDetail by remember { mutableStateOf<Pair<String, ExcursionTimeBandForecast>?>(null) }

    val gpxLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        readGpxFromUri(context, uri, actions.onImportGpx)
    }

    LaunchedEffect(target?.name, target?.peakElevationM, uiState.activity) {
        if (target != null && report == null && !uiState.isLoading) {
            actions.onRefresh()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        ExcursionsHeader(
            canSaveRoute = uiState.mode == ExcursionMode.GPX && target?.gpxTrack != null,
            onSaveRoute = actions.onSaveCurrentRoute,
            onImportGpxClick = {
                gpxLauncher.launch(arrayOf("application/gpx+xml", "text/xml", "application/octet-stream", "*/*"))
            },
            onRefresh = actions.onRefresh
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "mode_switch") {
                ExcursionModeSwitch(mode = uiState.mode, onModeChange = actions.onModeChange)
            }

            if (uiState.mode == ExcursionMode.PLACE) {
                item(key = "place_selector") {
                    PlaceTargetCard(
                        target = target,
                        onOpenSearch = { showSearchSheet = true },
                        onUpdateElevation = actions.onUpdateElevation
                    )
                }
            } else {
                item(key = "presets_bar") {
                    PresetsAndSavedRoutesBar(
                        presets = RoutePresetsCatalog.presets,
                        savedRoutes = uiState.savedRoutes,
                        activeName = target?.name,
                        onSelectPreset = actions.onSelectPreset,
                        onSelectSaved = actions.onSelectSavedRoute,
                        onDeleteSaved = actions.onDeleteSavedRoute
                    )
                }
            }

            item(key = "activity_selector") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp)
                ) {
                    items(ExcursionActivity.entries, key = { it.name }) { item ->
                        GlassPillChip(
                            label = item.label,
                            icon = activityIcon(item),
                            selected = item == uiState.activity,
                            onClick = { actions.onSelectActivity(item) }
                        )
                    }
                }
            }

            if (uiState.isLoading) {
                item(key = "loading") {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = palette.accent, modifier = Modifier.size(28.dp))
                    }
                }
            } else if (uiState.errorMessage != null && report == null) {
                item(key = "error") {
                    SurfaceCard(title = "Stato analisi") {
                        Text(text = uiState.errorMessage, color = palette.textMuted, fontSize = 14.sp)
                    }
                }
            } else if (report != null) {
                excursionReportItems(
                    uiState = uiState,
                    report = report,
                    actions = actions,
                    onOpenScale = { modal -> activeScaleModal = modal },
                    onSelectBand = { label, band ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedBandDetail = label to band
                    },
                    onOpenPins = { showPinsSheet = true },
                    onOpenMultiDay = { showMultiDaySheet = true }
                )
            }
        }
    }

    ExcursionsModals(
        uiState = uiState,
        actions = actions,
        modalState = ExcursionModalState(
            activeScaleModal = activeScaleModal,
            selectedBandDetail = selectedBandDetail,
            showPinsSheet = showPinsSheet,
            showSearchSheet = showSearchSheet,
            showMultiDaySheet = showMultiDaySheet
        ),
        onUpdateModal = { next ->
            activeScaleModal = next.activeScaleModal
            selectedBandDetail = next.selectedBandDetail
            showPinsSheet = next.showPinsSheet
            showSearchSheet = next.showSearchSheet
            showMultiDaySheet = next.showMultiDaySheet
        }
    )
}

private data class ExcursionModalState(
    val activeScaleModal: ActiveScaleModal? = null,
    val selectedBandDetail: Pair<String, ExcursionTimeBandForecast>? = null,
    val showPinsSheet: Boolean = false,
    val showSearchSheet: Boolean = false,
    val showMultiDaySheet: Boolean = false
)

private fun LazyListScope.excursionReportItems(
    uiState: ExcursionUiState,
    report: ExcursionReport,
    actions: ExcursionActions,
    onOpenScale: (ActiveScaleModal) -> Unit,
    onSelectBand: (String, ExcursionTimeBandForecast) -> Unit,
    onOpenPins: () -> Unit,
    onOpenMultiDay: () -> Unit
) {
    if (report.dayOutlooks.isNotEmpty()) {
        item(key = "seven_day_strip") {
            SevenDayOutlookStrip(
                outlooks = report.dayOutlooks,
                selectedDateIso = uiState.selectedDateIso ?: report.selectedDateIso,
                onSelectDate = actions.onSelectDate
            )
        }
    }
    item(key = "verdict") {
        OverallVerdictCard(
            report = report,
            onInfoClick = {
                onOpenScale(ActiveScaleModal(ExpertScaleId.MULTI_MODEL_CONSENSUS, report.overallLevel.labelIt, report.overallLevel))
            }
        )
    }
    if (uiState.mode == ExcursionMode.GPX && report.gpxEvaluations.size >= 2) {
        item(key = "gpx_scrubber") {
            GpxElevationScrubberCard(
                routeName = report.target.name,
                distanceKm = report.target.gpxTrack?.distanceKm ?: 0.0,
                gainM = report.target.gpxTrack?.elevationGainM ?: 0,
                evaluations = report.gpxEvaluations,
                criticalPoints = report.gpxCriticalPoints,
                pinsCount = report.target.gpxTrack?.waypoints?.size ?: 0,
                onOpenPins = onOpenPins,
                stageSummaries = report.stageSummaries
            )
        }
        item(key = "multiday_summary") {
            MultiDaySummaryCard(
                stageSummaries = report.stageSummaries,
                totalDistanceKm = report.target.gpxTrack?.distanceKm ?: 0.0,
                onOpenPlanner = onOpenMultiDay
            )
        }
        item(key = "departure_daylight") {
            val autoSpeed = GpxProfileEngine.defaultEffectiveAvgSpeedKmh(
                points = report.target.gpxTrack?.profilePoints.orEmpty(),
                activity = uiState.activity,
                paceMultiplier = uiState.paceMultiplier
            )
            DepartureAndDaylightCard(
                departureMinutes = uiState.departureMinutes,
                paceMultiplier = uiState.paceMultiplier,
                estimatedDurationMin = report.estimatedDurationMin,
                sunsetIso = report.sunsetIso,
                onDepartureChange = actions.onDepartureChange,
                onPaceChange = actions.onPaceChange,
                customAvgSpeedKmh = uiState.customAvgSpeedKmh,
                autoEffectiveSpeedKmh = autoSpeed,
                isMultiDay = report.stageSummaries.isNotEmpty(),
                onCustomAvgSpeedChange = actions.onCustomAvgSpeedChange
            )
        }
    }
    val dayForecast = report.selectedDayForecast ?: report.today ?: report.tomorrow
    if (uiState.mode == ExcursionMode.PLACE && dayForecast != null) {
        item(key = "day_macro_bands") {
            SelectedDayBandsCard(day = dayForecast, peakElevationM = report.target.peakElevationM, onSelectBand = onSelectBand)
        }
    }
    report.regionalAlert?.let { alert ->
        item(key = "regional_alert") {
            RegionalAlertsCard(
                alert = alert,
                onInfoClick = {
                    val value = "Zona ${alert.zoneCode} · ${alert.maxSeverity.uppercase()}"
                    onOpenScale(ActiveScaleModal(ExpertScaleId.EMILIA_ROMAGNA_ALERTS, value, alertSeverityToRisk(alert.maxSeverity)))
                }
            )
        }
    }
    if (report.avalanche.isOfficial) {
        item(key = "avalanche_official") {
            AvalancheOfficialCard(
                bulletin = report.avalanche,
                onInfoClick = {
                    val value = report.avalanche.dangerLevel?.let { "Grado $it · ${report.avalanche.dangerLabel}" }
                        ?: report.avalanche.dangerLabel
                    onOpenScale(ActiveScaleModal(ExpertScaleId.AVALANCHE_EAWS, value, avalancheDangerToRisk(report.avalanche.dangerLevel)))
                }
            )
        }
    }
    report.nearestSnowStation?.let { st -> item(key = "meteomont_station") { MeteomontStationCard(station = st) } }
    report.observedStation?.let { live -> item(key = "arpae_live") { ArpaeLiveStationCard(station = live) } }
    item(key = "expert_risk_grid") {
        ExpertRiskGrid(
            risks = report.risks,
            onSelectRisk = { risk -> onOpenScale(ActiveScaleModal(risk.scaleId, risk.primaryValue, risk.level)) }
        )
    }
}

@Composable
private fun ExcursionsModals(
    uiState: ExcursionUiState,
    actions: ExcursionActions,
    modalState: ExcursionModalState,
    onUpdateModal: (ExcursionModalState) -> Unit
) {
    val target = uiState.target
    val report = uiState.report
    modalState.activeScaleModal?.let { modal ->
        ExpertScaleInfoSheet(
            doc = ExpertScalesCatalog.get(modal.scaleId),
            currentValue = modal.currentValue,
            currentLevel = modal.currentLevel,
            onDismiss = { onUpdateModal(modalState.copy(activeScaleModal = null)) }
        )
    }
    modalState.selectedBandDetail?.let { (dayLabel, band) ->
        ExcursionBandDetailSheet(
            dayLabel = dayLabel,
            peakElevationM = (report?.target ?: target)?.peakElevationM ?: 0,
            band = band,
            onDismiss = { onUpdateModal(modalState.copy(selectedBandDetail = null)) }
        )
    }
    if (modalState.showMultiDaySheet && target?.gpxTrack != null && report != null) {
        MultiDayPlannerSheet(
            gpxTrack = target.gpxTrack,
            activity = uiState.activity,
            dayOutlooks = report.dayOutlooks,
            globalCustomAvgSpeedKmh = uiState.customAvgSpeedKmh,
            paceMultiplier = uiState.paceMultiplier,
            onApplyStages = actions.onUpdateStages,
            onClearStages = actions.onClearStages,
            onDismiss = { onUpdateModal(modalState.copy(showMultiDaySheet = false)) }
        )
    }
    if (modalState.showPinsSheet && target?.gpxTrack != null) {
        UserPinsSheet(
            routeName = target.name,
            pins = target.gpxTrack.waypoints,
            maxDistanceKm = target.gpxTrack.distanceKm,
            onAddPin = actions.onAddPin,
            onDeletePin = actions.onDeletePin,
            onDismiss = { onUpdateModal(modalState.copy(showPinsSheet = false)) }
        )
    }
    if (modalState.showSearchSheet) {
        PlaceSearchSheet(
            results = uiState.searchResults,
            onSearch = actions.onSearchPlaces,
            onSelect = {
                actions.onSelectPlace(it)
                onUpdateModal(modalState.copy(showSearchSheet = false))
            },
            onDismiss = { onUpdateModal(modalState.copy(showSearchSheet = false)) }
        )
    }
}

private fun alertSeverityToRisk(severity: String): RiskLevel = when (severity) {
    "red" -> RiskLevel.EXTREME
    "orange" -> RiskLevel.HIGH
    "yellow" -> RiskLevel.MODERATE
    else -> RiskLevel.LOW
}

private fun avalancheDangerToRisk(dangerLevel: Int?): RiskLevel = when (dangerLevel) {
    1 -> RiskLevel.LOW
    2 -> RiskLevel.MODERATE
    3 -> RiskLevel.HIGH
    4, 5 -> RiskLevel.EXTREME
    else -> RiskLevel.LOW
}

@Composable
private fun PlaceTargetCard(
    target: ExcursionTarget?,
    onOpenSearch: () -> Unit,
    onUpdateElevation: (Int) -> Unit
) {
    val palette = LocalMeteoPalette.current
    SurfaceCard(title = "Luogo o cima (senza GPX)") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.bgTop.copy(alpha = 0.45f))
                .border(1.dp, palette.borderSubtle, RoundedCornerShape(14.dp))
                .clickable(onClick = onOpenSearch)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(imageVector = Icons.Rounded.Search, contentDescription = "Cerca cima", tint = palette.accent, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = target?.name ?: "Cerca località, cima o rifugio", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(text = target?.region?.ifBlank { "Tocca per cambiare luogo" } ?: "", color = palette.textMuted, fontSize = 12.sp)
            }
        }
        if (target != null) {
            var sliderVal by remember(target.peakElevationM) { mutableFloatStateOf(target.peakElevationM.toFloat()) }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(text = "Quota target / vetta", color = palette.textMuted, fontSize = 12.sp)
                    Text(text = "${sliderVal.roundToInt()} m s.l.m.", style = MeteoTypography.tabularBody, color = palette.accent)
                }
                Slider(
                    value = sliderVal,
                    onValueChange = { sliderVal = it },
                    onValueChangeFinished = { onUpdateElevation((sliderVal / 50f).roundToInt() * 50) },
                    valueRange = 0f..4500f
                )
            }
        }
    }
}

@Composable
private fun ExcursionsHeader(
    canSaveRoute: Boolean,
    onSaveRoute: () -> Unit,
    onImportGpxClick: () -> Unit,
    onRefresh: () -> Unit
) {
    val palette = LocalMeteoPalette.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(text = "Escursioni", color = palette.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text(text = "7 giorni, altimetria GPX e fonti ufficiali IT", color = palette.textMuted, fontSize = 12.sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (canSaveRoute) {
                GlassIconButton(
                    icon = Icons.Rounded.BookmarkAdd,
                    contentDescription = "Salva percorso",
                    tint = palette.accent,
                    onClick = onSaveRoute
                )
            }
            GlassIconButton(
                icon = Icons.Rounded.UploadFile,
                contentDescription = "Importa GPX",
                onClick = onImportGpxClick
            )
            GlassIconButton(
                icon = Icons.Rounded.Refresh,
                contentDescription = "Aggiorna",
                onClick = onRefresh
            )
        }
    }
}

@Composable
private fun OverallVerdictCard(
    report: ExcursionReport,
    onInfoClick: () -> Unit
) {
    val palette = LocalMeteoPalette.current
    val vColor = riskColor(report.overallLevel)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .solidGlassSurface(22.dp, palette, tintColor = vColor, elevationTier = GlassTier.TINTED)
            .clickable(onClick = onInfoClick)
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
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Icon(imageVector = Icons.Rounded.Info, contentDescription = "Info consenso", tint = palette.textPrimary, modifier = Modifier.size(18.dp))
        }
        Text(text = report.overallSummary, color = palette.textPrimary, fontSize = 13.sp)
        if (report.modelsContributing.isNotEmpty()) {
            val list = report.modelsContributing.joinToString(", ") { shortModelName(it) }
            val spreadSuffix = report.modelSpread?.tempSpreadC?.let { " · Spread ±${String.format(Locale.US, "%.1f", it)}°" }.orEmpty()
            Text(
                text = "Modelli (${report.modelsContributing.size}): $list$spreadSuffix",
                color = palette.textMuted,
                fontSize = 11.sp
            )
        }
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
        3 -> Color(0xFFF97316)
        4, 5 -> palette.danger
        else -> palette.textMuted
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .solidGlassSurface(22.dp, palette, tintColor = badgeColor, elevationTier = GlassTier.TINTED)
            .clickable(onClick = onInfoClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "${bulletin.sourceName} · ${bulletin.regionName}", color = palette.textMuted, fontSize = 11.sp)
                Text(
                    text = if (lvl > 0) "EAWS Grado $lvl · ${bulletin.dangerLabel}" else bulletin.dangerLabel,
                    style = MeteoTypography.cardValue.copy(fontSize = 17.sp),
                    color = badgeColor
                )
            }
            Icon(imageVector = Icons.Rounded.Info, contentDescription = "Info EAWS", tint = palette.textMuted, modifier = Modifier.size(18.dp))
        }
        val snowNS = listOfNotNull(
            bulletin.snowElevationNorth?.let { "N $it" },
            bulletin.snowElevationSouth?.let { "S $it" }
        ).joinToString(" / ")
        if (!bulletin.elevationBound.isNullOrBlank() || snowNS.isNotBlank()) {
            Text(
                text = listOfNotNull(bulletin.elevationBound?.let { "Fascia: $it" }, snowNS.takeIf { it.isNotBlank() }?.let { "Neve: $it" })
                    .joinToString(" · "),
                color = palette.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
        if (bulletin.problems.isNotEmpty()) {
            Text(text = "Problemi: ${bulletin.problems.joinToString(" · ")}", color = palette.textPrimary, fontSize = 12.sp)
        }
        Text(text = bulletin.summary, color = palette.textMuted, fontSize = 12.sp, lineHeight = 17.sp)
        if (bulletin.attribution.isNotBlank()) {
            Text(text = bulletin.attribution, color = palette.textMuted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun SelectedDayBandsCard(
    day: ExcursionTomorrowForecast,
    peakElevationM: Int,
    onSelectBand: (dayLabel: String, band: ExcursionTimeBandForecast) -> Unit
) {
    val palette = LocalMeteoPalette.current
    val overallColor = riskColor(day.overallLevel)
    Column(
        modifier = Modifier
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
                Text(text = "Previsione a fasce · ${day.dateLabelIt}", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(text = "Quota $peakElevationM m · Tocca per il dettaglio orario", color = palette.textMuted, fontSize = 11.sp)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(overallColor.copy(alpha = 0.16f))
                    .border(1.dp, overallColor.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 9.dp, vertical = 3.dp)
            ) {
                Text(text = day.overallLevel.labelIt, color = overallColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(palette.bgSurfaceLow)
                .border(1.dp, palette.borderSubtle.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
        ) {
            day.bands.forEachIndexed { idx, band ->
                if (idx > 0) HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.45f), thickness = 0.5.dp)
                TimeBandRow(band = band, onClick = { onSelectBand(day.dateLabelIt, band) })
            }
        }
    }
}

@Composable
private fun TimeBandRow(
    band: ExcursionTimeBandForecast,
    onClick: () -> Unit
) {
    val palette = LocalMeteoPalette.current
    val rColor = riskColor(band.riskLevel)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            WeatherVectorIcon(weatherCode = band.weatherCode, isDay = band.slot.isDay, size = 24.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "${band.slot.labelIt} · ${band.slot.rangeLabel}", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "Vento ${band.windMaxKmh.roundToInt()}/${band.gustMaxKmh.roundToInt()} km/h" +
                        (band.freezingLevelM?.let { " · 0°C $it m" } ?: ""),
                    style = MeteoTypography.tabularCaption,
                    color = palette.textMuted
                )
            }
            Text(text = "${band.tempMinC.roundToInt()}° / ${band.tempMaxC.roundToInt()}°", style = MeteoTypography.tabularBody, color = palette.textPrimary)
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(rColor.copy(alpha = 0.16f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(text = band.riskLevel.labelIt, color = rColor, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
            Icon(imageVector = Icons.Rounded.ChevronRight, contentDescription = "Apri fascia", tint = palette.textMuted, modifier = Modifier.size(18.dp))
        }
        if (!band.riskHighlight.isNullOrBlank()) {
            Text(text = band.riskHighlight, color = rColor, fontSize = 11.sp, fontWeight = FontWeight.Medium)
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
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(text = "Cerca cima, rifugio o località", color = palette.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    onSearch(it)
                },
                placeholder = { Text("Es. Corno alle Scale, Cimone, Lagazuoi") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            results.forEachIndexed { idx, loc ->
                if (idx > 0) HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.45f), thickness = 0.5.dp)
                Row(
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).clickable { onSelect(loc) }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = loc.name, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text(text = listOf(loc.region, loc.country).filter { it.isNotBlank() }.joinToString(", "), color = palette.textMuted, fontSize = 12.sp)
                    }
                    loc.elevationM?.let { Text(text = "$it m", style = MeteoTypography.tabularCaption, color = palette.accent) }
                }
            }
            if (query.length >= 2 && results.isEmpty()) {
                Text(text = "Nessun risultato trovato.", color = palette.textMuted, fontSize = 13.sp)
            }
            Spacer(modifier = Modifier.height(4.dp))
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text("Chiudi") }
        }
    }
}

private fun activityIcon(activity: ExcursionActivity): ImageVector = when (activity) {
    ExcursionActivity.TREKKING -> Icons.Rounded.Hiking
    ExcursionActivity.VIA_FERRATA_CLIMBING -> Icons.Rounded.Landscape
    ExcursionActivity.ALPINISM -> Icons.Rounded.Terrain
    ExcursionActivity.SKI_TOURING -> Icons.Rounded.Terrain
    ExcursionActivity.PISTE_SKI -> Icons.Rounded.DownhillSkiing
    ExcursionActivity.SNOWSHOEING -> Icons.Rounded.AcUnit
    ExcursionActivity.TRAIL_RUNNING -> Icons.AutoMirrored.Rounded.DirectionsRun
    ExcursionActivity.ROAD_GRAVEL_CYCLING -> Icons.Rounded.DirectionsBike
    ExcursionActivity.RUNNING -> Icons.AutoMirrored.Rounded.DirectionsRun
    ExcursionActivity.MTB -> Icons.Rounded.PedalBike
}

private fun shortModelName(modelId: String): String = when (modelId) {
    "italia_meteo_arpae_icon_2i" -> "ICON-2I"
    "meteoswiss_icon_ch1" -> "ICON-CH1"
    "icon_d2" -> "ICON-D2"
    "meteofrance_arome_france_hd" -> "AROME"
    "icon_eu" -> "ICON-EU"
    "ecmwf_ifs025" -> "ECMWF"
    "gfs_seamless" -> "GFS"
    else -> modelId
}

private fun readGpxFromUri(
    context: android.content.Context,
    uri: Uri?,
    onImportGpx: (String, String) -> Unit
) {
    if (uri == null) return
    val xml = runCatching {
        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
    }.getOrNull() ?: return
    val name = uri.lastPathSegment?.substringAfterLast("/") ?: "Percorso GPX"
    onImportGpx(xml, name)
}
