package it.franco.meteo.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.franco.meteo.domain.model.AlertSeverity
import it.franco.meteo.domain.model.AppSettings
import it.franco.meteo.domain.model.DailyForecast
import it.franco.meteo.domain.model.HourlyForecast
import it.franco.meteo.domain.model.PressureTrend
import it.franco.meteo.domain.model.TempUnit
import it.franco.meteo.domain.model.WeatherAlert
import it.franco.meteo.domain.model.WeatherBundle
import it.franco.meteo.domain.model.WindUnit
import it.franco.meteo.domain.model.WmoCodeMapper
import it.franco.meteo.ui.components.DailyTempRangeBar
import it.franco.meteo.ui.components.DayDetailSheet
import it.franco.meteo.ui.components.GlassIconButton
import it.franco.meteo.ui.components.GlassTier
import it.franco.meteo.ui.components.HomeConsensusBadge
import it.franco.meteo.ui.components.HourlyTemperatureSparkline
import it.franco.meteo.ui.components.ObservedStationChip
import it.franco.meteo.ui.components.UvScaleBar
import it.franco.meteo.ui.components.WeatherSkeletonLoader
import it.franco.meteo.ui.components.WeatherVectorIcon
import it.franco.meteo.ui.components.WindCompass
import it.franco.meteo.ui.components.solidGlassSurface
import it.franco.meteo.ui.components.windDirectionLabel
import it.franco.meteo.ui.theme.LocalMeteoPalette
import it.franco.meteo.ui.theme.MeteoTypography
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    bundle: WeatherBundle?,
    settings: AppSettings,
    isLoading: Boolean,
    errorMessage: String?,
    onOpenLocations: () -> Unit,
    onOpenSettings: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoPalette.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        // Top Bar
        HomeTopBar(
            locationName = bundle?.location?.name ?: "Meteo",
            isCurrentGps = bundle?.location?.isCurrentGps == true,
            onOpenLocations = onOpenLocations,
            onRefresh = onRefresh,
            onOpenSettings = onOpenSettings
        )

        if (isLoading && bundle == null) {
            WeatherSkeletonLoader()
            return
        }

        if (bundle == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = errorMessage ?: "Nessun dato disponibile. Tocca aggiorna.",
                    color = palette.textMuted,
                    fontSize = 15.sp
                )
            }
            return
        }

        val today = bundle.daily.firstOrNull()
        val startHourIdx = bundle.hourly
            .indexOfFirst { it.epochMs >= bundle.current.updatedAtEpochMs - 3_600_000L }
            .coerceAtLeast(0)
        val upcomingHours = bundle.hourly.drop(startHourIdx).take(36)
        val haptic = LocalHapticFeedback.current
        var selectedHourIso by remember(bundle.location.id) { mutableStateOf<String?>(null) }
        var selectedDay by remember(bundle.location.id) { mutableStateOf<DailyForecast?>(null) }
        val selectedHour = upcomingHours.firstOrNull { it.timeIso == selectedHourIso }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (bundle.alerts.isNotEmpty()) {
                item(key = "alerts") {
                    AlertBanner(alerts = bundle.alerts)
                }
            }

            // Hero Weather
            item(key = "hero") {
                HomeHeroSection(bundle = bundle, today = today, settings = settings)
            }

            // 36h Hourly Strip (interactive + sparkline)
            item(key = "hourly") {
                SurfaceCard(title = "Previsione oraria · tocca un orario per i dettagli") {
                    HourlyTemperatureSparkline(hours = upcomingHours)
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp)
                    ) {
                        itemsIndexed(upcomingHours, key = { _, hour -> hour.timeIso }) { index, hour ->
                            HourlyItem(
                                hour = hour,
                                tempUnit = settings.tempUnit,
                                isNow = index == 0,
                                isSelected = hour.timeIso == selectedHourIso,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedHourIso = if (selectedHourIso == hour.timeIso) null else hour.timeIso
                                }
                            )
                        }
                    }
                    AnimatedVisibility(visible = selectedHour != null) {
                        selectedHour?.let { hour ->
                            HourDetailPanel(
                                hour = hour,
                                settings = settings,
                                onClose = { selectedHourIso = null }
                            )
                        }
                    }
                }
            }

            // Minimalist Daily Forecast (clickable with range bar)
            item(key = "daily") {
                val weekMin = bundle.daily.minOfOrNull { it.tempMinC } ?: 0.0
                val weekMax = bundle.daily.maxOfOrNull { it.tempMaxC } ?: 15.0
                SurfaceCard(title = "Prossimi giorni · range termico") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        bundle.daily.forEachIndexed { index, day ->
                            if (index > 0) {
                                HorizontalDivider(
                                    color = palette.borderSubtle.copy(alpha = 0.45f),
                                    thickness = 0.5.dp
                                )
                            }
                            DailyRow(
                                day = day,
                                tempUnit = settings.tempUnit,
                                weekMinC = weekMin,
                                weekMaxC = weekMax,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedDay = day
                                }
                            )
                        }
                    }
                }
            }

            item(key = "details_grid") {
                HomeDetailsGrid(bundle = bundle, settings = settings)
            }
        }

        selectedDay?.let { day ->
            DayDetailSheet(
                day = day,
                dayHours = bundle.hourly.filter { it.timeIso.startsWith(day.dateIso) },
                settings = settings,
                onDismiss = { selectedDay = null }
            )
        }
    }
}

