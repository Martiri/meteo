package it.franco.meteo.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.franco.meteo.domain.excursion.ExpertScaleId
import it.franco.meteo.domain.excursion.ExpertScalesCatalog
import it.franco.meteo.domain.model.AppSettings
import it.franco.meteo.domain.model.HourlyForecast
import it.franco.meteo.domain.model.RiskLevel
import it.franco.meteo.domain.model.WeatherBundle
import it.franco.meteo.domain.model.WindAlertSummary
import it.franco.meteo.domain.model.WindScales
import it.franco.meteo.ui.components.ExpertScaleInfoSheet
import it.franco.meteo.ui.components.WindCompassLarge
import it.franco.meteo.ui.components.windDirectionLabel
import it.franco.meteo.ui.theme.LocalMeteoPalette
import it.franco.meteo.ui.theme.MeteoTypography
import kotlin.math.max

@Composable
fun WindDashboardScreen(
    bundle: WeatherBundle?,
    settings: AppSettings,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoPalette.current
    val haptic = LocalHapticFeedback.current
    var showWindInfo by remember { mutableStateOf(false) }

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
                    text = "Vento",
                    color = palette.textPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = bundle?.location?.name ?: "Seleziona una località",
                    color = palette.textMuted,
                    fontSize = 13.sp
                )
            }
            IconButton(
                onClick = { showWindInfo = true },
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(palette.bgSurfaceHigh)
                    .border(1.dp, palette.borderSubtle, CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = "Info scala Beaufort e vento",
                    tint = palette.textPrimary,
                    modifier = Modifier.size(19.dp)
                )
            }
        }

        if (bundle == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Nessun dato vento disponibile.",
                    color = palette.textMuted,
                    fontSize = 15.sp
                )
            }
            return
        }

        val startIdx = bundle.hourly
            .indexOfFirst { it.epochMs >= bundle.current.updatedAtEpochMs - 3_600_000L }
            .coerceAtLeast(0)
        val hours48 = bundle.hourly.drop(startIdx).take(48)
        val windAlerts = remember(bundle.alerts, hours48) {
            WindScales.collectWindAlerts(bundle.alerts, hours48)
        }
        val currentBeaufort = WindScales.beaufortForKmh(bundle.current.windSpeedKmh)
        var selectedIdx by remember(bundle.location.id) { mutableIntStateOf(0) }
        val selectedHour = hours48.getOrNull(selectedIdx)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (windAlerts.isNotEmpty()) {
                item(key = "wind_alerts") {
                    WindAlertsBanner(alerts = windAlerts)
                }
            }

            // Hero Compass Card
            item(key = "hero_compass") {
                SurfaceCard(title = "Bussola direzione e intensità") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        WindCompassLarge(
                            directionDeg = bundle.current.windDirectionDeg,
                            speedText = formatWind(bundle.current.windSpeedKmh, settings.windUnit),
                            gustsText = formatWind(bundle.current.windGustsKmh, settings.windUnit)
                        )
                        Text(
                            text = "Provenienza ${windDirectionLabel(bundle.current.windDirectionDeg)} · ${bundle.current.windDirectionDeg}°",
                            style = MeteoTypography.tabularBody,
                            color = palette.textPrimary
                        )
                        val bColor = riskColor(currentBeaufort.severity)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(bColor.copy(alpha = 0.14f))
                                .border(1.dp, bColor.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                                .clickable { showWindInfo = true }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Air,
                                contentDescription = null,
                                tint = bColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Beaufort ${currentBeaufort.force} · ${currentBeaufort.labelIt}",
                                style = MeteoTypography.tabularCaption.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                                color = palette.textPrimary
                            )
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = "Apri dettagli Beaufort",
                                tint = palette.textMuted,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = currentBeaufort.effectsIt,
                            color = palette.textMuted,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            // 10m vs 80m Comparison
            item(key = "altitude_comparison") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SurfaceCard(
                        title = "Vento al suolo (10m)",
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                    }

                    SurfaceCard(
                        title = "Quota esposta (80m)",
                        modifier = Modifier.weight(1f)
                    ) {
                        val speed80 = bundle.current.windSpeed80mKmh
                        val dir80 = bundle.current.windDirection80mDeg
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (speed80 != null) formatWind(speed80, settings.windUnit) else "N/D",
                                style = MeteoTypography.cardValue,
                                color = palette.textPrimary
                            )
                            Text(
                                text = if (dir80 != null) "Dir. ${windDirectionLabel(dir80)} · $dir80°" else "Non esposto dal modello",
                                style = MeteoTypography.tabularCaption,
                                color = palette.textMuted
                            )
                        }
                    }
                }
            }

            // 48h Interactive Wind & Gusts Chart
            if (hours48.isNotEmpty()) {
                item(key = "wind_timeline") {
                    SurfaceCard(title = "Andamento vento e raffiche (48h) · tocca un'ora") {
                        WindChart48h(
                            hours = hours48,
                            selectedIdx = selectedIdx,
                            accentColor = palette.accent,
                            gustColor = palette.warning,
                            gridColor = palette.borderSubtle.copy(alpha = 0.45f)
                        )
                        if (selectedHour != null) {
                            val bInfo = WindScales.beaufortForKmh(selectedHour.windSpeedKmh)
                            val timeLabel = selectedHour.timeIso.substringAfter("T", "").take(5)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.bgTop.copy(alpha = 0.45f))
                                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(12.dp))
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Ore $timeLabel · Bft ${bInfo.force} (${bInfo.labelIt})",
                                        style = MeteoTypography.tabularBody.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                                        color = palette.textPrimary
                                    )
                                    val w80Text = selectedHour.windSpeed80mKmh?.let {
                                        " · 80m: ${formatWind(it, settings.windUnit)}"
                                    } ?: ""
                                    Text(
                                        text = "Media ${formatWind(selectedHour.windSpeedKmh, settings.windUnit)} · " +
                                            "Raffiche ${formatWind(selectedHour.windGustsKmh, settings.windUnit)}$w80Text",
                                        style = MeteoTypography.tabularCaption,
                                        color = palette.textMuted
                                    )
                                }
                                Text(
                                    text = "${windDirectionLabel(selectedHour.windDirectionDeg)}",
                                    style = MeteoTypography.tabularBody,
                                    color = palette.accent
                                )
                            }
                        }

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(horizontal = 2.dp)
                        ) {
                            itemsIndexed(hours48, key = { _, h -> h.timeIso }) { index, hour ->
                                val isSelected = index == selectedIdx
                                val label = hour.timeIso.substringAfter("T", "").take(5)
                                Column(
                                    modifier = Modifier
                                        .width(62.dp)
                                        .defaultMinSize(minHeight = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isSelected) palette.accent.copy(alpha = 0.14f) else Color.Transparent)
                                        .border(
                                            1.dp,
                                            if (isSelected) palette.accent else palette.borderSubtle,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            selectedIdx = index
                                        }
                                        .padding(vertical = 8.dp, horizontal = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = label,
                                        style = MeteoTypography.tabularCaption,
                                        color = if (isSelected) palette.accent else palette.textMuted
                                    )
                                    Text(
                                        text = formatWind(hour.windSpeedKmh, settings.windUnit).substringBefore(" "),
                                        style = MeteoTypography.tabularBody.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                                        color = palette.textPrimary
                                    )
                                    Text(
                                        text = windDirectionLabel(hour.windDirectionDeg),
                                        style = MeteoTypography.tabularCaption.copy(fontSize = 11.sp),
                                        color = palette.textMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showWindInfo) {
        ExpertScaleInfoSheet(
            doc = ExpertScalesCatalog.get(ExpertScaleId.BEAUFORT_WIND),
            onDismiss = { showWindInfo = false }
        )
    }
}

@Composable
private fun WindAlertsBanner(alerts: List<WindAlertSummary>) {
    val palette = LocalMeteoPalette.current
    val top = alerts.first()
    val color = riskColor(top.severity)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = "Allerta vento",
                tint = color,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = top.title,
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        Text(
            text = top.description,
            color = palette.textMuted,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun WindChart48h(
    hours: List<HourlyForecast>,
    selectedIdx: Int,
    accentColor: Color,
    gustColor: Color,
    gridColor: Color
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(100.dp)
    ) {
        if (hours.size < 2) return@Canvas
        val maxVal = max(30.0, hours.maxOf { max(it.windSpeedKmh, it.windGustsKmh) } * 1.15)
        val stepX = size.width / (hours.size - 1)

        // Horizontal reference lines
        for (i in 1..2) {
            val y = size.height * (i / 3f)
            drawLine(color = gridColor, start = Offset(0f, y), end = Offset(size.width, y), strokeWidth = 1f)
        }

        val speedPath = Path()
        val gustPath = Path()
        hours.forEachIndexed { idx, hour ->
            val x = idx * stepX
            val speedY = size.height - ((hour.windSpeedKmh / maxVal) * size.height).toFloat()
            val gustY = size.height - ((hour.windGustsKmh / maxVal) * size.height).toFloat()
            if (idx == 0) {
                speedPath.moveTo(x, speedY)
                gustPath.moveTo(x, gustY)
            } else {
                speedPath.lineTo(x, speedY)
                gustPath.lineTo(x, gustY)
            }
        }

        drawPath(path = gustPath, color = gustColor.copy(alpha = 0.8f), style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
        drawPath(path = speedPath, color = accentColor, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))

        // Highlight selected index
        val selX = selectedIdx.coerceIn(0, hours.lastIndex) * stepX
        drawLine(
            color = accentColor.copy(alpha = 0.45f),
            start = Offset(selX, 0f),
            end = Offset(selX, size.height),
            strokeWidth = 1.5.dp.toPx()
        )
    }
}

@Composable
fun riskColor(level: RiskLevel): Color {
    val palette = LocalMeteoPalette.current
    return when (level) {
        RiskLevel.LOW -> palette.success
        RiskLevel.MODERATE -> palette.warning
        RiskLevel.HIGH -> Color(0xFFF97316)
        RiskLevel.EXTREME -> palette.danger
    }
}
