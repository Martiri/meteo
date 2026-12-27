package it.franco.meteo.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import it.franco.meteo.data.local.SettingsDataStore
import it.franco.meteo.data.location.NativeLocationProvider
import it.franco.meteo.data.remote.AppUpdateClient
import it.franco.meteo.data.remote.AppUpdateInfo
import it.franco.meteo.domain.WeatherRepository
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

    val excursion = ExcursionController(repository, viewModelScope)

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

    private val _availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val availableUpdate: StateFlow<AppUpdateInfo?> = _availableUpdate.asStateFlow()

    init {
        viewModelScope.launch {
            _availableUpdate.value = updateClient.checkLatestRelease()
        }
        viewModelScope.launch {
            val initial = repository.ensureDefaultLocation()
            _activeLocation.value = initial
            excursion.initDefaultPlace(initial)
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
        viewModelScope.launch { loadWeather(location, forceRefresh = false) }
    }

    fun refreshCurrent() {
        val loc = _activeLocation.value ?: return
        viewModelScope.launch { loadWeather(loc, forceRefresh = true) }
    }

    private suspend fun loadWeather(location: SavedLocation, forceRefresh: Boolean) {
        _isLoading.value = true
        _errorMessage.value = null
        repository.getWeather(location, forceRefresh)
            .onSuccess { _weatherBundle.value = it }
            .onFailure { _errorMessage.value = it.message ?: "Errore di rete" }
        _isLoading.value = false
    }

    fun searchCities(query: String) {
        viewModelScope.launch { _searchResults.value = repository.searchCities(query) }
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
        viewModelScope.launch { repository.removeFavorite(id) }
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
