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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import it.franco.meteo.domain.model.RadarFrame
import it.franco.meteo.domain.model.RadarSource
import it.franco.meteo.ui.theme.LocalMeteoPalette
import it.franco.meteo.ui.theme.MeteoTypography
import kotlinx.coroutines.delay
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.sources.RasterSource as MapRasterSource
import org.maplibre.android.style.sources.TileSet

@Composable
fun RadarScreen(
    latitude: Double,
    longitude: Double,
    frames: List<RadarFrame>,
    source: RadarSource,
    dpcProduct: String,
    onSourceChange: (RadarSource, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMeteoPalette.current
    val context = LocalContext.current
    var frameIndex by remember(frames) { mutableIntStateOf((frames.size - 1).coerceAtLeast(0)) }
    var isPlaying by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (frames.isEmpty()) {
            onSourceChange(source, dpcProduct)
        }
    }

    LaunchedEffect(isPlaying, frames) {
        while (isPlaying && frames.isNotEmpty()) {
            delay(650L)
            frameIndex = (frameIndex + 1) % frames.size
        }
    }

    val activeFrame = frames.getOrNull(frameIndex)
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapView = remember(context) { MapView(context).apply { onCreate(null) } }
    var mapInstance by remember { mutableStateOf<MapLibreMap?>(null) }
    var loadedStyle by remember { mutableStateOf<Style?>(null) }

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
            map.setStyle(Style.Builder().fromJson(baseStyle)) { style ->
                loadedStyle = style
            }
        }
    }

    LaunchedEffect(mapInstance, latitude, longitude) {
        mapInstance?.cameraPosition = CameraPosition.Builder()
            .target(LatLng(latitude, longitude))
            .zoom(6.5)
            .build()
    }

    LaunchedEffect(loadedStyle, activeFrame) {
        val style = loadedStyle ?: return@LaunchedEffect
        val frame = activeFrame ?: return@LaunchedEffect
        applyRadarLayer(style, frame)
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize()
        )

        // Top controls
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(palette.bgGlass)
                .border(1.dp, palette.borderGlass, RoundedCornerShape(20.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = source == RadarSource.DPC_ITALY,
                    onClick = { onSourceChange(RadarSource.DPC_ITALY, dpcProduct) },
                    label = { Text("Italia HD · DPC") }
                )
                FilterChip(
                    selected = source == RadarSource.RAINVIEWER_GLOBAL,
                    onClick = { onSourceChange(RadarSource.RAINVIEWER_GLOBAL, dpcProduct) },
                    label = { Text("Globale") }
                )
                if (source == RadarSource.DPC_ITALY) {
                    FilterChip(
                        selected = dpcProduct == "SRI",
                        onClick = {
                            val next = if (dpcProduct == "VMI") "SRI" else "VMI"
                            onSourceChange(RadarSource.DPC_ITALY, next)
                        },
                        label = { Text(dpcProduct) }
                    )
                }
            }
        }

        // Bottom timeline + attribution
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
            if (frames.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = { isPlaying = !isPlaying }) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pausa" else "Riproduci",
                            tint = palette.accent
                        )
                    }
                    Slider(
                        value = frameIndex.toFloat(),
                        onValueChange = {
                            isPlaying = false
                            frameIndex = it.toInt().coerceIn(0, (frames.size - 1).coerceAtLeast(0))
                        },
                        valueRange = 0f..(frames.size - 1).coerceAtLeast(1).toFloat(),
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = activeFrame?.label ?: "--:--",
                        style = MeteoTypography.tabularBody,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                Text(
                    text = "Caricamento frame radar...",
                    color = palette.textMuted,
                    fontSize = 13.sp
                )
            }

            val attribution = if (source == RadarSource.DPC_ITALY) {
                "Radar-DPC (Protezione Civile, CC-BY-SA 4.0)"
            } else {
                "Weather data by RainViewer (rainviewer.com)"
            }
            Text(
                text = attribution,
                color = palette.textMuted,
                fontSize = 11.sp
            )
        }
    }
}

private fun applyRadarLayer(style: Style, frame: RadarFrame) {
    val sourceId = "radar-source"
    val layerId = "radar-layer"
    if (style.getLayer(layerId) != null) {
        style.removeLayer(layerId)
    }
    if (style.getSource(sourceId) != null) {
        style.removeSource(sourceId)
    }
    val tileSet = TileSet("2.2.0", frame.tileUrlTemplate).apply {
        minZoom = 0f
        maxZoom = frame.maxZoom.toFloat()
    }
    style.addSource(MapRasterSource(sourceId, tileSet, 256))
    style.addLayer(
        RasterLayer(layerId, sourceId).withProperties(
            PropertyFactory.rasterOpacity(0.72f)
        )
    )
}
