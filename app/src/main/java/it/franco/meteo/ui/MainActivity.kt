package it.franco.meteo.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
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
import it.franco.meteo.BuildConfig
import it.franco.meteo.ui.components.FloatingBottomBar
import it.franco.meteo.ui.components.MeteoTab
import it.franco.meteo.ui.components.UpdateAvailableSheet
import it.franco.meteo.ui.screens.AirQualityScreen
import it.franco.meteo.ui.screens.ExcursionActions
import it.franco.meteo.ui.screens.ExcursionsScreen
import it.franco.meteo.ui.screens.HomeScreen
import it.franco.meteo.ui.screens.LocationsSheet
import it.franco.meteo.ui.screens.SettingsScreen
import it.franco.meteo.ui.screens.WindDashboardScreen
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
            val excursionTarget by vm.excursionTarget.collectAsState()
            val excursionActivity by vm.excursionActivity.collectAsState()
            val excursionReport by vm.excursionReport.collectAsState()
            val excursionLoading by vm.excursionLoading.collectAsState()
            val excursionError by vm.excursionError.collectAsState()
            val excursionSearchResults by vm.excursionSearchResults.collectAsState()
            val availableUpdate by vm.availableUpdate.collectAsState()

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
                            MeteoTab.VENTO -> WindDashboardScreen(
                                bundle = bundle,
                                settings = settings
                            )
                            MeteoTab.ESCURSIONI -> ExcursionsScreen(
                                target = excursionTarget,
                                activity = excursionActivity,
                                report = excursionReport,
                                isLoading = excursionLoading,
                                errorMessage = excursionError,
                                searchResults = excursionSearchResults,
                                actions = ExcursionActions(
                                    onSelectActivity = vm::selectExcursionActivity,
                                    onUpdateElevation = vm::updateExcursionElevation,
                                    onSearchPlaces = vm::searchExcursionPlaces,
                                    onSelectPlace = vm::selectExcursionPlace,
                                    onImportGpx = vm::importExcursionGpx,
                                    onRefresh = vm::refreshExcursionReport
                                )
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

                    availableUpdate?.let { update ->
                        UpdateAvailableSheet(
                            currentVersion = BuildConfig.VERSION_NAME,
                            update = update,
                            onDownload = {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(update.downloadUrl))
                                runCatching { startActivity(intent) }
                                vm.dismissUpdatePrompt()
                            },
                            onDismiss = vm::dismissUpdatePrompt
                        )
                    }
                }
            }
        }
    }
}
