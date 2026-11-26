package it.franco.meteo.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import it.franco.meteo.data.local.SettingsDataStore
import it.franco.meteo.data.location.NativeLocationProvider
import it.franco.meteo.domain.WeatherRepository
import it.franco.meteo.domain.model.AppSettings
import it.franco.meteo.domain.model.RadarFrame
import it.franco.meteo.domain.model.RadarSource
import it.franco.meteo.domain.model.SavedLocation
import it.franco.meteo.domain.model.TempUnit
import it.franco.meteo.domain.model.ThemeMode
import it.franco.meteo.domain.model.WeatherBundle
import it.franco.meteo.domain.model.WindGridSnapshot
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

    private val _radarSource = MutableStateFlow(RadarSource.DPC_ITALY)
    val radarSource: StateFlow<RadarSource> = _radarSource.asStateFlow()

    private val _dpcProduct = MutableStateFlow("VMI")
    val dpcProduct: StateFlow<String> = _dpcProduct.asStateFlow()

    private val _radarFrames = MutableStateFlow<List<RadarFrame>>(emptyList())
    val radarFrames: StateFlow<List<RadarFrame>> = _radarFrames.asStateFlow()

    private val _windSnapshots = MutableStateFlow<List<WindGridSnapshot>>(emptyList())
    val windSnapshots: StateFlow<List<WindGridSnapshot>> = _windSnapshots.asStateFlow()

    init {
        viewModelScope.launch {
            val initial = repository.ensureDefaultLocation()
            _activeLocation.value = initial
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

    fun loadRadarFrames(source: RadarSource = _radarSource.value, product: String = _dpcProduct.value) {
        _radarSource.value = source
        _dpcProduct.value = product
        viewModelScope.launch {
            val frames = repository.fetchRadarFrames(source, product)
            _radarFrames.value = if (frames.isEmpty() && source == RadarSource.DPC_ITALY) {
                repository.fetchRadarFrames(RadarSource.RAINVIEWER_GLOBAL)
            } else {
                frames
            }
        }
    }

    fun loadWindGrid(lat: Double, lon: Double) {
        viewModelScope.launch {
            _windSnapshots.value = repository.fetchWindGrid(
                minLat = lat - 2.5,
                maxLat = lat + 2.5,
                minLon = lon - 3.0,
                maxLon = lon + 3.0
            )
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
}
