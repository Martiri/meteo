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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.franco.meteo.domain.model.AppSettings
import it.franco.meteo.domain.model.DailyForecast
import it.franco.meteo.domain.model.HourlyForecast
import it.franco.meteo.domain.model.TempUnit
import it.franco.meteo.domain.model.WmoCodeMapper
import it.franco.meteo.ui.screens.formatTemp
import it.franco.meteo.ui.screens.formatWind
import it.franco.meteo.ui.theme.LocalMeteoPalette
import it.franco.meteo.ui.theme.MeteoTypography
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayDetailSheet(
    day: DailyForecast,
    dayHours: List<HourlyForecast>,
    settings: AppSettings,
    onDismiss: () -> Unit
) {
    val palette = LocalMeteoPalette.current
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedIdx by remember(day.dateIso) {
        val defaultIdx = dayHours.indexOfFirst {
            it.timeIso.substringAfter("T", "").take(2) == "12"
        }.coerceAtLeast(0)
        mutableIntStateOf(defaultIdx)
    }
    val selectedHour = dayHours.getOrNull(selectedIdx)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = formatFullDate(day.dateIso),
                        color = palette.textPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Max ${formatTemp(day.tempMaxC, settings.tempUnit)} · Min ${formatTemp(day.tempMinC, settings.tempUnit)}" +
                            if (day.precipitationSumMm >= 0.1) " · ${String.format(Locale.US, "%.1f", day.precipitationSumMm)} mm" else "",
                        style = MeteoTypography.tabularCaption,
                        color = palette.textMuted
                    )
                }
                WeatherVectorIcon(weatherCode = day.weatherCode, isDay = true, size = 40.dp)
            }

            if (day.sunriseIso.isNotBlank() || day.sunsetIso.isNotBlank()) {
                val sr = day.sunriseIso.substringAfter("T", "").take(5)
                val ss = day.sunsetIso.substringAfter("T", "").take(5)
                Text(
                    text = "Alba $sr · Tramonto $ss · Prob. max ${day.precipitationProbabilityMax}%",
                    style = MeteoTypography.tabularCaption,
                    color = palette.textMuted
                )
            }

            if (dayHours.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.bgTop.copy(alpha = 0.45f))
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(16.dp))
                        .padding(18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Dettaglio orario non disponibile per questa giornata lontana.",
                        color = palette.textMuted,
                        fontSize = 13.sp
                    )
                }
            } else {
                // Hourly precipitation probability bar chart
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(16.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Probabilità precipitazioni (%)",
                            color = palette.textMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Picco ${dayHours.maxOf { it.precipitationProbability }}%",
                            style = MeteoTypography.tabularCaption,
                            color = palette.accent
                        )
                    }
                    PrecipProbabilityBars(
                        hours = dayHours,
                        selectedIdx = selectedIdx,
                        accentColor = palette.accent,
                        snowColor = Color(0xFFE0F2FE),
                        trackColor = palette.borderSubtle.copy(alpha = 0.5f)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = dayHours.first().timeIso.substringAfter("T", "").take(5),
                            style = MeteoTypography.tabularCaption,
                            color = palette.textMuted
                        )
                        Text(
                            text = dayHours[dayHours.size / 2].timeIso.substringAfter("T", "").take(5),
                            style = MeteoTypography.tabularCaption,
                            color = palette.textMuted
                        )
                        Text(
                            text = dayHours.last().timeIso.substringAfter("T", "").take(5),
                            style = MeteoTypography.tabularCaption,
                            color = palette.textMuted
                        )
                    }
                }

                // Selectable hourly strip
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp)
                ) {
                    itemsIndexed(dayHours, key = { _, h -> h.timeIso }) { index, hour ->
                        val isSelected = index == selectedIdx
                        val label = hour.timeIso.substringAfter("T", "").take(5)
                        val isSnow = WmoCodeMapper.isSnow(hour.weatherCode) || hour.snowfallCm >= 0.1
                        Column(
                            modifier = Modifier
                                .width(64.dp)
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (isSelected) palette.accent.copy(alpha = 0.14f) else Color.Transparent
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (isSelected) palette.accent else palette.borderSubtle,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedIdx = index
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = label,
                                style = MeteoTypography.tabularCaption,
                                color = if (isSelected) palette.accent else palette.textMuted
                            )
                            WeatherVectorIcon(
                                weatherCode = hour.weatherCode,
                                isDay = hour.isDay,
                                size = 22.dp
                            )
                            Text(
                                text = formatTemp(hour.temperatureC, settings.tempUnit),
                                style = MeteoTypography.tabularBody.copy(fontSize = 13.sp),
                                color = palette.textPrimary
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Icon(
                                    imageVector = if (isSnow) Icons.Rounded.AcUnit else Icons.Rounded.WaterDrop,
                                    contentDescription = null,
                                    tint = if (hour.precipitationProbability >= 20) palette.accent else palette.textMuted,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = "${hour.precipitationProbability}%",
                                    style = MeteoTypography.tabularCaption.copy(fontSize = 11.sp),
                                    color = if (hour.precipitationProbability >= 20) palette.accent else palette.textMuted
                                )
                            }
                        }
                    }
                }

                // Selected hour details
                if (selectedHour != null) {
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.5f), thickness = 0.5.dp)
                    SelectedHourSummaryGrid(hour = selectedHour, settings = settings)
                }
            }
        }
    }
}

