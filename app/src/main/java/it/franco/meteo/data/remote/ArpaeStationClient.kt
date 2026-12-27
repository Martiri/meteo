package it.franco.meteo.data.remote

import it.franco.meteo.domain.model.ObservedStationReading
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

class ArpaeStationClient(
    private val client: OkHttpClient = HttpClientProvider.client
) {
    private data class CachedSnapshot(
        val tempJson: String?,
        val rhJson: String?,
        val rainJson: String?,
        val windJson: String?,
        val fetchedAtMs: Long
    )

    private data class SensorEntry(
        val name: String,
        val lat: Double,
        val lon: Double,
        val value: Double,
        val distanceKm: Double,
        val timestampMs: Long
    )

    private val snapshotCache = ConcurrentHashMap<String, CachedSnapshot>()
    private val cacheTtlMs = 15 * 60 * 1000L

    suspend fun fetchNearestReading(
        lat: Double,
        lon: Double,
        regionHint: String? = null,
        maxDistanceKm: Double = 30.0
    ): ObservedStationReading? = withContext(Dispatchers.IO) {
        if (!isEmiliaRomagna(lat, lon, regionHint)) return@withContext null
        val snap = getSnapshot() ?: return@withContext null
        parseNearestReading(
            tempJson = snap.tempJson,
            rhJson = snap.rhJson,
            rainJson = snap.rainJson,
            windJson = snap.windJson,
            targetLat = lat,
            targetLon = lon,
            maxDistanceKm = maxDistanceKm
        )
    }

    private fun getSnapshot(): CachedSnapshot? {
        val now = System.currentTimeMillis()
        snapshotCache[CACHE_KEY]?.takeIf { now - it.fetchedAtMs < cacheTtlMs }?.let { return it }

        val slotPrimary = ((now / 1_800_000L) * 1_800_000L) - 3_600_000L
        var tempJson = fetchSensor(VAR_TEMP, slotPrimary)
        val hasValues = tempJson?.let { countNonNullValues(it) > 0 } == true
        val activeSlot = if (hasValues) {
            slotPrimary
        } else {
            val slotFallback = slotPrimary - 1_800_000L
            tempJson = fetchSensor(VAR_TEMP, slotFallback)
            slotFallback
        }

        val rhJson = fetchSensor(VAR_RH, activeSlot)
        val rainJson = fetchSensor(VAR_RAIN_1H, activeSlot)
        val windJson = fetchSensor(VAR_WIND, activeSlot)
        if (tempJson == null && rhJson == null && rainJson == null && windJson == null) return null

        val snap = CachedSnapshot(tempJson, rhJson, rainJson, windJson, now)
        snapshotCache[CACHE_KEY] = snap
        return snap
    }

    private fun fetchSensor(variable: String, timeMs: Long): String? = try {
        val url = "$ENDPOINT?variabile=$variable&time=$timeMs"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "MeteoApp/2.2 (Android)")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            resp.body?.string()
        }
    } catch (_: Exception) {
        null
    }

    internal fun parseNearestReading(
        tempJson: String?,
        rhJson: String?,
        rainJson: String?,
        windJson: String?,
        targetLat: Double,
        targetLon: Double,
        maxDistanceKm: Double = 30.0
    ): ObservedStationReading? {
        val nearestTemp = tempJson?.let { findNearest(it, targetLat, targetLon, maxDistanceKm) }
        val nearestRh = rhJson?.let { findNearest(it, targetLat, targetLon, maxDistanceKm) }
        val nearestRain = rainJson?.let { findNearest(it, targetLat, targetLon, maxDistanceKm) }
        val nearestWind = windJson?.let { findNearest(it, targetLat, targetLon, maxDistanceKm) }

        val anchor = nearestTemp ?: nearestWind ?: nearestRh ?: nearestRain ?: return null
        val tempC = nearestTemp?.let { (it.value - 273.15).let { c -> (c * 10.0).roundToInt() / 10.0 } }
        val rh = nearestRh?.value?.roundToInt()?.coerceIn(0, 100)
        val rainMm = nearestRain?.value?.coerceAtLeast(0.0)?.let { (it * 10.0).roundToInt() / 10.0 }
        val windKmh = nearestWind?.value?.coerceAtLeast(0.0)?.let { (it * 3.6 * 10.0).roundToInt() / 10.0 }

        return ObservedStationReading(
            stationName = anchor.name,
            source = "ARPAE ER",
            distanceKm = (anchor.distanceKm * 10.0).roundToInt() / 10.0,
            temperatureC = tempC,
            humidityPercent = rh,
            windSpeedKmh = windKmh,
            rain1hMm = rainMm,
            observedAtEpochMs = anchor.timestampMs
        )
    }

    private fun countNonNullValues(jsonStr: String): Int {
        val arr = runCatching { JSONArray(jsonStr) }.getOrNull() ?: return 0
        var count = 0
        for (i in 1 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            if (!obj.isNull("value")) count++
        }
        return count
    }

    private fun findNearest(
        jsonStr: String,
        targetLat: Double,
        targetLon: Double,
        maxDistanceKm: Double
    ): SensorEntry? {
        val arr = runCatching { JSONArray(jsonStr) }.getOrNull() ?: return null
        val tsMs = arr.optJSONObject(0)?.optString("time", "")?.toLongOrNull()?.takeIf { it > 0L } ?: 0L
        var best: SensorEntry? = null
        var bestDist = Double.MAX_VALUE

        for (i in 1 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            if (obj.isNull("value")) continue
            val value = obj.optDouble("value", Double.NaN)
            if (value.isNaN()) continue
            val latRaw = obj.optString("lat", "").toDoubleOrNull() ?: continue
            val lonRaw = obj.optString("lon", "").toDoubleOrNull() ?: continue
            val lat = latRaw / 100_000.0
            val lon = lonRaw / 100_000.0
            val dist = haversineKm(targetLat, targetLon, lat, lon)
            if (dist <= maxDistanceKm && dist < bestDist) {
                bestDist = dist
                best = SensorEntry(
                    name = obj.optString("nomestaz", "Stazione ARPAE").trim(),
                    lat = lat,
                    lon = lon,
                    value = value,
                    distanceKm = dist,
                    timestampMs = tsMs
                )
            }
        }
        return best
    }

    private fun isEmiliaRomagna(lat: Double, lon: Double, regionHint: String?): Boolean {
        val inBox = lat in 43.72..45.16 && lon in 9.18..12.80
        if (!inBox) return false
        val hint = regionHint?.lowercase().orEmpty()
        if (hint.contains("toscana") || hint.contains("liguria") || hint.contains("marche") || hint.contains("veneto")) {
            return false
        }
        return true
    }

    private fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * r * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    companion object {
        private const val CACHE_KEY = "er_latest"
        private const val ENDPOINT = "https://allertameteo.regione.emilia-romagna.it/o/api/allerta/get-sensor-values-no-time"
        const val VAR_TEMP = "254,0,0/103,2000,-,-/B12101"
        const val VAR_RH = "254,0,0/103,2000,-,-/B13003"
        const val VAR_RAIN_1H = "1,0,3600/1,-,-,-/B13011"
        const val VAR_WIND = "254,0,0/103,10000,-,-/B11002"
    }
}
