package it.franco.meteo.domain

import android.content.Context
import com.google.gson.Gson
import it.franco.meteo.data.local.AppDatabase
import it.franco.meteo.data.local.FavoriteLocationEntity
import it.franco.meteo.data.local.SavedExcursionRouteEntity
import it.franco.meteo.data.local.WeatherCacheEntity
import it.franco.meteo.data.remote.AirQualityClient
import it.franco.meteo.data.remote.AlertsClient
import it.franco.meteo.data.remote.ArpaeStationClient
import it.franco.meteo.data.remote.AvalancheClient
import it.franco.meteo.data.remote.EmiliaRomagnaAlertsClient
import it.franco.meteo.data.remote.GeocodingClient
import it.franco.meteo.data.remote.MetNorwayClient
import it.franco.meteo.data.remote.MountainForecastClient
import it.franco.meteo.data.remote.OpenMeteoClient
import it.franco.meteo.data.remote.PlaceSearchClient
import it.franco.meteo.domain.consensus.ConsensusEngine
import it.franco.meteo.domain.consensus.ModelHourlySample
import it.franco.meteo.domain.excursion.AnchorForecastSeries
import it.franco.meteo.domain.excursion.AvalancheBulletin
import it.franco.meteo.domain.excursion.EmiliaRomagnaAlertSummary
import it.franco.meteo.domain.excursion.ExcursionActivity
import it.franco.meteo.domain.excursion.ExcursionAnalysisContext
import it.franco.meteo.domain.excursion.ExcursionConsensusEngine
import it.franco.meteo.domain.excursion.ExcursionExtendedRiskCalculators
import it.franco.meteo.domain.excursion.ExcursionReport
import it.franco.meteo.domain.excursion.ExcursionRiskEngine
import it.franco.meteo.domain.excursion.ExcursionTarget
import it.franco.meteo.domain.excursion.GpxPoint
import it.franco.meteo.domain.excursion.GpxProfileEngine
import it.franco.meteo.domain.excursion.GpxSummary
import it.franco.meteo.domain.excursion.MountainDailyMeta
import it.franco.meteo.domain.excursion.MountainHourlyConsensus
import it.franco.meteo.domain.excursion.MultiDayProfileConfig
import it.franco.meteo.domain.excursion.NearestSnowStation
import it.franco.meteo.domain.excursion.SavedExcursionRoute
import it.franco.meteo.domain.model.CurrentWeather
import it.franco.meteo.domain.model.ObservedStationReading
import it.franco.meteo.domain.model.PressureTrend
import it.franco.meteo.domain.model.SavedLocation
import it.franco.meteo.domain.model.WeatherBundle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.Locale

data class ExcursionRawBundle(
    val targetKey: String,
    val primaryHourly: List<MountainHourlyConsensus>,
    val dailyMetaByDate: Map<String, MountainDailyMeta>,
    val anchorSeries: List<AnchorForecastSeries>,
    val officialBulletin: AvalancheBulletin?,
    val regionalAlert: EmiliaRomagnaAlertSummary?,
    val nearestSnowStation: NearestSnowStation?,
    val observedStation: ObservedStationReading?,
    val fetchedAtEpochMs: Long
)

class WeatherRepository(context: Context) {

    private val db = AppDatabase.getInstance(context)
    private val locationDao = db.locationDao()
    private val cacheDao = db.weatherCacheDao()
    private val savedRouteDao = db.savedRouteDao()
    private val gson = Gson()

    private val openMeteo = OpenMeteoClient()
    private val metNorway = MetNorwayClient()
    private val airQuality = AirQualityClient()
    private val alertsClient = AlertsClient()
    private val erAlertsClient = EmiliaRomagnaAlertsClient()
    private val arpaeStationClient = ArpaeStationClient()
    private val geocodingClient = GeocodingClient()
    private val placeSearchClient = PlaceSearchClient()
    private val mountainClient = MountainForecastClient()
    private val avalancheClient = AvalancheClient()

    private val cacheTtlMs = 20 * 60 * 1000L

