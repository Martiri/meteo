package it.franco.meteo.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import it.franco.meteo.data.local.SettingsDataStore
import it.franco.meteo.data.location.NativeLocationProvider
import it.franco.meteo.data.remote.AppUpdateClient
import it.franco.meteo.data.remote.AppUpdateInfo
import it.franco.meteo.domain.WeatherRepository
import it.franco.meteo.domain.excursion.ExcursionActivity
import it.franco.meteo.domain.excursion.ExcursionReport
import it.franco.meteo.domain.excursion.ExcursionTarget
import it.franco.meteo.domain.excursion.GpxParser
import it.franco.meteo.domain.model.AppSettings
import it.franco.meteo.domain.model.SavedLocation
import it.franco.meteo.domain.model.TempUnit
import it.franco.meteo.domain.model.ThemeMode
import it.franco.meteo.domain.model.WeatherBundle
import it.franco.meteo.domain.model.WindUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = WeatherRepository(application)
    private val settingsStore = SettingsDataStore(application)
    private val locationProvider = NativeLocationProvider(application)
    private val updateClient = AppUpdateClient()

    val settings: StateFlow<AppSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val savedLocations: StateFlow<List<SavedLocation>> = repository.observeLocations()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _activeLocation = MutableStateFlow<SavedLocation?>(null)
    val activeLocation: StateFlow<SavedLocation?> = _activeLocation.asStateFlow()

    private val _weatherBundle = MutableStateFlow<WeatherBundle?>(null)
    val weatherBundle: StateFlow<WeatherBundle?> = _weatherBundle.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _searchResults = MutableStateFlow<List<SavedLocation>>(emptyList())
    val searchResults: StateFlow<List<SavedLocation>> = _searchResults.asStateFlow()

    private val _excursionTarget = MutableStateFlow<ExcursionTarget?>(null)
    val excursionTarget: StateFlow<ExcursionTarget?> = _excursionTarget.asStateFlow()

    private val _excursionActivity = MutableStateFlow(ExcursionActivity.TREKKING)
    val excursionActivity: StateFlow<ExcursionActivity> = _excursionActivity.asStateFlow()

    private val _excursionReport = MutableStateFlow<ExcursionReport?>(null)
    val excursionReport: StateFlow<ExcursionReport?> = _excursionReport.asStateFlow()

    private val _excursionLoading = MutableStateFlow(false)
    val excursionLoading: StateFlow<Boolean> = _excursionLoading.asStateFlow()

    private val _excursionError = MutableStateFlow<String?>(null)
    val excursionError: StateFlow<String?> = _excursionError.asStateFlow()

    private val _excursionSearchResults = MutableStateFlow<List<SavedLocation>>(emptyList())
    val excursionSearchResults: StateFlow<List<SavedLocation>> = _excursionSearchResults.asStateFlow()

    private val _availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val availableUpdate: StateFlow<AppUpdateInfo?> = _availableUpdate.asStateFlow()

    init {
        viewModelScope.launch {
            _availableUpdate.value = updateClient.checkLatestRelease()
        }
        viewModelScope.launch {
            val initial = repository.ensureDefaultLocation()
            _activeLocation.value = initial
            _excursionTarget.value = ExcursionTarget(
                name = initial.name,
                region = initial.region,
                latitude = initial.latitude,
                longitude = initial.longitude,
                startElevationM = initial.elevationM ?: 100,
                peakElevationM = initial.elevationM ?: 1200
            )
            loadWeather(initial, forceRefresh = false)
            refreshGpsIfPermitted()
        }
    }

    fun refreshGpsIfPermitted() {
        viewModelScope.launch {
            val gpsLoc = locationProvider.getCurrentLocation() ?: return@launch
            val saved = repository.upsertGpsLocation(gpsLoc)
            _activeLocation.value = saved
            loadWeather(saved, forceRefresh = false)
        }
    }

    fun selectLocation(location: SavedLocation) {
        _activeLocation.value = location
        viewModelScope.launch {
            loadWeather(location, forceRefresh = false)
        }
    }

    fun refreshCurrent() {
        val loc = _activeLocation.value ?: return
        viewModelScope.launch {
            loadWeather(loc, forceRefresh = true)
        }
    }

    private suspend fun loadWeather(location: SavedLocation, forceRefresh: Boolean) {
        _isLoading.value = true
        _errorMessage.value = null
        val result = repository.getWeather(location, forceRefresh)
        result.onSuccess { bundle ->
            _weatherBundle.value = bundle
        }.onFailure { err ->
            _errorMessage.value = err.message ?: "Errore di rete"
        }
        _isLoading.value = false
    }

    fun searchCities(query: String) {
        viewModelScope.launch {
            _searchResults.value = repository.searchCities(query)
        }
    }

    fun addFavorite(location: SavedLocation) {
        viewModelScope.launch {
            val saved = repository.addFavorite(location)
            _activeLocation.value = saved
            _searchResults.value = emptyList()
            loadWeather(saved, forceRefresh = true)
        }
    }

    fun removeFavorite(id: Long) {
        viewModelScope.launch {
            repository.removeFavorite(id)
        }
    }

    fun searchExcursionPlaces(query: String) {
        viewModelScope.launch {
            _excursionSearchResults.value = repository.searchExcursionPlaces(query)
        }
    }

    fun selectExcursionPlace(location: SavedLocation) {
        val elev = location.elevationM ?: 1500
        _excursionTarget.value = ExcursionTarget(
            name = location.name,
            region = location.region,
            latitude = location.latitude,
            longitude = location.longitude,
            startElevationM = elev,
            peakElevationM = elev
        )
        _excursionSearchResults.value = emptyList()
        refreshExcursionReport()
    }

    fun selectExcursionActivity(activity: ExcursionActivity) {
        _excursionActivity.value = activity
        if (_excursionTarget.value != null) {
            refreshExcursionReport()
        }
    }

    fun updateExcursionElevation(elevationM: Int) {
        val current = _excursionTarget.value ?: return
        _excursionTarget.value = current.copy(peakElevationM = elevationM.coerceIn(0, 4800))
        refreshExcursionReport()
    }

    fun importExcursionGpx(xml: String, fileName: String) {
        val gpx = GpxParser.parse(xml, fallbackName = fileName) ?: return
        _excursionTarget.value = ExcursionTarget(
            name = gpx.name,
            region = "Traccia GPX",
            latitude = gpx.peakPoint.latitude,
            longitude = gpx.peakPoint.longitude,
            startElevationM = gpx.startPoint.elevationM,
            peakElevationM = gpx.peakPoint.elevationM,
            gpxTrack = gpx
        )
        refreshExcursionReport()
    }

    fun refreshExcursionReport() {
        val target = _excursionTarget.value ?: return
        val act = _excursionActivity.value
        viewModelScope.launch {
            _excursionLoading.value = true
            _excursionError.value = null
            repository.getExcursionReport(target, act)
                .onSuccess { _excursionReport.value = it }
                .onFailure { _excursionError.value = it.message ?: "Errore analisi escursione" }
            _excursionLoading.value = false
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsStore.updateThemeMode(mode) }
    }

    fun setTempUnit(unit: TempUnit) {
        viewModelScope.launch { settingsStore.updateTempUnit(unit) }
    }

    fun setWindUnit(unit: WindUnit) {
        viewModelScope.launch { settingsStore.updateWindUnit(unit) }
    }

    fun setNotifyAlerts(enabled: Boolean) {
        viewModelScope.launch { settingsStore.updateNotifyAlerts(enabled) }
    }

    fun setNotifyRain(enabled: Boolean) {
        viewModelScope.launch { settingsStore.updateNotifyRain(enabled) }
    }

    fun setRainThreshold(percent: Int) {
        viewModelScope.launch { settingsStore.updateRainThreshold(percent) }
    }

    fun dismissUpdatePrompt() {
        _availableUpdate.value = null
    }
}
