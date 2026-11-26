package it.franco.meteo.data.remote

import it.franco.meteo.domain.consensus.ModelHourlySample
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

class MetNorwayClient(
    private val client: OkHttpClient = HttpClientProvider.client
) {
    suspend fun fetchHourlySamples(lat: Double, lon: Double): List<ModelHourlySample> =
        withContext(Dispatchers.IO) {
            try {
                val url = "https://api.met.no/weatherapi/locationforecast/2.0/compact" +
                    "?lat=${String.format(Locale.US, "%.4f", lat)}" +
                    "&lon=${String.format(Locale.US, "%.4f", lon)}"

                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "MeteoApp/1.0 (https://github.com/Martiri/meteo)")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use emptyList()
                    val body = response.body?.string() ?: return@use emptyList()
                    parseMetNorwayJson(body)
                }
            } catch (_: Exception) {
                emptyList()
            }
        }

    internal fun parseMetNorwayJson(jsonStr: String): List<ModelHourlySample> {
        val root = JSONObject(jsonStr)
        val props = root.optJSONObject("properties") ?: return emptyList()
        val series = props.optJSONArray("timeseries") ?: return emptyList()
        val localFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:00")
            .withZone(ZoneId.systemDefault())

        val result = mutableListOf<ModelHourlySample>()
        for (i in 0 until series.length()) {
            val entry = series.getJSONObject(i)
            val timeStr = entry.optString("time", "")
            if (timeStr.isBlank()) continue

            val epochMs = try {
                Instant.parse(timeStr).toEpochMilli()
            } catch (_: Exception) {
                continue
            }
            val localIso = localFormatter.format(Instant.ofEpochMilli(epochMs))

            val data = entry.optJSONObject("data") ?: continue
            val instantDetails = data.optJSONObject("instant")?.optJSONObject("details") ?: continue
            val next1h = data.optJSONObject("next_1_hours")

            val temp = instantDetails.optDouble("air_temperature", Double.NaN).takeIf { !it.isNaN() }
            val windMs = instantDetails.optDouble("wind_speed", Double.NaN).takeIf { !it.isNaN() }
            val windDir = instantDetails.optDouble("wind_from_direction", Double.NaN)
                .takeIf { !it.isNaN() }?.roundToInt()
            val humidity = instantDetails.optDouble("relative_humidity", Double.NaN)
                .takeIf { !it.isNaN() }?.roundToInt()
            val pressure = instantDetails.optDouble("air_pressure_at_sea_level", Double.NaN)
                .takeIf { !it.isNaN() }

            val precipMm = next1h?.optJSONObject("details")
                ?.optDouble("precipitation_amount", Double.NaN)
                ?.takeIf { !it.isNaN() }
            val symbolCode = next1h?.optJSONObject("summary")?.optString("symbol_code", "") ?: ""

            result.add(
                ModelHourlySample(
                    modelId = "met_norway",
                    timeIso = localIso,
                    epochMs = epochMs,
                    temperatureC = temp,
                    weatherCode = mapSymbolToWmo(symbolCode),
                    precipitationMm = precipMm,
                    windSpeedKmh = windMs?.times(3.6),
                    windDirectionDeg = windDir,
                    humidityPercent = humidity,
                    pressureHpa = pressure
                )
            )
        }
        return result
    }

    private fun mapSymbolToWmo(symbol: String): Int? {
        if (symbol.isBlank()) return null
        val base = symbol.substringBefore("_")
        return when {
            base.contains("thunder") -> 95
            base.contains("heavysnow") -> 75
            base.contains("snow") -> 73
            base.contains("sleet") -> 66
            base.contains("heavyrain") -> 65
            base.contains("rainshowers") -> 80
            base.contains("rain") -> 61
            base.contains("fog") -> 45
            base == "cloudy" -> 3
            base == "partlycloudy" -> 2
            base == "fair" -> 1
            base == "clearsky" -> 0
            else -> null
        }
    }
}
