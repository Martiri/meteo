package it.franco.meteo.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.franco.meteo.domain.model.AppSettings
import it.franco.meteo.domain.model.TempUnit
import it.franco.meteo.domain.model.ThemeMode
import it.franco.meteo.domain.model.WindUnit
import it.franco.meteo.ui.theme.LocalMeteoPalette

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onBack: () -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onTempUnitChange: (TempUnit) -> Unit,
    onWindUnitChange: (WindUnit) -> Unit,
    onNotifyAlertsChange: (Boolean) -> Unit,
    onNotifyRainChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoPalette.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Indietro",
                    tint = palette.textPrimary
                )
            }
            Text(
                text = "Impostazioni",
                color = palette.textPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        SurfaceCard(title = "Aspetto") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = settings.themeMode == ThemeMode.ATMOSPHERIC,
                    onClick = { onThemeChange(ThemeMode.ATMOSPHERIC) },
                    label = { Text("Atmosferico") }
                )
                FilterChip(
                    selected = settings.themeMode == ThemeMode.AMOLED_DARK,
                    onClick = { onThemeChange(ThemeMode.AMOLED_DARK) },
                    label = { Text("Dark AMOLED") }
                )
            }
        }

        SurfaceCard(title = "Unità di misura") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.tempUnit == TempUnit.CELSIUS,
                        onClick = { onTempUnitChange(TempUnit.CELSIUS) },
                        label = { Text("Celsius (°C)") }
                    )
                    FilterChip(
                        selected = settings.tempUnit == TempUnit.FAHRENHEIT,
                        onClick = { onTempUnitChange(TempUnit.FAHRENHEIT) },
                        label = { Text("Fahrenheit (°F)") }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.windUnit == WindUnit.KMH,
                        onClick = { onWindUnitChange(WindUnit.KMH) },
                        label = { Text("km/h") }
                    )
                    FilterChip(
                        selected = settings.windUnit == WindUnit.KNOTS,
                        onClick = { onWindUnitChange(WindUnit.KNOTS) },
                        label = { Text("Nodi") }
                    )
                    FilterChip(
                        selected = settings.windUnit == WindUnit.MS,
                        onClick = { onWindUnitChange(WindUnit.MS) },
                        label = { Text("m/s") }
                    )
                }
            }
        }

        SurfaceCard(title = "Notifiche in background") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNotifyAlertsChange(!settings.notifyAlerts) },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Allerte meteo ufficiali", color = palette.textPrimary, fontSize = 14.sp)
                    Switch(checked = settings.notifyAlerts, onCheckedChange = onNotifyAlertsChange)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNotifyRainChange(!settings.notifyRain) },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Avviso pioggia imminente (2h)", color = palette.textPrimary, fontSize = 14.sp)
                    Switch(checked = settings.notifyRain, onCheckedChange = onNotifyRainChange)
                }
            }
        }

        SurfaceCard(title = "Fonti dati & Attribuzioni") {
            Text(
                text = "• Previsioni multi-modello: Open-Meteo (ECMWF, ICON, AROME, GFS) & MET Norway\n" +
                    "• Radar Italia: Dipartimento Protezione Civile (Radar-DPC v2, CC-BY-SA 4.0)\n" +
                    "• Radar Globale: Weather data by RainViewer (rainviewer.com)\n" +
                    "• Allerte ufficiali: MeteoAlarm Italia (CAP)",
                color = palette.textMuted,
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
        }
    }
}
