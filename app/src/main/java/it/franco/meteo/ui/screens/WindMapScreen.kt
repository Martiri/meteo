package it.franco.meteo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import it.franco.meteo.domain.model.AppSettings
import it.franco.meteo.domain.model.CurrentWeather
import it.franco.meteo.domain.model.WindGridSnapshot
import it.franco.meteo.ui.components.WindCompass
import it.franco.meteo.ui.components.WindParticleOverlay
import it.franco.meteo.ui.components.windDirectionLabel
import it.franco.meteo.ui.theme.LocalMeteoPalette
import it.franco.meteo.ui.theme.MeteoTypography
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

@Composable
fun WindMapScreen(
    latitude: Double,
    longitude: Double,
    current: CurrentWeather?,
    snapshots: List<WindGridSnapshot>,
    settings: AppSettings,
    onLoadGrid: (Double, Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoPalette.current
    val context = LocalContext.current
    var snapshotIndex by remember(snapshots) { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapView = remember(context) { MapView(context).apply { onCreate(null) } }
    var mapInstance by remember { mutableStateOf<MapLibreMap?>(null) }

    LaunchedEffect(latitude, longitude) {
        onLoadGrid(latitude, longitude)
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
        }
    }

    LaunchedEffect(mapView) {
        mapView.getMapAsync { map ->
            mapInstance = map
            val baseStyle = """
                {
                  "version": 8,
                  "sources": {
                    "carto-dark": {
                      "type": "raster",
                      "tiles": [
                        "https://a.basemaps.cartocdn.com/dark_all/{z}/{x}/{y}.png",
                        "https://b.basemaps.cartocdn.com/dark_all/{z}/{x}/{y}.png",
                        "https://c.basemaps.cartocdn.com/dark_all/{z}/{x}/{y}.png",
                        "https://d.basemaps.cartocdn.com/dark_all/{z}/{x}/{y}.png"
                      ],
                      "tileSize": 256,
                      "maxzoom": 19
                    }
                  },
                  "layers": [
                    {
                      "id": "background",
                      "type": "background",
                      "paint": { "background-color": "#09090B" }
                    },
                    {
                      "id": "carto-dark-layer",
                      "type": "raster",
                      "source": "carto-dark"
                    }
                  ]
                }
            """.trimIndent()
            map.setStyle(Style.Builder().fromJson(baseStyle))
        }
    }

    LaunchedEffect(mapInstance, latitude, longitude) {
        mapInstance?.cameraPosition = CameraPosition.Builder()
            .target(LatLng(latitude, longitude))
            .zoom(6.2)
            .build()
    }

    val activeSnapshot = snapshots.getOrNull(snapshotIndex)

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize()
        )

        if (activeSnapshot != null) {
            WindParticleOverlay(
                points = activeSnapshot.points,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Top info pill
        if (current != null) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(palette.bgGlass)
                    .border(1.dp, palette.borderGlass, RoundedCornerShape(20.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Vento ${formatWind(current.windSpeedKmh, settings.windUnit)} · ${windDirectionLabel(current.windDirectionDeg)}",
                        color = palette.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Raffiche fino a ${formatWind(current.windGustsKmh, settings.windUnit)}",
                        style = MeteoTypography.tabularCaption,
                        color = palette.textMuted
                    )
                }
                WindCompass(directionDeg = current.windDirectionDeg, size = 40.dp)
            }
        }

        // Bottom time slider
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, end = 16.dp, bottom = 96.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(palette.bgGlass)
                .border(1.dp, palette.borderGlass, RoundedCornerShape(20.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            if (snapshots.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "+${activeSnapshot?.offsetHours ?: 0}h",
                        style = MeteoTypography.tabularBody,
                        color = palette.accent,
                        fontWeight = FontWeight.SemiBold
                    )
                    Slider(
                        value = snapshotIndex.toFloat(),
                        onValueChange = {
                            snapshotIndex = it.toInt().coerceIn(0, (snapshots.size - 1).coerceAtLeast(0))
                        },
                        valueRange = 0f..(snapshots.size - 1).coerceAtLeast(1).toFloat(),
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = activeSnapshot?.hourLabel ?: "--:--",
                        style = MeteoTypography.tabularBody,
                        color = palette.textPrimary
                    )
                }
            } else {
                Text(
                    text = "Caricamento griglia vento...",
                    color = palette.textMuted,
                    fontSize = 13.sp
                )
            }
        }
    }
}
