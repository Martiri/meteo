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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WaterDrop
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
import it.franco.meteo.ui.components.WeatherSkeletonLoader
import it.franco.meteo.ui.components.WeatherVectorIcon
import it.franco.meteo.ui.components.WindCompass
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onOpenLocations)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (bundle?.location?.isCurrentGps == true) {
                    Icon(
                        imageVector = Icons.Rounded.MyLocation,
                        contentDescription = "GPS",
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = bundle?.location?.name ?: "Meteo",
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

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onRefresh) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Aggiorna",
                        tint = palette.textPrimary
                    )
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Impostazioni",
                        tint = palette.textPrimary
                    )
                }
            }
        }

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
        val weekMin = bundle.daily.minOfOrNull { it.tempMinC } ?: 0.0
        val weekMax = bundle.daily.maxOfOrNull { it.tempMaxC } ?: 30.0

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
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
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
                        text = "${WmoCodeMapper.descriptionIt(bundle.current.weatherCode)} · Pioggia ${bundle.current.precipitationProbability}%",
                        color = palette.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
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
                }
            }

            // 48h Hourly Strip
            item(key = "hourly") {
                SurfaceCard(title = "Previsione oraria") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp)
                    ) {
                        items(bundle.hourly.take(48), key = { it.timeIso }) { hour ->
                            HourlyItem(hour = hour, tempUnit = settings.tempUnit)
                        }
                    }
                }
            }

            // 10-Day Forecast
            item(key = "daily") {
                SurfaceCard(title = "Prossimi giorni") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        bundle.daily.forEach { day ->
                            DailyRow(
                                day = day,
                                weekMin = weekMin,
                                weekMax = weekMax,
                                tempUnit = settings.tempUnit
                            )
                        }
                    }
                }
            }

            // Detail Grid (Wind, UV, Humidity, Pressure)
            item(key = "details_1") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SurfaceCard(
                        title = "Vento",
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
                                Text(
                                    text = "${windDirectionLabel(bundle.current.windDirectionDeg)} · " +
                                        "Raffiche ${formatWind(bundle.current.windGustsKmh, settings.windUnit)}",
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
                        Column {
                            Text(
                                text = String.format(Locale.US, "%.1f", bundle.current.uvIndex),
                                style = MeteoTypography.cardValue,
                                color = palette.textPrimary
                            )
                            Text(
                                text = uvLabel(bundle.current.uvIndex),
                                style = MeteoTypography.tabularCaption,
                                color = palette.textMuted
                            )
                        }
                    }
                }
            }

            item(key = "details_2") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SurfaceCard(
                        title = "Umidità",
                        modifier = Modifier.weight(1f)
                    ) {
                        Column {
                            Text(
                                text = "${bundle.current.humidityPercent}%",
                                style = MeteoTypography.cardValue,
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
                            PressureTrend.RISING -> "In aumento"
                            PressureTrend.FALLING -> "In calo"
                            PressureTrend.STEADY -> "Stabile"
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
private fun HourlyItem(hour: HourlyForecast, tempUnit: TempUnit) {
    val palette = LocalMeteoPalette.current
    val timeLabel = if (hour.timeIso.length >= 16) hour.timeIso.substring(11, 16) else hour.timeIso

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = timeLabel,
            style = MeteoTypography.tabularCaption,
            color = palette.textMuted
        )
        WeatherVectorIcon(
            weatherCode = hour.weatherCode,
            isDay = hour.isDay,
            size = 24.dp
        )
        Text(
            text = formatTemp(hour.temperatureC, tempUnit),
            style = MeteoTypography.tabularBody,
            color = palette.textPrimary
        )
        val precipColor = if (hour.precipitationProbability <= 25) palette.textMuted else palette.accent
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.WaterDrop,
                contentDescription = null,
                tint = precipColor,
                modifier = Modifier.size(11.dp)
            )
            Text(
                text = "${hour.precipitationProbability}%",
                style = MeteoTypography.tabularCaption,
                color = precipColor
            )
        }
    }
}

@Composable
private fun DailyRow(
    day: DailyForecast,
    weekMin: Double,
    weekMax: Double,
    tempUnit: TempUnit
) {
    val palette = LocalMeteoPalette.current
    val span = (weekMax - weekMin).coerceAtLeast(1.0)
    val startFraction = ((day.tempMinC - weekMin) / span).toFloat().coerceIn(0f, 0.9f)
    val widthFraction = ((day.tempMaxC - day.tempMinC) / span).toFloat().coerceIn(0.08f, 1f - startFraction)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = formatDayName(day.dateIso),
            color = palette.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.width(64.dp)
        )
        WeatherVectorIcon(weatherCode = day.weatherCode, isDay = true, size = 22.dp)
        Text(
            text = "${day.precipitationProbabilityMax}%",
            style = MeteoTypography.tabularCaption,
            color = if (day.precipitationProbabilityMax <= 25) palette.textMuted else palette.accent,
            modifier = Modifier.width(36.dp)
        )
        Text(
            text = formatTemp(day.tempMinC, tempUnit),
            style = MeteoTypography.tabularCaption,
            color = palette.textMuted,
            modifier = Modifier.width(32.dp)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(palette.borderSubtle)
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                if (startFraction > 0f) {
                    Spacer(modifier = Modifier.weight(startFraction))
                }
                Box(
                    modifier = Modifier
                        .weight(widthFraction)
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.accent)
                )
                val endFraction = (1f - startFraction - widthFraction).coerceAtLeast(0f)
                if (endFraction > 0f) {
                    Spacer(modifier = Modifier.weight(endFraction))
                }
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = formatTemp(day.tempMaxC, tempUnit),
            style = MeteoTypography.tabularBody,
            color = palette.textPrimary,
            modifier = Modifier.width(34.dp)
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
            .clip(RoundedCornerShape(20.dp))
            .background(palette.bgSurface)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(20.dp))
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