    fun observeLocations(): Flow<List<SavedLocation>> =
        locationDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeSavedRoutes(): Flow<List<SavedExcursionRoute>> =
        savedRouteDao.observeAll().map { list ->
            list.mapNotNull { entity ->
                runCatching {
                    val rawTrack = gson.fromJson(entity.routeJson, GpxSummary::class.java)
                    val track = rawTrack.copy(
                        profilePoints = runCatching { rawTrack.profilePoints.toList() }.getOrDefault(emptyList()),
                        waypoints = runCatching { rawTrack.waypoints.toList() }.getOrDefault(emptyList()),
                        stages = runCatching { rawTrack.stages.toList() }.getOrDefault(emptyList())
                    )
                    val act = runCatching { ExcursionActivity.valueOf(entity.activityName) }
                        .getOrDefault(ExcursionActivity.TREKKING)
                    SavedExcursionRoute(
                        id = entity.id,
                        name = entity.name,
                        region = entity.region,
                        activity = act,
                        gpxTrack = track,
                        createdAtEpochMs = entity.createdAtEpochMs
                    )
                }.getOrNull()
            }
        }

    suspend fun saveExcursionRoute(route: SavedExcursionRoute): Long = withContext(Dispatchers.IO) {
        savedRouteDao.upsert(
            SavedExcursionRouteEntity(
                id = route.id,
                name = route.name,
                region = route.region,
                activityName = route.activity.name,
                routeJson = gson.toJson(route.gpxTrack),
                createdAtEpochMs = route.createdAtEpochMs
            )
        )
    }

    suspend fun deleteSavedRoute(id: Long) = withContext(Dispatchers.IO) {
        savedRouteDao.deleteById(id)
    }

    suspend fun ensureDefaultLocation(): SavedLocation {
        val existing = locationDao.getAll()
        if (existing.isNotEmpty()) return existing.first().toDomain()

        val bologna = FavoriteLocationEntity(
            name = "Bologna",
            region = "Emilia-Romagna",
            country = "Italia",
            latitude = 44.4949,
            longitude = 11.3426,
            isCurrentGps = false,
            isDefault = true,
            sortOrder = 0
        )
        val id = locationDao.insert(bologna)
        return bologna.copy(id = id).toDomain()
    }

    suspend fun upsertGpsLocation(location: SavedLocation): SavedLocation {
        locationDao.clearGpsLocation()
        val entity = location.toEntity().copy(id = 0L, isCurrentGps = true, sortOrder = -1)
        val id = locationDao.insert(entity)
        return entity.copy(id = id).toDomain()
    }

    suspend fun addFavorite(location: SavedLocation): SavedLocation {
        val entity = location.toEntity().copy(id = 0L, isCurrentGps = false)
        val id = locationDao.insert(entity)
        return entity.copy(id = id).toDomain()
    }

    suspend fun removeFavorite(id: Long) {
        locationDao.deleteById(id)
    }

    suspend fun searchCities(query: String): List<SavedLocation> =
        geocodingClient.searchCities(query)

    suspend fun getWeather(
        location: SavedLocation,
        forceRefresh: Boolean = false
    ): Result<WeatherBundle> = withContext(Dispatchers.IO) {
        val key = cacheKey(location)
        val cached = cacheDao.getByKey(key)?.let {
            runCatching { gson.fromJson(it.bundleJson, WeatherBundle::class.java) }.getOrNull()
        }

        val now = System.currentTimeMillis()
        if (!forceRefresh &&
            cached != null &&
            cached.airQuality != null &&
            (now - cached.fetchedAtEpochMs) < cacheTtlMs
        ) {
            return@withContext Result.success(cached.copy(isFromCache = true))
        }

        try {
            val fresh = fetchFreshBundle(location)
            cacheDao.upsert(
                WeatherCacheEntity(
                    locationKey = key,
                    bundleJson = gson.toJson(fresh),
                    fetchedAtEpochMs = fresh.fetchedAtEpochMs
                )
            )
            Result.success(fresh)
        } catch (e: Exception) {
            if (cached != null) {
                Result.success(cached.copy(isFromCache = true))
            } else {
                Result.failure(e)
            }
        }
    }

    suspend fun getLatestCachedBundle(): WeatherBundle? = withContext(Dispatchers.IO) {
        cacheDao.getLatest()?.let {
            runCatching { gson.fromJson(it.bundleJson, WeatherBundle::class.java) }.getOrNull()
        }
    }

