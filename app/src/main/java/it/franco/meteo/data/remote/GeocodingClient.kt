package it.franco.meteo.data.remote

import it.franco.meteo.domain.model.SavedLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import kotlin.math.roundToInt

class GeocodingClient(
    private val client: OkHttpClient = HttpClientProvider.client
) {
    suspend fun searchCities(query: String): List<SavedLocation> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()
        try {
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            val url = "https://geocoding-api.open-meteo.com/v1/search" +
                "?name=$encoded&count=10&language=it&format=json"
            val request = Request.Builder().url(url).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList()
                val body = response.body?.string() ?: return@use emptyList()
                parseResults(body)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseResults(jsonStr: String): List<SavedLocation> {
        val root = JSONObject(jsonStr)
        val results = root.optJSONArray("results") ?: return emptyList()
        val list = mutableListOf<SavedLocation>()
        for (i in 0 until results.length()) {
            val obj = results.getJSONObject(i)
            val name = obj.optString("name", "")
            val region = obj.optString("admin1", "")
            val country = obj.optString("country", "")
            val lat = obj.optDouble("latitude", Double.NaN)
            val lon = obj.optDouble("longitude", Double.NaN)
            val elev = obj.optDouble("elevation", Double.NaN).takeIf { !it.isNaN() }?.roundToInt()
            if (name.isNotBlank() && !lat.isNaN() && !lon.isNaN()) {
                list.add(
                    SavedLocation(
                        name = name,
                        region = region,
                        country = country,
                        latitude = lat,
                        longitude = lon,
                        elevationM = elev
                    )
                )
            }
        }
        return list
    }
}
