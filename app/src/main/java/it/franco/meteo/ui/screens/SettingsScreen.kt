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
import it.franco.meteo.ui.components.GlassIconButton
import it.franco.meteo.ui.components.GlassSegmentedControl
import it.franco.meteo.ui.components.GlassSwitch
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
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GlassIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Indietro",
                onClick = onBack
            )
            Text(
                text = "Impostazioni",
                color = palette.textPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        SurfaceCard(title = "Aspetto") {
            GlassSegmentedControl(
                options = listOf(
                    ThemeMode.ATMOSPHERIC to "Atmosferico",
                    ThemeMode.AMOLED_DARK to "Dark AMOLED"
                ),
                selected = settings.themeMode,
                onSelect = onThemeChange
            )
        }

        SurfaceCard(title = "Unità di misura") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassSegmentedControl(
                    options = listOf(
                        TempUnit.CELSIUS to "Celsius (°C)",
                        TempUnit.FAHRENHEIT to "Fahrenheit (°F)"
                    ),
                    selected = settings.tempUnit,
                    onSelect = onTempUnitChange
                )
                GlassSegmentedControl(
                    options = listOf(
                        WindUnit.KMH to "km/h",
                        WindUnit.KNOTS to "Nodi",
                        WindUnit.MS to "m/s"
                    ),
                    selected = settings.windUnit,
                    onSelect = onWindUnitChange
                )
            }
        }

        SurfaceCard(title = "Notifiche in background") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNotifyAlertsChange(!settings.notifyAlerts) },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Allerte meteo ufficiali", color = palette.textPrimary, fontSize = 14.sp)
                    GlassSwitch(checked = settings.notifyAlerts, onCheckedChange = onNotifyAlertsChange)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNotifyRainChange(!settings.notifyRain) },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Avviso pioggia imminente (2h)", color = palette.textPrimary, fontSize = 14.sp)
                    GlassSwitch(checked = settings.notifyRain, onCheckedChange = onNotifyRainChange)
                }
            }
        }

        SurfaceCard(title = "Fonti dati & Attribuzioni") {
            Text(
                text = "• Modelli meteo: Open-Meteo (ICON-2I, ICON-CH1, ICON-D2, AROME, ICON-EU, ECMWF, GFS) & MET Norway\n" +
                    "• Allerte & sensori ER: Allerta Meteo Emilia-Romagna & ARPAE ER (live)\n" +
                    "• Bollettini valanghe: Meteomont Carabinieri (08/09) & AINEVA / EUREGIO (CAAMLv6)\n" +
                    "• Allerte nazionali: MeteoAlarm Italia (CAP)",
                color = palette.textMuted,
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
        }
    }
}