    suspend fun searchExcursionPlaces(query: String): List<SavedLocation> =
        placeSearchClient.searchPlaces(query)

    suspend fun fetchExcursionRawBundle(target: ExcursionTarget): Result<ExcursionRawBundle> =
        withContext(Dispatchers.IO) {
            try {
                coroutineScope {
                    val profilePts = target.gpxTrack?.profilePoints.orEmpty()
                    val queryPts = if (profilePts.size >= 2) {
                        GpxProfileEngine.selectAnchorPoints(profilePts, maxAnchors = 6)
                    } else {
                        listOf(GpxPoint(target.latitude, target.longitude, target.peakElevationM))
                    }

                    val batchDeferred = async { mountainClient.fetchBatchPoints(queryPts) }
                    val avalancheDeferred = async {
                        avalancheClient.fetchBulletin(
                            lat = target.latitude,
                            lon = target.longitude,
                            regionHint = target.region.ifBlank { target.name },
                            peakElevationM = target.peakElevationM
                        )
                    }
                    val snowStationDeferred = async {
                        avalancheClient.fetchNearestStation(
                            lat = target.latitude,
                            lon = target.longitude,
                            regionHint = target.region.ifBlank { target.name }
                        )
                    }
                    val erAlertDeferred = async {
                        erAlertsClient.fetchAlertSummary(
                            lat = target.latitude,
                            lon = target.longitude,
                            regionHint = target.region.ifBlank { target.name },
                            elevationM = target.peakElevationM
                        )
                    }
                    val stationDeferred = async {
                        arpaeStationClient.fetchNearestReading(
                            lat = target.latitude,
                            lon = target.longitude,
                            regionHint = target.region.ifBlank { target.name }
                        )
                    }

                    val payloads = batchDeferred.await()
                    val anchorSeries = queryPts.zip(payloads) { pt, payload ->
                        AnchorForecastSeries(pt, ExcursionConsensusEngine.merge(payload.hourlyByTime))
                    }
                    val peakAnchor = anchorSeries.maxByOrNull { it.anchor.elevationM } ?: anchorSeries.first()
                    val primaryMeta = payloads.firstOrNull()?.dailyMetaByDate.orEmpty()

                    Result.success(
                        ExcursionRawBundle(
                            targetKey = excursionCacheKey(target),
                            primaryHourly = peakAnchor.hourly,
                            dailyMetaByDate = primaryMeta,
                            anchorSeries = anchorSeries,
                            officialBulletin = avalancheDeferred.await(),
                            regionalAlert = erAlertDeferred.await(),
                            nearestSnowStation = snowStationDeferred.await(),
                            observedStation = stationDeferred.await(),
                            fetchedAtEpochMs = System.currentTimeMillis()
                        )
                    )
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun buildExcursionReportFromRaw(
        raw: ExcursionRawBundle,
        target: ExcursionTarget,
        activity: ExcursionActivity,
        selectedDateIso: String? = null,
        departureHour: Int = 8,
        paceMultiplier: Double = 1.0,
        customAvgSpeedKmh: Double? = null,
        departureMinutes: Int? = null
    ): ExcursionReport {
        val effectiveDepartureMin = (departureMinutes ?: (departureHour * 60)).coerceIn(0, 1439)
        val anchorDateIso = raw.primaryHourly
            .firstOrNull { it.epochMs >= raw.fetchedAtEpochMs - 3_600_000L }
            ?.timeIso?.take(10)
            ?: raw.primaryHourly.firstOrNull()?.timeIso?.take(10)
            ?: LocalDate.now().toString()
        val effectiveDateIso = selectedDateIso ?: anchorDateIso
        val profilePts = target.gpxTrack?.profilePoints.orEmpty()
        val stages = target.gpxTrack?.stages.orEmpty()
        val (_, past72hMm) = ExcursionConsensusEngine.computePastRainMm(raw.primaryHourly, anchorDateIso)
        val sunsetMin = ExcursionExtendedRiskCalculators.parseIsoTimeToMinutes(raw.dailyMetaByDate[effectiveDateIso]?.sunsetIso)

        val multiDayResult = if (profilePts.size >= 2 && raw.anchorSeries.isNotEmpty() && stages.isNotEmpty()) {
            GpxProfileEngine.evaluateMultiDayProfile(
                MultiDayProfileConfig(
                    points = profilePts,
                    stages = stages,
                    anchors = raw.anchorSeries,
                    dailyMetaByDate = raw.dailyMetaByDate,
                    paceMultiplier = paceMultiplier,
                    globalCustomAvgSpeedKmh = customAvgSpeedKmh,
                    activity = activity,
                    pastRain72hMm = past72hMm
                )
            )
        } else {
            null
        }

        val (gpxEvals, gpxCriticals) = when {
            multiDayResult != null -> multiDayResult.evaluations to multiDayResult.criticalPoints
            profilePts.size >= 2 && raw.anchorSeries.isNotEmpty() -> GpxProfileEngine.evaluateContinuousProfile(
                points = profilePts,
                anchors = raw.anchorSeries,
                targetDateIso = effectiveDateIso,
                departureHour = effectiveDepartureMin / 60,
                paceMultiplier = paceMultiplier,
                activity = activity,
                pastRain72hMm = past72hMm,
                sunsetMinutesFromMidnight = sunsetMin,
                customAvgSpeedKmh = customAvgSpeedKmh,
                departureMinutes = effectiveDepartureMin
            )
            else -> emptyList<it.franco.meteo.domain.excursion.GpxPointEvaluation>() to emptyList()
        }
        val durationMin = when {
            multiDayResult != null -> multiDayResult.totalDurationMin
            profilePts.size >= 2 -> GpxProfileEngine.estimateDurationMin(profilePts, activity, paceMultiplier, customAvgSpeedKmh)
            else -> 0
        }

        val ctx = ExcursionAnalysisContext(
            selectedDateIso = effectiveDateIso,
            departureHour = effectiveDepartureMin / 60,
            departureMinutes = effectiveDepartureMin,
            paceMultiplier = paceMultiplier,
            customAvgSpeedKmh = customAvgSpeedKmh,
            stages = stages,
            stageSummaries = multiDayResult?.stageSummaries.orEmpty(),
            dailyMetaByDate = raw.dailyMetaByDate,
            regionalAlert = raw.regionalAlert,
            nearestSnowStation = raw.nearestSnowStation,
            gpxEvaluations = gpxEvals,
            gpxCriticalPoints = gpxCriticals,
            estimatedDurationMin = durationMin,
            observedStation = raw.observedStation
        )
        return ExcursionRiskEngine.buildReport(
            target = target,
            activity = activity,
            hourly = raw.primaryHourly,
            officialBulletin = raw.officialBulletin,
            nowEpochMs = raw.fetchedAtEpochMs,
            context = ctx
        )
    }

    suspend fun getExcursionReport(
        target: ExcursionTarget,
        activity: ExcursionActivity
    ): Result<ExcursionReport> =
        fetchExcursionRawBundle(target).map { raw ->
            buildExcursionReportFromRaw(raw, target, activity)
        }

    fun excursionCacheKey(target: ExcursionTarget): String {
        val gpxTag = target.gpxTrack?.let { "_${it.name}_${it.profilePoints.size}" } ?: ""
        return String.format(Locale.US, "%.3f_%.3f_%d%s", target.latitude, target.longitude, target.peakElevationM, gpxTag)
    }

    private suspend fun fetchFreshBundle(location: SavedLocation): WeatherBundle = coroutineScope {
        val openMeteoDeferred = async { openMeteo.fetchMultiModelForecast(location.latitude, location.longitude) }
        val metNorwayDeferred = async { metNorway.fetchHourlySamples(location.latitude, location.longitude) }
        val airQualityDeferred = async { airQuality.fetchAirQuality(location.latitude, location.longitude) }
        val alertsDeferred = async { alertsClient.fetchItalyAlerts(location.region.ifBlank { null }) }
        val erAlertsDeferred = async {
            erAlertsClient.fetchAlertSummary(location.latitude, location.longitude, location.region, location.elevationM)
        }
        val stationDeferred = async {
            arpaeStationClient.fetchNearestReading(location.latitude, location.longitude, location.region)
        }

        val omResult = openMeteoDeferred.await()
        val mnSamples = metNorwayDeferred.await()
        val aqData = airQualityDeferred.await()
        val meteoAlarmAlerts = alertsDeferred.await()
        val erSummary = erAlertsDeferred.await()
        val observedStation = stationDeferred.await()
        val erWeatherAlerts = erSummary?.let { erAlertsClient.toWeatherAlerts(it) }.orEmpty()
        val alerts = (erWeatherAlerts + meteoAlarmAlerts).distinctBy { it.id }

        val mergedHourlyMap = linkedMapOf<String, MutableList<ModelHourlySample>>()
        for ((timeIso, list) in omResult.hourlyByTime) {
            mergedHourlyMap.getOrPut(timeIso) { mutableListOf() }.addAll(list)
        }
        for (sample in mnSamples) {
            mergedHourlyMap[sample.timeIso]?.add(sample)
        }

        val hourly = ConsensusEngine.mergeHourly(mergedHourlyMap)
        val daily = ConsensusEngine.mergeDaily(omResult.dailyByDate, hourly)
        val nowMs = System.currentTimeMillis()
        val currentHour = hourly.minByOrNull { kotlin.math.abs(it.epochMs - nowMs) }
            ?: hourly.firstOrNull()
            ?: error("Nessun dato orario disponibile")

        val nextHour = hourly.getOrNull(hourly.indexOf(currentHour) + 1)
        val pressureTrend = when {
            nextHour == null -> PressureTrend.STEADY
            nextHour.pressureHpa - currentHour.pressureHpa >= 1.0 -> PressureTrend.RISING
            currentHour.pressureHpa - nextHour.pressureHpa >= 1.0 -> PressureTrend.FALLING
            else -> PressureTrend.STEADY
        }

        val current = CurrentWeather(
            temperatureC = currentHour.temperatureC,
            apparentTemperatureC = currentHour.apparentTemperatureC,
            weatherCode = currentHour.weatherCode,
            isDay = currentHour.isDay,
            precipitationProbability = currentHour.precipitationProbability,
            precipitationMm = currentHour.precipitationMm,
            snowfallCm = currentHour.snowfallCm,
            windSpeedKmh = currentHour.windSpeedKmh,
            windGustsKmh = currentHour.windGustsKmh,
            windDirectionDeg = currentHour.windDirectionDeg,
            windSpeed80mKmh = currentHour.windSpeed80mKmh,
            windDirection80mDeg = currentHour.windDirection80mDeg,
            humidityPercent = currentHour.humidityPercent,
            dewPointC = currentHour.dewPointC ?: (currentHour.temperatureC - ((100 - currentHour.humidityPercent) / 5.0)),
            pressureHpa = currentHour.pressureHpa,
            pressureTrend = pressureTrend,
            uvIndex = aqData?.uvIndexCurrent ?: currentHour.uvIndex,
            cloudCoverPercent = currentHour.cloudCoverPercent,
            updatedAtEpochMs = nowMs,
            activeModelCount = currentHour.activeModelCount,
            tempSpreadC = currentHour.tempSpreadC
        )

        WeatherBundle(
            location = location,
            current = current,
            hourly = hourly,
            daily = daily,
            airQuality = aqData,
            alerts = alerts,
            fetchedAtEpochMs = nowMs,
            isFromCache = false,
            observedStation = observedStation
        )
    }

    private fun cacheKey(loc: SavedLocation): String =
        String.format(Locale.US, "%.2f_%.2f", loc.latitude, loc.longitude)

    private fun FavoriteLocationEntity.toDomain() = SavedLocation(
        id = id,
        name = name,
        region = region,
        country = country,
        latitude = latitude,
        longitude = longitude,
        isCurrentGps = isCurrentGps,
        isDefault = isDefault,
        sortOrder = sortOrder
    )

    private fun SavedLocation.toEntity() = FavoriteLocationEntity(
        id = id,
        name = name,
        region = region,
        country = country,
        latitude = latitude,
        longitude = longitude,
        isCurrentGps = isCurrentGps,
        isDefault = isDefault,
        sortOrder = sortOrder
    )
}