@Composable
private fun HomeHeroSection(
    bundle: WeatherBundle,
    today: DailyForecast?,
    settings: AppSettings
) {
    val palette = LocalMeteoPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .solidGlassSurface(26.dp, palette, elevationTier = GlassTier.HERO)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatTemp(bundle.current.temperatureC, settings.tempUnit),
                style = MeteoTypography.heroTemp,
                color = palette.textPrimary
            )
            WeatherVectorIcon(
                weatherCode = bundle.current.weatherCode,
                isDay = bundle.current.isDay,
                size = 64.dp
            )
        }
        Text(
            text = WmoCodeMapper.formatHeroSubtitle(
                weatherCode = bundle.current.weatherCode,
                precipProb = bundle.current.precipitationProbability,
                precipMm = bundle.current.precipitationMm,
                snowfallCm = bundle.current.snowfallCm,
                temperatureC = bundle.current.temperatureC
            ),
            color = palette.textPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium
        )
        val minMaxText = if (today != null) {
            "Max ${formatTemp(today.tempMaxC, settings.tempUnit)} · Min ${formatTemp(today.tempMinC, settings.tempUnit)} · "
        } else {
            ""
        }
        Text(
            text = "${minMaxText}Percepita ${formatTemp(bundle.current.apparentTemperatureC, settings.tempUnit)}",
            style = MeteoTypography.tabularBody,
            color = palette.textMuted
        )
        HomeConsensusBadge(
            activeModelCount = bundle.current.activeModelCount,
            tempSpreadC = bundle.current.tempSpreadC,
            modifier = Modifier.padding(top = 4.dp)
        )
        bundle.observedStation?.let { station ->
            ObservedStationChip(
                station = station,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
private fun HomeDetailsGrid(
    bundle: WeatherBundle,
    settings: AppSettings
) {
    val palette = LocalMeteoPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SurfaceCard(
                title = "Vento (10m / 80m)",
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = formatWind(bundle.current.windSpeedKmh, settings.windUnit),
                            style = MeteoTypography.cardValue,
                            color = palette.textPrimary
                        )
                        val w80Text = bundle.current.windSpeed80mKmh
                            ?.let { " · 80m: ${formatWind(it, settings.windUnit)}" }.orEmpty()
                        Text(
                            text = "${windDirectionLabel(bundle.current.windDirectionDeg)} · " +
                                "Raff. ${formatWind(bundle.current.windGustsKmh, settings.windUnit)}$w80Text",
                            style = MeteoTypography.tabularCaption,
                            color = palette.textMuted
                        )
                    }
                    WindCompass(directionDeg = bundle.current.windDirectionDeg, size = 44.dp)
                }
            }

            SurfaceCard(
                title = "Indice UV",
                modifier = Modifier.weight(1f)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = String.format(Locale.US, "%.1f", bundle.current.uvIndex),
                        style = MeteoTypography.cardValue,
                        color = palette.textPrimary
                    )
                    UvScaleBar(uvIndex = bundle.current.uvIndex)
                    Text(
                        text = uvLabel(bundle.current.uvIndex),
                        style = MeteoTypography.tabularCaption,
                        color = palette.textMuted
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SurfaceCard(
                title = "Umidità · Nubi",
                modifier = Modifier.weight(1f)
            ) {
                Column {
                    Text(
                        text = "${bundle.current.humidityPercent}% · ${bundle.current.cloudCoverPercent}%",
                        style = MeteoTypography.cardValue.copy(fontSize = 20.sp),
                        color = palette.textPrimary
                    )
                    Text(
                        text = "Rugiada ${formatTemp(bundle.current.dewPointC, settings.tempUnit)}",
                        style = MeteoTypography.tabularCaption,
                        color = palette.textMuted
                    )
                }
            }

            SurfaceCard(
                title = "Pressione",
                modifier = Modifier.weight(1f)
            ) {
                val trendText = when (bundle.current.pressureTrend) {
                    PressureTrend.RISING -> "↗ In aumento"
                    PressureTrend.FALLING -> "↘ In calo"
                    PressureTrend.STEADY -> "→ Stabile"
                }
                Column {
                    Text(
                        text = "${bundle.current.pressureHpa.roundToInt()} hPa",
                        style = MeteoTypography.cardValue,
                        color = palette.textPrimary
                    )
                    Text(
                        text = trendText,
                        style = MeteoTypography.tabularCaption,
                        color = palette.textMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeTopBar(
    locationName: String,
    isCurrentGps: Boolean,
    onOpenLocations: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val palette = LocalMeteoPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .solidGlassSurface(999.dp, palette, elevationTier = GlassTier.STANDARD)
                .clickable(onClick = onOpenLocations)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isCurrentGps) {
                Icon(
                    imageVector = Icons.Rounded.MyLocation,
                    contentDescription = "GPS",
                    tint = palette.accent,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = locationName,
                color = palette.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Cambia città",
                tint = palette.textMuted,
                modifier = Modifier.size(20.dp)
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassIconButton(
                icon = Icons.Rounded.Refresh,
                contentDescription = "Aggiorna",
                onClick = onRefresh
            )
            GlassIconButton(
                icon = Icons.Rounded.Settings,
                contentDescription = "Impostazioni",
                onClick = onOpenSettings
            )
        }
    }
}

@Composable
private fun AlertBanner(alerts: List<WeatherAlert>) {
    val palette = LocalMeteoPalette.current
    var expanded by remember { mutableStateOf(false) }
    val topAlert = alerts.first()
    val badgeColor = when (topAlert.severity) {
        AlertSeverity.RED -> palette.danger
        AlertSeverity.ORANGE -> palette.warning
        else -> palette.warning
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(badgeColor.copy(alpha = 0.14f))
            .border(1.dp, badgeColor.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            .clickable { expanded = !expanded }
            .padding(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = "Allerta",
                tint = badgeColor,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = topAlert.title,
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                if (topAlert.areaDesc.isNotBlank()) {
                    Text(
                        text = topAlert.areaDesc,
                        color = palette.textMuted,
                        fontSize = 12.sp
                    )
                }
                if (topAlert.description.isNotBlank()) {
                    Text(
                        text = topAlert.description,
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HourlyItem(
    hour: HourlyForecast,
    tempUnit: TempUnit,
    isNow: Boolean = false,
    isSelected: Boolean = false,
    onClick: () -> Unit = {}
) {
    val palette = LocalMeteoPalette.current
    val timeLabel = when {
        isNow -> "Ora"
        hour.timeIso.length >= 16 -> hour.timeIso.substring(11, 16)
        else -> hour.timeIso
    }
    val cardModifier = Modifier
        .width(74.dp)
        .defaultMinSize(minHeight = 48.dp)
        .clip(RoundedCornerShape(16.dp))
        .then(
            when {
                isSelected -> Modifier
                    .background(palette.accent.copy(alpha = 0.16f))
                    .border(1.5.dp, palette.accent, RoundedCornerShape(16.dp))
                isNow -> Modifier
                    .background(palette.accent.copy(alpha = 0.08f))
                    .border(1.dp, palette.accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                else -> Modifier
            }
        )
        .clickable(onClick = onClick)
        .padding(vertical = 12.dp, horizontal = 8.dp)

    Column(
        modifier = cardModifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = timeLabel,
            style = MeteoTypography.tabularCaption.copy(
                fontSize = 13.sp,
                fontWeight = if (isNow) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (isNow) palette.accent else palette.textMuted
        )
        WeatherVectorIcon(
            weatherCode = hour.weatherCode,
            isDay = hour.isDay,
            size = 34.dp
        )
        Text(
            text = formatTemp(hour.temperatureC, tempUnit),
            style = MeteoTypography.tabularBody.copy(
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = palette.textPrimary
        )
        if (hour.precipitationProbability >= 15) {
            val precipColor = if (hour.precipitationProbability > 35) palette.accent else palette.textMuted
            val isSnow = WmoCodeMapper.isSnow(hour.weatherCode) || hour.snowfallCm >= 0.1
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = if (isSnow) Icons.Rounded.AcUnit else Icons.Rounded.WaterDrop,
                    contentDescription = null,
                    tint = precipColor,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = "${hour.precipitationProbability}%",
                    style = MeteoTypography.tabularCaption.copy(fontSize = 12.sp),
                    color = precipColor
                )
            }
        } else {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun HourDetailPanel(
    hour: HourlyForecast,
    settings: AppSettings,
    onClose: () -> Unit
) {
    val palette = LocalMeteoPalette.current
    val timeLabel = hour.timeIso.substringAfter("T", "").take(5)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(palette.bgTop.copy(alpha = 0.45f))
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Ore $timeLabel · ${WmoCodeMapper.descriptionIt(hour.weatherCode)}",
                color = palette.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Chiudi dettaglio ora",
                    tint = palette.textMuted,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            DetailStat("Probabilità", "${hour.precipitationProbability}%")
            DetailStat(
                "Pioggia / Neve",
                "${String.format(Locale.US, "%.1f", hour.precipitationMm)} mm · " +
                    "${String.format(Locale.US, "%.1f", hour.snowfallCm)} cm"
            )
            DetailStat("Percepita", formatTemp(hour.apparentTemperatureC, settings.tempUnit))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            DetailStat("Vento", "${formatWind(hour.windSpeedKmh, settings.windUnit)} ${windDirectionLabel(hour.windDirectionDeg)}")
            DetailStat("Raffiche", formatWind(hour.windGustsKmh, settings.windUnit))
            DetailStat("Umidità / UV", "${hour.humidityPercent}% · ${String.format(Locale.US, "%.1f", hour.uvIndex)}")
        }
    }
}

@Composable
private fun DetailStat(label: String, value: String) {
    val palette = LocalMeteoPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = label, color = palette.textMuted, fontSize = 11.sp)
        Text(
            text = value,
            style = MeteoTypography.tabularCaption.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
            color = palette.textPrimary
        )
    }
}

@Composable
private fun DailyRow(
    day: DailyForecast,
    tempUnit: TempUnit,
    weekMinC: Double,
    weekMaxC: Double,
    onClick: () -> Unit = {}
) {
    val palette = LocalMeteoPalette.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = formatDayName(day.dateIso),
            color = palette.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.width(62.dp)
        )
        if (day.precipitationProbabilityMax >= 15) {
            Text(
                text = "${day.precipitationProbabilityMax}%",
                style = MeteoTypography.tabularCaption.copy(fontSize = 12.sp),
                color = if (day.precipitationProbabilityMax > 35) palette.accent else palette.textMuted,
                modifier = Modifier.width(34.dp)
            )
        } else {
            Spacer(modifier = Modifier.width(34.dp))
        }
        WeatherVectorIcon(weatherCode = day.weatherCode, isDay = true, size = 20.dp)
        Text(
            text = formatTemp(day.tempMinC, tempUnit),
            style = MeteoTypography.tabularCaption.copy(fontSize = 13.sp),
            color = palette.textMuted,
            modifier = Modifier.width(28.dp)
        )
        DailyTempRangeBar(
            dayMinC = day.tempMinC,
            dayMaxC = day.tempMaxC,
            weekMinC = weekMinC,
            weekMaxC = weekMaxC,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = formatTemp(day.tempMaxC, tempUnit),
            style = MeteoTypography.tabularBody.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
            color = palette.textPrimary,
            modifier = Modifier.width(28.dp)
        )
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = "Apri dettaglio giorno",
            tint = palette.textMuted,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
fun SurfaceCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val palette = LocalMeteoPalette.current
    Column(
        modifier = modifier
            .solidGlassSurface(22.dp, palette, elevationTier = GlassTier.STANDARD)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = title,
            color = palette.textMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
        content()
    }
}

fun formatTemp(celsius: Double, unit: TempUnit): String {
    val value = if (unit == TempUnit.CELSIUS) celsius else (celsius * 9.0 / 5.0) + 32.0
    return "${value.roundToInt()}°"
}

fun formatWind(kmh: Double, unit: WindUnit): String = when (unit) {
    WindUnit.KMH -> "${kmh.roundToInt()} km/h"
    WindUnit.KNOTS -> "${(kmh * 0.539957).roundToInt()} nodi"
    WindUnit.MS -> "${String.format(Locale.US, "%.1f", kmh / 3.6)} m/s"
}

private fun uvLabel(uv: Double): String = when {
    uv < 3.0 -> "Basso"
    uv < 6.0 -> "Moderato"
    uv < 8.0 -> "Alto"
    uv < 11.0 -> "Molto alto"
    else -> "Estremo"
}

private fun formatDayName(dateIso: String): String {
    return try {
        val date = LocalDate.parse(dateIso)
        val today = LocalDate.now()
        when (date) {
            today -> "Oggi"
            today.plusDays(1) -> "Domani"
            else -> date.format(DateTimeFormatter.ofPattern("EEE", Locale.ITALIAN))
                .replaceFirstChar { it.uppercase() }
        }
    } catch (_: Exception) {
        dateIso
    }
}
