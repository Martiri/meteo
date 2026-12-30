package it.franco.meteo.ui

import it.franco.meteo.domain.ExcursionRawBundle
import it.franco.meteo.domain.WeatherRepository
import it.franco.meteo.domain.excursion.ExcursionActivity
import it.franco.meteo.domain.excursion.ExcursionMode
import it.franco.meteo.domain.excursion.ExcursionReport
import it.franco.meteo.domain.excursion.ExcursionTarget
import it.franco.meteo.domain.excursion.GpxParser
import it.franco.meteo.domain.excursion.RoutePin
import it.franco.meteo.domain.excursion.RoutePresetsCatalog
import it.franco.meteo.domain.excursion.RouteStage
import it.franco.meteo.domain.excursion.SavedExcursionRoute
import it.franco.meteo.domain.model.SavedLocation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ExcursionController(
    private val repository: WeatherRepository,
    private val scope: CoroutineScope
) {
    val savedRoutes: StateFlow<List<SavedExcursionRoute>> = repository.observeSavedRoutes()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val _mode = MutableStateFlow(ExcursionMode.PLACE)
    val mode: StateFlow<ExcursionMode> = _mode.asStateFlow()

    private val _target = MutableStateFlow<ExcursionTarget?>(null)
    val target: StateFlow<ExcursionTarget?> = _target.asStateFlow()

    private val _activity = MutableStateFlow(ExcursionActivity.TREKKING)
    val activity: StateFlow<ExcursionActivity> = _activity.asStateFlow()

    private val _report = MutableStateFlow<ExcursionReport?>(null)
    val report: StateFlow<ExcursionReport?> = _report.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _searchResults = MutableStateFlow<List<SavedLocation>>(emptyList())
    val searchResults: StateFlow<List<SavedLocation>> = _searchResults.asStateFlow()

    private val _selectedDate = MutableStateFlow<String?>(null)
    val selectedDate: StateFlow<String?> = _selectedDate.asStateFlow()

    private val _departureMinutes = MutableStateFlow(8 * 60)
    val departureMinutes: StateFlow<Int> = _departureMinutes.asStateFlow()

    private val _paceMultiplier = MutableStateFlow(1.0)
    val paceMultiplier: StateFlow<Double> = _paceMultiplier.asStateFlow()

    private val _customAvgSpeedKmh = MutableStateFlow<Double?>(null)
    val customAvgSpeedKmh: StateFlow<Double?> = _customAvgSpeedKmh.asStateFlow()

    private var cachedRaw: ExcursionRawBundle? = null
    private var lastPlaceTarget: ExcursionTarget? = null
    private var lastGpxTarget: ExcursionTarget? = RoutePresetsCatalog.presets.firstOrNull()

    fun initDefaultPlace(location: SavedLocation) {
        val initialPlace = ExcursionTarget(
            name = location.name,
            region = location.region,
            latitude = location.latitude,
            longitude = location.longitude,
            startElevationM = location.elevationM ?: 100,
            peakElevationM = location.elevationM ?: 1200
        )
        lastPlaceTarget = initialPlace
        _target.value = initialPlace
    }

    fun setMode(mode: ExcursionMode) {
        if (_mode.value == mode) return
        _mode.value = mode
        val next = if (mode == ExcursionMode.GPX) {
            lastGpxTarget ?: RoutePresetsCatalog.presets.first()
        } else {
            lastPlaceTarget ?: _target.value
        }
        if (next != null) {
            _target.value = next
            refreshReport(forceNetwork = false)
        }
    }

    fun searchPlaces(query: String) {
        scope.launch { _searchResults.value = repository.searchExcursionPlaces(query) }
    }

    fun selectPlace(location: SavedLocation) {
        val elev = location.elevationM ?: 1500
        val next = ExcursionTarget(
            name = location.name,
            region = location.region,
            latitude = location.latitude,
            longitude = location.longitude,
            startElevationM = elev,
            peakElevationM = elev
        )
        lastPlaceTarget = next
        _mode.value = ExcursionMode.PLACE
        _target.value = next
        _searchResults.value = emptyList()
        refreshReport(forceNetwork = true)
    }

    fun selectPreset(preset: ExcursionTarget) {
        lastGpxTarget = preset
        _mode.value = ExcursionMode.GPX
        _target.value = preset
        refreshReport(forceNetwork = true)
    }

    fun selectSavedRoute(saved: SavedExcursionRoute) {
        val next = ExcursionTarget(
            name = saved.name,
            region = saved.region,
            latitude = saved.gpxTrack.peakPoint.latitude,
            longitude = saved.gpxTrack.peakPoint.longitude,
            startElevationM = saved.gpxTrack.startPoint.elevationM,
            peakElevationM = saved.gpxTrack.peakPoint.elevationM,
            gpxTrack = saved.gpxTrack,
            savedRouteId = saved.id
        )
        lastGpxTarget = next
        _activity.value = saved.activity
        _mode.value = ExcursionMode.GPX
        _target.value = next
        refreshReport(forceNetwork = true)
    }

    fun saveCurrentRoute() {
        val current = _target.value ?: return
        val track = current.gpxTrack ?: return
        scope.launch {
            val savedId = repository.saveExcursionRoute(
                SavedExcursionRoute(
                    id = current.savedRouteId ?: 0L,
                    name = current.name,
                    region = current.region,
                    activity = _activity.value,
                    gpxTrack = track
                )
            )
            if (_target.value?.name == current.name && _target.value?.savedRouteId != savedId) {
                val updated = current.copy(savedRouteId = savedId)
                lastGpxTarget = updated
                _target.value = updated
            }
        }
    }

    fun deleteSavedRoute(id: Long) {
        scope.launch { repository.deleteSavedRoute(id) }
    }

    fun addPin(pin: RoutePin) {
        val current = _target.value ?: return
        val track = current.gpxTrack ?: return
        val updated = current.copy(gpxTrack = track.copy(waypoints = track.waypoints + pin))
        lastGpxTarget = updated
        _target.value = updated
        recomputeFromCache()
    }

    fun deletePin(pinId: String) {
        val current = _target.value ?: return
        val track = current.gpxTrack ?: return
        val updated = current.copy(gpxTrack = track.copy(waypoints = track.waypoints.filterNot { it.id == pinId }))
        lastGpxTarget = updated
        _target.value = updated
        recomputeFromCache()
    }

    fun selectActivity(activity: ExcursionActivity) {
        _activity.value = activity
        if (!recomputeFromCache() && _target.value != null) {
            refreshReport(forceNetwork = true)
        }
    }

    fun selectDate(dateIso: String) {
        _selectedDate.value = dateIso
        recomputeFromCache()
    }

    fun setDepartureMinutes(minutes: Int) {
        _departureMinutes.value = minutes.coerceIn(0, 1439)
        recomputeFromCache()
    }

    fun setPaceMultiplier(multiplier: Double) {
        _paceMultiplier.value = multiplier.coerceIn(0.6, 1.6)
        _customAvgSpeedKmh.value = null
        recomputeFromCache()
    }

    fun setCustomAvgSpeedKmh(speedKmh: Double?) {
        _customAvgSpeedKmh.value = speedKmh?.coerceIn(0.5, 60.0)
        recomputeFromCache()
    }

    fun updateStages(stages: List<RouteStage>) {
        val current = _target.value ?: return
        val track = current.gpxTrack ?: return
        val updated = current.copy(gpxTrack = track.copy(stages = stages))
        lastGpxTarget = updated
        _target.value = updated
        recomputeFromCache()
    }

    fun clearStages() {
        updateStages(emptyList())
    }

    fun updateElevation(elevationM: Int) {
        val current = _target.value ?: return
        val updated = current.copy(peakElevationM = elevationM.coerceIn(0, 4800))
        if (_mode.value == ExcursionMode.PLACE) lastPlaceTarget = updated
        _target.value = updated
        refreshReport(forceNetwork = true)
    }

    fun importGpx(xml: String, fileName: String) {
        val gpx = GpxParser.parse(xml, fallbackName = fileName) ?: return
        val next = ExcursionTarget(
            name = gpx.name,
            region = "Traccia GPX",
            latitude = gpx.peakPoint.latitude,
            longitude = gpx.peakPoint.longitude,
            startElevationM = gpx.startPoint.elevationM,
            peakElevationM = gpx.peakPoint.elevationM,
            gpxTrack = gpx
        )
        lastGpxTarget = next
        _mode.value = ExcursionMode.GPX
        _target.value = next
        refreshReport(forceNetwork = true)
    }

    fun refreshReport(forceNetwork: Boolean = true) {
        val current = _target.value ?: return
        val key = repository.excursionCacheKey(current)
        val raw = cachedRaw
        if (!forceNetwork && raw != null && raw.targetKey == key) {
            recomputeFromCache()
            return
        }
        scope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            repository.fetchExcursionRawBundle(current)
                .onSuccess { fresh ->
                    cachedRaw = fresh
                    recomputeFromCache()
                }
                .onFailure { _errorMessage.value = it.message ?: "Errore analisi escursione" }
            _isLoading.value = false
        }
    }

    private fun recomputeFromCache(): Boolean {
        val raw = cachedRaw ?: return false
        val current = _target.value ?: return false
        if (raw.targetKey != repository.excursionCacheKey(current)) return false
        _report.value = repository.buildExcursionReportFromRaw(
            raw = raw,
            target = current,
            activity = _activity.value,
            selectedDateIso = _selectedDate.value,
            departureHour = _departureMinutes.value / 60,
            paceMultiplier = _paceMultiplier.value,
            customAvgSpeedKmh = _customAvgSpeedKmh.value,
            departureMinutes = _departureMinutes.value
        )
        return true
    }
}