@Composable
private fun PrecipProbabilityBars(
    hours: List<HourlyForecast>,
    selectedIdx: Int,
    accentColor: Color,
    snowColor: Color,
    trackColor: Color
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
    ) {
        if (hours.isEmpty()) return@Canvas
        val gap = 3.dp.toPx()
        val barWidth = ((size.width - gap * (hours.size - 1)) / hours.size).coerceAtLeast(2f)
        hours.forEachIndexed { idx, hour ->
            val x = idx * (barWidth + gap)
            val frac = (hour.precipitationProbability.coerceIn(0, 100)) / 100f
            val barH = (size.height * frac).coerceAtLeast(if (hour.precipitationProbability > 0) 4f else 2f)
            drawRoundRect(
                color = trackColor,
                topLeft = Offset(x, 0f),
                size = Size(barWidth, size.height),
                cornerRadius = CornerRadius(3f, 3f)
            )
            val isSnow = WmoCodeMapper.isSnow(hour.weatherCode) || hour.snowfallCm >= 0.1
            val color = when {
                idx == selectedIdx -> if (isSnow) snowColor else accentColor
                else -> (if (isSnow) snowColor else accentColor).copy(alpha = 0.55f)
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(x, size.height - barH),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(3f, 3f)
            )
        }
    }
}

@Composable
private fun SelectedHourSummaryGrid(
    hour: HourlyForecast,
    settings: AppSettings
) {
    val palette = LocalMeteoPalette.current
    val timeLabel = hour.timeIso.substringAfter("T", "").take(5)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Ore $timeLabel · ${WmoCodeMapper.descriptionIt(hour.weatherCode)}",
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Prob. ${hour.precipitationProbability}%",
                style = MeteoTypography.tabularBody,
                color = palette.accent
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            MetricMini(
                "Temp / Percepita",
                "${formatTemp(hour.temperatureC, settings.tempUnit)} / ${formatTemp(hour.apparentTemperatureC, settings.tempUnit)}"
            )
            MetricMini(
                "Precip. / Neve",
                "${String.format(Locale.US, "%.1f", hour.precipitationMm)} mm · " +
                    "${String.format(Locale.US, "%.1f", hour.snowfallCm)} cm"
            )
            MetricMini("Vento", "${formatWind(hour.windSpeedKmh, settings.windUnit)} ${windDirectionLabel(hour.windDirectionDeg)}")
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            MetricMini("Raffiche", formatWind(hour.windGustsKmh, settings.windUnit))
            MetricMini("Umidità", "${hour.humidityPercent}%")
            MetricMini("UV / Pressione", "${String.format(Locale.US, "%.1f", hour.uvIndex)} · ${hour.pressureHpa.roundToInt()} hPa")
        }
    }
}

@Composable
private fun MetricMini(label: String, value: String) {
    val palette = LocalMeteoPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = label, color = palette.textMuted, fontSize = 11.sp)
        Text(text = value, style = MeteoTypography.tabularCaption.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium), color = palette.textPrimary)
    }
}

private fun formatFullDate(dateIso: String): String {
    return try {
        val date = LocalDate.parse(dateIso)
        date.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ITALIAN))
            .replaceFirstChar { it.uppercase() }
    } catch (_: Exception) {
        dateIso
    }
}
