package it.franco.meteo.data.remote

import it.franco.meteo.domain.model.AirQualityData
import it.franco.meteo.domain.model.HourlyUvPoint
import it.franco.meteo.domain.model.PollenLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

class AirQualityClient(
    private val client: OkHttpClient = HttpClientProvider.client
) {
    suspend fun fetchAirQuality(lat: Double, lon: Double): AirQualityData? =
        withContext(Dispatchers.IO) {
            try {
                val url = "https://air-quality-api.open-meteo.com/v1/air-quality" +
                    "?latitude=${String.format(Locale.US, "%.4f", lat)}" +
                    "&longitude=${String.format(Locale.US, "%.4f", lon)}" +
                    "&hourly=european_aqi,pm2_5,pm10,nitrogen_dioxide,ozone,uv_index," +
                    "alder_pollen,birch_pollen,grass_pollen,mugwort_pollen,olive_pollen,ragweed_pollen" +
                    "&timezone=auto&forecast_days=2"

                val request = Request.Builder().url(url).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val body = response.body?.string() ?: return@use null
                    parseAirQualityJson(body)
                }
            } catch (_: Exception) {
                null
            }
        }

    internal fun parseAirQualityJson(
        jsonStr: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ): AirQualityData? {
        val root = JSONObject(jsonStr)
        val hourly = root.optJSONObject("hourly") ?: return null
        val times = hourly.optJSONArray("time") ?: return null
        if (times.length() == 0) return null

        val idx = findClosestHourIndex(times, nowEpochMs)
        val aqi = hourly.optDoubleAt("european_aqi", idx)?.roundToInt() ?: 0
        val pm25 = hourly.optDoubleAt("pm2_5", idx) ?: 0.0
        val pm10 = hourly.optDoubleAt("pm10", idx) ?: 0.0
        val no2 = hourly.optDoubleAt("nitrogen_dioxide", idx) ?: 0.0
        val ozone = hourly.optDoubleAt("ozone", idx) ?: 0.0
        val uvNow = hourly.optDoubleAt("uv_index", idx) ?: 0.0

        val uvPoints = mutableListOf<HourlyUvPoint>()
        val limit = minOf(times.length(), idx + 24)
        for (i in idx until limit) {
            val t = times.getString(i)
            val hourLabel = if (t.length >= 16) t.substring(11, 16) else t
            val uv = hourly.optDoubleAt("uv_index", i) ?: 0.0
            uvPoints.add(HourlyUvPoint(t, hourLabel, uv))
        }

        val pollenKeys = listOf(
            "grass_pollen" to "Graminacee",
            "birch_pollen" to "Betulla",
            "olive_pollen" to "Olivo",
            "alder_pollen" to "Ontano",
            "mugwort_pollen" to "Artemisia",
            "ragweed_pollen" to "Ambrosia"
        )
        val pollens = pollenKeys.mapNotNull { (key, label) ->
            val v = hourly.optDoubleAt(key, idx)
            if (v != null && v > 0.0) PollenLevel(label, v) else null
        }

        return AirQualityData(
            europeanAqi = aqi,
            pm25 = pm25,
            pm10 = pm10,
            no2 = no2,
            ozone = ozone,
            uvIndexCurrent = uvNow,
            hourlyUv = uvPoints,
            pollens = pollens
        )
    }

    private fun findClosestHourIndex(times: org.json.JSONArray, nowEpochMs: Long): Int {
        var bestIdx = 0
        var bestDiff = Long.MAX_VALUE
        val zone = ZoneId.systemDefault()
        for (i in 0 until times.length()) {
            val raw = times.optString(i, "")
            val epochMs = try {
                LocalDateTime.parse(raw, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                    .atZone(zone)
                    .toInstant()
                    .toEpochMilli()
            } catch (_: Exception) {
                continue
            }
            val diff = abs(epochMs - nowEpochMs)
            if (diff < bestDiff) {
                bestDiff = diff
                bestIdx = i
            }
        }
        return bestIdx
    }

    private fun JSONObject.optDoubleAt(key: String, index: Int): Double? {
        val arr = optJSONArray(key) ?: return null
        if (index >= arr.length() || arr.isNull(index)) return null
        val v = arr.optDouble(index, Double.NaN)
        return if (v.isNaN()) null else v
    }
}
