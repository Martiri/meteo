package it.franco.meteo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.franco.meteo.domain.excursion.ExcursionTimeBandForecast
import it.franco.meteo.domain.excursion.MountainHourlyConsensus
import it.franco.meteo.domain.model.RiskLevel
import it.franco.meteo.ui.theme.LocalMeteoPalette
import it.franco.meteo.ui.theme.MeteoTypography
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExcursionBandDetailSheet(
    dayLabel: String,
    peakElevationM: Int,
    band: ExcursionTimeBandForecast,
    onDismiss: () -> Unit
) {
    val palette = LocalMeteoPalette.current
    val riskColor = when (band.riskLevel) {
        RiskLevel.LOW -> palette.success
        RiskLevel.MODERATE -> palette.warning
        RiskLevel.HIGH -> Color(0xFFF97316)
        RiskLevel.EXTREME -> palette.danger
    }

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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${band.slot.labelIt} (${band.slot.rangeLabel})",
                        color = palette.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "$dayLabel · Quota $peakElevationM m",
                        color = palette.textMuted,
                        fontSize = 12.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(riskColor.copy(alpha = 0.16f))
                        .border(1.dp, riskColor.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = band.riskLevel.labelIt,
                        color = riskColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (!band.riskHighlight.isNullOrBlank()) {
                Text(
                    text = band.riskHighlight,
                    color = riskColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            // Compact KPI Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BandKpiTile(
                    label = "Temperatura",
                    value = "${band.tempMinC.roundToInt()}° / ${band.tempMaxC.roundToInt()}°",
                    modifier = Modifier.weight(1f)
                )
                BandKpiTile(
                    label = "Percepita min",
                    value = "${band.apparentMinC.roundToInt()}°",
                    modifier = Modifier.weight(1f)
                )
                BandKpiTile(
                    label = "Raffiche max",
                    value = "${band.gustMaxKmh.roundToInt()} km/h",
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BandKpiTile(
                    label = "Vento 80m",
                    value = band.wind80mMaxKmh?.let { "${it.roundToInt()} km/h" } ?: "N/D",
                    modifier = Modifier.weight(1f)
                )
                BandKpiTile(
                    label = "Zero termico",
                    value = band.freezingLevelM?.let { "$it m" } ?: "N/D",
                    modifier = Modifier.weight(1f)
                )
                BandKpiTile(
                    label = "Quota neve",
                    value = band.snowlineM?.let { "$it m" } ?: "N/D",
                    modifier = Modifier.weight(1f)
                )
            }

            if (band.hours.isNotEmpty()) {
                Text(
                    text = "Dettaglio ora per ora",
                    color = palette.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.bgSurfaceLow)
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(14.dp))
                ) {
                    band.hours.forEachIndexed { idx, hour ->
                        if (idx > 0) {
                            HorizontalDivider(
                                color = palette.borderSubtle.copy(alpha = 0.45f),
                                thickness = 0.5.dp
                            )
                        }
                        BandHourRow(hour = hour, isDay = band.slot.isDay)
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                Text("Chiudi")
            }
        }
    }
}

@Composable
private fun BandKpiTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(palette.bgSurfaceLow)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(text = label, color = palette.textMuted, fontSize = 11.sp)
        Text(text = value, style = MeteoTypography.tabularBody, color = palette.textPrimary)
    }
}

@Composable
private fun BandHourRow(
    hour: MountainHourlyConsensus,
    isDay: Boolean
) {
    val palette = LocalMeteoPalette.current
    val hh = hour.timeIso.substringAfter('T', "").take(5).ifBlank { hour.timeIso }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = hh,
            style = MeteoTypography.tabularBody,
            color = palette.textPrimary
        )
        WeatherVectorIcon(
            weatherCode = hour.weatherCode,
            isDay = isDay,
            size = 20.dp
        )
        Column(modifier = Modifier.weight(1f)) {
            val w80 = hour.windSpeed80mKmh?.let { " · 80m ${it.roundToInt()}" } ?: ""
            Text(
                text = "Vento ${hour.windSpeed10mKmh.roundToInt()}/${hour.windGusts10mKmh.roundToInt()} km/h$w80",
                style = MeteoTypography.tabularCaption,
                color = palette.textMuted
            )
            val extras = buildList {
                if (hour.snowfallCm >= 0.1) {
                    add("Neve ${String.format(Locale.US, "%.1f", hour.snowfallCm)} cm")
                } else if (hour.precipMm >= 0.1) {
                    add("${String.format(Locale.US, "%.1f", hour.precipMm)} mm")
                }
                hour.freezingLevelM?.let { add("0°C ${it.roundToInt()} m") }
                hour.capeJkg?.takeIf { it >= 300.0 }?.let { add("CAPE ${it.roundToInt()}") }
                hour.visibilityM?.takeIf { it < 1500.0 }?.let { add("Vis ${it.roundToInt()} m") }
            }
            if (extras.isNotEmpty()) {
                Text(
                    text = extras.joinToString(" · "),
                    style = MeteoTypography.tabularCaption,
                    color = palette.textMuted
                )
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = "${hour.tempC.roundToInt()}°",
                style = MeteoTypography.tabularBody,
                color = palette.textPrimary
            )
            Text(
                text = "p. ${hour.apparentTempC.roundToInt()}°",
                style = MeteoTypography.tabularCaption,
                color = palette.textMuted
            )
        }
    }
}
