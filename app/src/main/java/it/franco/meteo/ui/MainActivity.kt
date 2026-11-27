package it.franco.meteo.ui

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import it.franco.meteo.ui.components.FloatingBottomBar
import it.franco.meteo.ui.components.MeteoTab
import it.franco.meteo.ui.screens.AirQualityScreen
import it.franco.meteo.ui.screens.HomeScreen
import it.franco.meteo.ui.screens.LocationsSheet
import it.franco.meteo.ui.screens.RadarScreen
import it.franco.meteo.ui.screens.SettingsScreen
import it.franco.meteo.ui.screens.WindMapScreen
import it.franco.meteo.ui.theme.LocalMeteoPalette
import it.franco.meteo.ui.theme.MeteoTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val vm: MainViewModel = viewModel()
            val settings by vm.settings.collectAsState()
            val bundle by vm.weatherBundle.collectAsState()
            val isLoading by vm.isLoading.collectAsState()
            val errorMessage by vm.errorMessage.collectAsState()
            val savedLocations by vm.savedLocations.collectAsState()
            val searchResults by vm.searchResults.collectAsState()
            val activeLocation by vm.activeLocation.collectAsState()
            val radarSource by vm.radarSource.collectAsState()
            val dpcProduct by vm.dpcProduct.collectAsState()
            val radarFrames by vm.radarFrames.collectAsState()
            val windSnapshots by vm.windSnapshots.collectAsState()

            var selectedTab by remember { mutableStateOf(MeteoTab.METEO) }
            var showLocations by remember { mutableStateOf(false) }
            var showSettings by remember { mutableStateOf(false) }

            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { granted ->
                if (granted[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                    granted[Manifest.permission.ACCESS_COARSE_LOCATION] == true
                ) {
                    vm.refreshGpsIfPermitted()
                }
            }

            LaunchedEffect(Unit) {
                val perms = mutableListOf(
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    perms.add(Manifest.permission.POST_NOTIFICATIONS)
                }
                permissionLauncher.launch(perms.toTypedArray())
            }

            MeteoTheme(
                themeMode = settings.themeMode,
                weatherCode = bundle?.current?.weatherCode ?: 0,
                isDay = bundle?.current?.isDay ?: true
            ) {
                val palette = LocalMeteoPalette.current
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(palette.backgroundBrush)
                ) {
                    if (showSettings) {
                        SettingsScreen(
                            settings = settings,
                            onBack = { showSettings = false },
                            onThemeChange = vm::setThemeMode,
                            onTempUnitChange = vm::setTempUnit,
                            onWindUnitChange = vm::setWindUnit,
                            onNotifyAlertsChange = vm::setNotifyAlerts,
                            onNotifyRainChange = vm::setNotifyRain
                        )
                    } else {
                        val lat = activeLocation?.latitude ?: 44.4949
                        val lon = activeLocation?.longitude ?: 11.3426

                        when (selectedTab) {
                            MeteoTab.METEO -> HomeScreen(
                                bundle = bundle,
                                settings = settings,
                                isLoading = isLoading,
                                errorMessage = errorMessage,
                                onOpenLocations = { showLocations = true },
                                onOpenSettings = { showSettings = true },
                                onRefresh = vm::refreshCurrent
                            )
                            MeteoTab.RADAR -> RadarScreen(
                                latitude = lat,
                                longitude = lon,
                                frames = radarFrames,
                                source = radarSource,
                                dpcProduct = dpcProduct,
                                onSourceChange = vm::loadRadarFrames
                            )
                            MeteoTab.VENTO -> WindMapScreen(
                                latitude = lat,
                                longitude = lon,
                                current = bundle?.current,
                                snapshots = windSnapshots,
                                settings = settings,
                                onLoadGrid = vm::loadWindGrid
                            )
                            MeteoTab.ARIA -> AirQualityScreen(
                                airQuality = bundle?.airQuality,
                                cityName = activeLocation?.name ?: "Meteo",
                                onRetry = vm::refreshCurrent
                            )
                        }

                        FloatingBottomBar(
                            selectedTab = selectedTab,
                            onSelectTab = { selectedTab = it },
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }

                    if (showLocations) {
                        LocationsSheet(
                            savedLocations = savedLocations,
                            searchResults = searchResults,
                            onSearch = vm::searchCities,
                            onSelectLocation = vm::selectLocation,
                            onAddFavorite = vm::addFavorite,
                            onRemoveFavorite = vm::removeFavorite,
                            onRequestGps = vm::refreshGpsIfPermitted,
                            onDismiss = { showLocations = false }
                        )
                    }
                }
            }
        }
    }
}
