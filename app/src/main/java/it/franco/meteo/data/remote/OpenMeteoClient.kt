package it.franco.meteo.data.remote

import it.franco.meteo.domain.consensus.ModelDailySample
import it.franco.meteo.domain.consensus.ModelHourlySample
import it.franco.meteo.domain.model.WindGridPoint
import it.franco.meteo.domain.model.WindGridSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

data class OpenMeteoMultiModelResult(
    val hourlyByTime: Map<String, List<ModelHourlySample>>,
    val dailyByDate: Map<String, List<ModelDailySample>>
)

class OpenMeteoClient(
    private val client: OkHttpClient = HttpClientProvider.client
) {
    private val models = listOf(
        "ecmwf_ifs025",
        "icon_eu",
        "meteofrance_arome_france_hd",
        "gfs_seamless"
    )

    suspend fun fetchMultiModelForecast(lat: Double, lon: Double): OpenMeteoMultiModelResult =
        withContext(Dispatchers.IO) {
            val url = "https://api.open-meteo.com/v1/forecast" +
                "?latitude=${formatCoord(lat)}&longitude=${formatCoord(lon)}" +
                "&hourly=temperature_2m,apparent_temperature,relative_humidity_2m," +
                "dew_point_2m,precipitation_probability,precipitation,snowfall,weather_code," +
                "pressure_msl,cloud_cover,wind_speed_10m,wind_direction_10m,wind_gusts_10m,uv_index,is_day" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset," +
                "uv_index_max,precipitation_sum,snowfall_sum,precipitation_probability_max," +
                "wind_speed_10m_max,wind_gusts_10m_max,wind_direction_10m_dominant" +
                "&models=${models.joinToString(",")}&timezone=auto&forecast_days=10"

            val request = Request.Builder().url(url).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("Open-Meteo HTTP ${response.code}")
                }
                val body = response.body?.string() ?: error("Empty Open-Meteo response")
                parseMultiModelJson(body)
            }
        }

    suspend fun fetchWindGrid(
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double
    ): List<WindGridSnapshot> = withContext(Dispatchers.IO) {
        val gridSize = 5
        val lats = mutableListOf<Double>()
        val lons = mutableListOf<Double>()
        val latStep = (maxLat - minLat).coerceAtLeast(0.4) / (gridSize - 1)
        val lonStep = (maxLon - minLon).coerceAtLeast(0.4) / (gridSize - 1)

        for (i in 0 until gridSize) {
            for (j in 0 until gridSize) {
                lats.add(minLat + i * latStep)
                lons.add(minLon + j * lonStep)
            }
        }

        val latParam = lats.joinToString(",") { formatCoord(it) }
        val lonParam = lons.joinToString(",") { formatCoord(it) }
        val url = "https://api.open-meteo.com/v1/forecast" +
            "?latitude=$latParam&longitude=$lonParam" +
            "&hourly=wind_speed_10m,wind_direction_10m,wind_gusts_10m" +
            "&forecast_days=2&timezone=auto"

        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use emptyList()
            val body = response.body?.string() ?: return@use emptyList()
            parseWindGridJson(body)
        }
    }

    internal fun parseMultiModelJson(jsonStr: String): OpenMeteoMultiModelResult {
        val root = JSONObject(jsonStr)
        val hourlyObj = root.optJSONObject("hourly")
        val dailyObj = root.optJSONObject("daily")

        val hourlyByTime = linkedMapOf<String, MutableList<ModelHourlySample>>()
        if (hourlyObj != null) {
            val times = hourlyObj.optJSONArray("time") ?: JSONArray()
            for (i in 0 until times.length()) {
                val timeIso = times.getString(i)
                val epochMs = parseIsoToEpochMs(timeIso)
                val list = hourlyByTime.getOrPut(timeIso) { mutableListOf() }

                for (model in models) {
                    val temp = hourlyObj.optDoubleAt("temperature_2m_$model", i)
                    val precip = hourlyObj.optDoubleAt("precipitation_$model", i)
                    if (temp == null && precip == null) continue

                    list.add(
                        ModelHourlySample(
                            modelId = model,
                            timeIso = timeIso,
                            epochMs = epochMs,
                            temperatureC = temp,
                            apparentTemperatureC = hourlyObj.optDoubleAt("apparent_temperature_$model", i),
                            weatherCode = hourlyObj.optIntAt("weather_code_$model", i),
                            isDay = hourlyObj.optIntAt("is_day_$model", i)?.let { it == 1 },
                            precipitationProbability = hourlyObj.optIntAt("precipitation_probability_$model", i),
                            precipitationMm = precip,
                            snowfallCm = hourlyObj.optDoubleAt("snowfall_$model", i),
                            windSpeedKmh = hourlyObj.optDoubleAt("wind_speed_10m_$model", i),
                            windGustsKmh = hourlyObj.optDoubleAt("wind_gusts_10m_$model", i),
                            windDirectionDeg = hourlyObj.optIntAt("wind_direction_10m_$model", i),
                            humidityPercent = hourlyObj.optIntAt("relative_humidity_2m_$model", i),
                            dewPointC = hourlyObj.optDoubleAt("dew_point_2m_$model", i),
                            pressureHpa = hourlyObj.optDoubleAt("pressure_msl_$model", i),
                            uvIndex = hourlyObj.optDoubleAt("uv_index_$model", i),
                            cloudCoverPercent = hourlyObj.optIntAt("cloud_cover_$model", i)
                        )
                    )
                }
            }
        }

        val dailyByDate = linkedMapOf<String, MutableList<ModelDailySample>>()
        if (dailyObj != null) {
            val dates = dailyObj.optJSONArray("time") ?: JSONArray()
            for (i in 0 until dates.length()) {
                val dateIso = dates.getString(i)
                val list = dailyByDate.getOrPut(dateIso) { mutableListOf() }

                for (model in models) {
                    val minT = dailyObj.optDoubleAt("temperature_2m_min_$model", i)
                    val maxT = dailyObj.optDoubleAt("temperature_2m_max_$model", i)
                    if (minT == null && maxT == null) continue

                    list.add(
                        ModelDailySample(
                            modelId = model,
                            dateIso = dateIso,
                            weatherCode = dailyObj.optIntAt("weather_code_$model", i),
                            tempMinC = minT,
                            tempMaxC = maxT,
                            precipitationProbabilityMax = dailyObj.optIntAt("precipitation_probability_max_$model", i),
                            precipitationSumMm = dailyObj.optDoubleAt("precipitation_sum_$model", i),
                            snowfallSumCm = dailyObj.optDoubleAt("snowfall_sum_$model", i),
                            windSpeedMaxKmh = dailyObj.optDoubleAt("wind_speed_10m_max_$model", i),
                            windGustsMaxKmh = dailyObj.optDoubleAt("wind_gusts_10m_max_$model", i),
                            windDirectionDominantDeg = dailyObj.optIntAt("wind_direction_10m_dominant_$model", i),
                            uvIndexMax = dailyObj.optDoubleAt("uv_index_max_$model", i),
                            sunriseIso = dailyObj.optStringAt("sunrise_$model", i),
                            sunsetIso = dailyObj.optStringAt("sunset_$model", i)
                        )
                    )
                }
            }
        }

        return OpenMeteoMultiModelResult(hourlyByTime, dailyByDate)
    }

    internal fun parseWindGridJson(jsonStr: String): List<WindGridSnapshot> {
        val trimmed = jsonStr.trim()
        val array = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            JSONArray().apply { put(JSONObject(trimmed)) }
        }
        if (array.length() == 0) return emptyList()

        val firstHourly = array.getJSONObject(0).optJSONObject("hourly") ?: return emptyList()
        val times = firstHourly.optJSONArray("time") ?: return emptyList()
        val maxHours = minOf(times.length(), 48)

        val snapshots = mutableListOf<WindGridSnapshot>()
        for (h in 0 until maxHours step 3) {
            val timeStr = times.getString(h)
            val label = if (timeStr.length >= 16) timeStr.substring(11, 16) else timeStr
            val points = mutableListOf<WindGridPoint>()

            for (p in 0 until array.length()) {
                val item = array.getJSONObject(p)
                val lat = item.optDouble("latitude", Double.NaN)
                val lon = item.optDouble("longitude", Double.NaN)
                val hourly = item.optJSONObject("hourly") ?: continue
                val speed = hourly.optDoubleAt("wind_speed_10m", h) ?: continue
                val dir = hourly.optIntAt("wind_direction_10m", h) ?: 0
                val gusts = hourly.optDoubleAt("wind_gusts_10m", h) ?: speed
                if (!lat.isNaN() && !lon.isNaN()) {
                    points.add(WindGridPoint(lat, lon, speed, gusts, dir))
                }
            }

            if (points.isNotEmpty()) {
                snapshots.add(
                    WindGridSnapshot(
                        hourLabel = label,
                        offsetHours = h,
                        points = points
                    )
                )
            }
        }
        return snapshots
    }

    private fun JSONObject.optDoubleAt(key: String, index: Int): Double? {
        val arr = optJSONArray(key) ?: return null
        if (index >= arr.length() || arr.isNull(index)) return null
        val v = arr.optDouble(index, Double.NaN)
        return if (v.isNaN()) null else v
    }

    private fun JSONObject.optIntAt(key: String, index: Int): Int? =
        optDoubleAt(key, index)?.roundToInt()

    private fun JSONObject.optStringAt(key: String, index: Int): String? {
        val arr = optJSONArray(key) ?: return null
        if (index >= arr.length() || arr.isNull(index)) return null
        return arr.optString(index, "").takeIf { it.isNotBlank() }
    }

    private fun formatCoord(v: Double): String = String.format(Locale.US, "%.4f", v)

    private fun parseIsoToEpochMs(iso: String): Long {
        return try {
            val ldt = LocalDateTime.parse(iso, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
            ldt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        } catch (_: Exception) {
            System.currentTimeMillis()
        }
    }
}
