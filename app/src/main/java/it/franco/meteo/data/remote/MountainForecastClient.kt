package it.franco.meteo.data.remote

import it.franco.meteo.domain.excursion.GpxPoint
import it.franco.meteo.domain.excursion.MountainDailyMeta
import it.franco.meteo.domain.excursion.MountainModelSample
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

data class MountainPointPayload(
    val hourlyByTime: Map<String, List<MountainModelSample>>,
    val dailyMetaByDate: Map<String, MountainDailyMeta> = emptyMap()
)

class MountainForecastClient(
    private val client: OkHttpClient = HttpClientProvider.client
) {
    val models = listOf(
        "italia_meteo_arpae_icon_2i",
        "meteoswiss_icon_ch1",
        "icon_d2",
        "meteofrance_arome_france_hd",
        "icon_eu",
        "ecmwf_ifs025",
        "gfs_seamless"
    )

    suspend fun fetchMountainSamples(
        lat: Double,
        lon: Double,
        elevationM: Int
    ): Map<String, List<MountainModelSample>> {
        val point = GpxPoint(latitude = lat, longitude = lon, elevationM = elevationM)
        return fetchBatchPoints(listOf(point)).firstOrNull()?.hourlyByTime.orEmpty()
    }

    suspend fun fetchBatchPoints(
        points: List<GpxPoint>
    ): List<MountainPointPayload> = withContext(Dispatchers.IO) {
        if (points.isEmpty()) return@withContext emptyList()
        val lats = points.joinToString(",") { formatCoord(it.latitude) }
        val lons = points.joinToString(",") { formatCoord(it.longitude) }
        val elevs = points.joinToString(",") { it.elevationM.coerceIn(0, 5000).toString() }
        val url = "https://api.open-meteo.com/v1/forecast" +
            "?latitude=$lats&longitude=$lons&elevation=$elevs" +
            "&hourly=temperature_2m,apparent_temperature,relative_humidity_2m,cloud_cover," +
            "precipitation,rain,showers,snowfall,snow_depth,freezing_level_height," +
            "visibility,cape,wind_speed_10m,wind_gusts_10m,wind_direction_10m," +
            "wind_speed_80m,wind_direction_80m,weather_code" +
            "&daily=sunrise,sunset,uv_index_max" +
            "&models=${models.joinToString(",")}&past_days=3&forecast_days=7&timezone=auto"

        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("Open-Meteo mountain HTTP ${response.code}")
            }
            val body = response.body?.string() ?: error("Empty mountain response")
            parseBatchJson(body)
        }
    }

    internal fun parseBatchJson(jsonStr: String): List<MountainPointPayload> {
        val trimmed = jsonStr.trim()
        return if (trimmed.startsWith("[")) {
            val arr = JSONArray(trimmed)
            buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { add(parseSinglePointObject(it)) }
                }
            }
        } else {
            listOf(parseSinglePointObject(JSONObject(trimmed)))
        }
    }

    internal fun parseMountainJson(jsonStr: String): Map<String, List<MountainModelSample>> =
        parseSinglePointObject(JSONObject(jsonStr)).hourlyByTime

    private fun parseSinglePointObject(root: JSONObject): MountainPointPayload {
        val hourlyObj = root.optJSONObject("hourly") ?: return MountainPointPayload(emptyMap())
        val times = hourlyObj.optJSONArray("time") ?: JSONArray()
        val result = linkedMapOf<String, MutableList<MountainModelSample>>()

        for (i in 0 until times.length()) {
            val timeIso = times.getString(i)
            val epochMs = parseIsoToEpochMs(timeIso)
            val samples = result.getOrPut(timeIso) { mutableListOf() }

            for (model in models) {
                val temp = hourlyObj.optDoubleAt("temperature_2m_$model", i)
                val precip = hourlyObj.optDoubleAt("precipitation_$model", i)
                val snow = hourlyObj.optDoubleAt("snowfall_$model", i)
                val cape = hourlyObj.optDoubleAt("cape_$model", i)
                val gust = hourlyObj.optDoubleAt("wind_gusts_10m_$model", i)
                if (temp == null && precip == null && snow == null && cape == null && gust == null) {
                    continue
                }
                samples.add(
                    MountainModelSample(
                        modelId = model,
                        timeIso = timeIso,
                        epochMs = epochMs,
                        temperatureC = temp,
                        apparentTemperatureC = hourlyObj.optDoubleAt("apparent_temperature_$model", i),
                        humidityPercent = hourlyObj.optIntAt("relative_humidity_2m_$model", i),
                        cloudCoverPercent = hourlyObj.optIntAt("cloud_cover_$model", i),
                        precipitationMm = precip,
                        rainMm = hourlyObj.optDoubleAt("rain_$model", i),
                        showersMm = hourlyObj.optDoubleAt("showers_$model", i),
                        snowfallCm = snow,
                        snowDepthM = hourlyObj.optDoubleAt("snow_depth_$model", i),
                        freezingLevelM = hourlyObj.optDoubleAt("freezing_level_height_$model", i),
                        visibilityM = hourlyObj.optDoubleAt("visibility_$model", i),
                        capeJkg = cape,
                        windSpeed10mKmh = hourlyObj.optDoubleAt("wind_speed_10m_$model", i),
                        windGusts10mKmh = gust,
                        windDirection10mDeg = hourlyObj.optIntAt("wind_direction_10m_$model", i),
                        windSpeed80mKmh = hourlyObj.optDoubleAt("wind_speed_80m_$model", i),
                        windDirection80mDeg = hourlyObj.optIntAt("wind_direction_80m_$model", i),
                        weatherCode = hourlyObj.optIntAt("weather_code_$model", i)
                    )
                )
            }
        }
        return MountainPointPayload(result, parseDailyMeta(root.optJSONObject("daily")))
    }

    private fun parseDailyMeta(dailyObj: JSONObject?): Map<String, MountainDailyMeta> {
        if (dailyObj == null) return emptyMap()
        val dates = dailyObj.optJSONArray("time") ?: return emptyMap()
        val map = linkedMapOf<String, MountainDailyMeta>()
        for (i in 0 until dates.length()) {
            val dateIso = dates.optString(i, "").takeIf { it.isNotBlank() } ?: continue
            val sunrise = findFirstModelString(dailyObj, "sunrise", i)
            val sunset = findFirstModelString(dailyObj, "sunset", i)
            val uvMax = findMaxModelDouble(dailyObj, "uv_index_max", i)
            map[dateIso] = MountainDailyMeta(dateIso, sunrise, sunset, uvMax)
        }
        return map
    }

    private fun findFirstModelString(obj: JSONObject, prefix: String, index: Int): String? {
        obj.optStringAt(prefix, index)?.let { return it }
        for (model in models) {
            obj.optStringAt("${prefix}_$model", index)?.let { return it }
        }
        return null
    }

    private fun findMaxModelDouble(obj: JSONObject, prefix: String, index: Int): Double? {
        val direct = obj.optDoubleAt(prefix, index)
        if (direct != null) return direct
        return models.mapNotNull { obj.optDoubleAt("${prefix}_$it", index) }.maxOrNull()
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

    private fun parseIsoToEpochMs(iso: String): Long = try {
        val ldt = LocalDateTime.parse(iso, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        ldt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    } catch (_: Exception) {
        System.currentTimeMillis()
    }
}
