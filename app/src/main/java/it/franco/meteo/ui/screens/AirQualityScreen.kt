package it.franco.meteo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.franco.meteo.domain.model.AirQualityData
import it.franco.meteo.ui.theme.LocalMeteoPalette
import it.franco.meteo.ui.theme.MeteoTypography
import java.util.Locale

@Composable
fun AirQualityScreen(
    airQuality: AirQualityData?,
    cityName: String,
    onRetry: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoPalette.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Text(
            text = "Aria & UV · $cityName",
            color = palette.textPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
        )

        if (airQuality == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Dati qualità dell'aria non disponibili",
                        color = palette.textMuted,
                        fontSize = 14.sp
                    )
                    OutlinedButton(onClick = onRetry) {
                        Text("Riprova")
                    }
                }
            }
            return
        }

        val (aqiText, aqiColor) = when {
            airQuality.europeanAqi <= 20 -> "Ottima" to palette.success
            airQuality.europeanAqi <= 40 -> "Buona" to palette.success
            airQuality.europeanAqi <= 60 -> "Moderata" to palette.warning
            airQuality.europeanAqi <= 80 -> "Scarsa" to palette.danger
            else -> "Molto scarsa" to palette.danger
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "aqi_hero") {
                SurfaceCard(title = "Indice Europeo Qualità Aria (EAQI)") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${airQuality.europeanAqi}",
                                style = MeteoTypography.heroTemp.copy(fontSize = 48.sp),
                                color = aqiColor
                            )
                            Text(
                                text = aqiText,
                                color = palette.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Text(
                            text = "UV attuale ${String.format(Locale.US, "%.1f", airQuality.uvIndexCurrent)}",
                            style = MeteoTypography.tabularBody,
                            color = palette.textMuted
                        )
                    }
                }
            }

            item(key = "pollutants_1") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PollutantCard("PM 2.5", airQuality.pm25, Modifier.weight(1f))
                    PollutantCard("PM 10", airQuality.pm10, Modifier.weight(1f))
                }
            }

            item(key = "pollutants_2") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PollutantCard("NO₂", airQuality.no2, Modifier.weight(1f))
                    PollutantCard("Ozono (O₃)", airQuality.ozone, Modifier.weight(1f))
                }
            }

            if (airQuality.hourlyUv.isNotEmpty()) {
                item(key = "uv_chart") {
                    SurfaceCard(title = "Andamento UV 24h") {
                        val maxUv = airQuality.hourlyUv.maxOf { it.uvIndex }.coerceAtLeast(1.0)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(80.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            airQuality.hourlyUv.take(12).forEach { pt ->
                                val ratio = (pt.uvIndex / maxUv).toFloat().coerceIn(0.08f, 1f)
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Bottom
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height((56f * ratio).dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(palette.accent)
                                    )
                                    Text(
                                        text = pt.hourLabel.take(2),
                                        style = MeteoTypography.tabularCaption.copy(fontSize = 10.sp),
                                        color = palette.textMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (airQuality.pollens.isNotEmpty()) {
                item(key = "pollens") {
                    SurfaceCard(title = "Pollini (grani/m³)") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            airQuality.pollens.forEach { pollen ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(pollen.name, color = palette.textPrimary, fontSize = 14.sp)
                                    Text(
                                        text = String.format(Locale.US, "%.1f", pollen.value),
                                        style = MeteoTypography.tabularBody,
                                        color = palette.accent
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PollutantCard(name: String, value: Double, modifier: Modifier = Modifier) {
    val palette = LocalMeteoPalette.current
    SurfaceCard(title = name, modifier = modifier) {
        Text(
            text = "${String.format(Locale.US, "%.1f", value)} µg/m³",
            style = MeteoTypography.cardValue.copy(fontSize = 18.sp),
            color = palette.textPrimary
        )
    }
}
