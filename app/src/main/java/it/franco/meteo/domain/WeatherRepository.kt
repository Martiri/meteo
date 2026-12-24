package it.franco.meteo.domain

import android.content.Context
import com.google.gson.Gson
import it.franco.meteo.data.local.AppDatabase
import it.franco.meteo.data.local.FavoriteLocationEntity
import it.franco.meteo.data.local.WeatherCacheEntity
import it.franco.meteo.data.remote.AirQualityClient
import it.franco.meteo.data.remote.AlertsClient
import it.franco.meteo.data.remote.AvalancheClient
import it.franco.meteo.data.remote.GeocodingClient
import it.franco.meteo.data.remote.MetNorwayClient
import it.franco.meteo.data.remote.MountainForecastClient
import it.franco.meteo.data.remote.OpenMeteoClient
import it.franco.meteo.data.remote.PlaceSearchClient
import it.franco.meteo.domain.consensus.ConsensusEngine
import it.franco.meteo.domain.consensus.ModelHourlySample
import it.franco.meteo.domain.excursion.ExcursionActivity
import it.franco.meteo.domain.excursion.ExcursionConsensusEngine
import it.franco.meteo.domain.excursion.ExcursionReport
import it.franco.meteo.domain.excursion.ExcursionRiskEngine
import it.franco.meteo.domain.excursion.ExcursionTarget
import it.franco.meteo.domain.model.CurrentWeather
import it.franco.meteo.domain.model.PressureTrend
import it.franco.meteo.domain.model.SavedLocation
import it.franco.meteo.domain.model.WeatherBundle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.Locale

class WeatherRepository(context: Context) {

    private val db = AppDatabase.getInstance(context)
    private val locationDao = db.locationDao()
    private val cacheDao = db.weatherCacheDao()
    private val gson = Gson()

    private val openMeteo = OpenMeteoClient()
    private val metNorway = MetNorwayClient()
    private val airQuality = AirQualityClient()
    private val alertsClient = AlertsClient()
    private val geocodingClient = GeocodingClient()
    private val placeSearchClient = PlaceSearchClient()
    private val mountainClient = MountainForecastClient()
    private val avalancheClient = AvalancheClient()

    private val cacheTtlMs = 20 * 60 * 1000L

    fun observeLocations(): Flow<List<SavedLocation>> =
        locationDao.observeAll().map { list -> list.map { it.toDomain() } }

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

    suspend fun getExcursionReport(
        target: ExcursionTarget,
        activity: ExcursionActivity
    ): Result<ExcursionReport> = withContext(Dispatchers.IO) {
        try {
            coroutineScope {
                val mountainDeferred = async {
                    mountainClient.fetchMountainSamples(
                        lat = target.latitude,
                        lon = target.longitude,
                        elevationM = target.peakElevationM
                    )
                }
                val avalancheDeferred = async {
                    avalancheClient.fetchBulletin(
                        lat = target.latitude,
                        lon = target.longitude,
                        regionHint = target.region.ifBlank { target.name },
                        peakElevationM = target.peakElevationM
                    )
                }
                val hourly = ExcursionConsensusEngine.merge(mountainDeferred.await())
                val bulletin = avalancheDeferred.await()
                Result.success(
                    ExcursionRiskEngine.buildReport(
                        target = target,
                        activity = activity,
                        hourly = hourly,
                        officialBulletin = bulletin
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun fetchFreshBundle(location: SavedLocation): WeatherBundle = coroutineScope {
        val openMeteoDeferred = async { openMeteo.fetchMultiModelForecast(location.latitude, location.longitude) }
        val metNorwayDeferred = async { metNorway.fetchHourlySamples(location.latitude, location.longitude) }
        val airQualityDeferred = async { airQuality.fetchAirQuality(location.latitude, location.longitude) }
        val alertsDeferred = async { alertsClient.fetchItalyAlerts(location.region.ifBlank { null }) }

        val omResult = openMeteoDeferred.await()
        val mnSamples = metNorwayDeferred.await()
        val aqData = airQualityDeferred.await()
        val alerts = alertsDeferred.await()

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
            dewPointC = currentHour.temperatureC - ((100 - currentHour.humidityPercent) / 5.0),
            pressureHpa = currentHour.pressureHpa,
            pressureTrend = pressureTrend,
            uvIndex = aqData?.uvIndexCurrent ?: currentHour.uvIndex,
            cloudCoverPercent = 0,
            updatedAtEpochMs = nowMs
        )

        WeatherBundle(
            location = location,
            current = current,
            hourly = hourly,
            daily = daily,
            airQuality = aqData,
            alerts = alerts,
            fetchedAtEpochMs = nowMs,
            isFromCache = false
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
