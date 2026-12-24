package it.franco.meteo.data.remote

import it.franco.meteo.domain.model.SavedLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import kotlin.math.abs

class PlaceSearchClient(
    private val client: OkHttpClient = HttpClientProvider.client,
    private val geocodingClient: GeocodingClient = GeocodingClient(client)
) {
    suspend fun searchPlaces(query: String): List<SavedLocation> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()

        coroutineScope {
            val openMeteoDeferred = async { geocodingClient.searchCities(trimmed) }
            val nominatimDeferred = async { searchNominatim(trimmed) }
            val combined = openMeteoDeferred.await() + nominatimDeferred.await()
            deduplicate(combined)
        }
    }

    private fun searchNominatim(query: String): List<SavedLocation> = try {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://nominatim.openstreetmap.org/search?q=$encoded&format=json&limit=6&addressdetails=1"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "MeteoApp/2.0 (Android; free outdoor forecast)")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use emptyList()
            val body = response.body?.string() ?: return@use emptyList()
            val arr = JSONArray(body)
            val list = mutableListOf<SavedLocation>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val display = obj.optString("display_name", "")
                val name = obj.optString("name", "").ifBlank { display.substringBefore(",").trim() }
                val address = obj.optJSONObject("address")
                val region = address?.optString("state", "").orEmpty()
                val country = address?.optString("country", "").orEmpty()
                val lat = obj.optString("lat", "").toDoubleOrNull() ?: continue
                val lon = obj.optString("lon", "").toDoubleOrNull() ?: continue
                if (name.isNotBlank()) {
                    list.add(
                        SavedLocation(
                            name = name,
                            region = region,
                            country = country,
                            latitude = lat,
                            longitude = lon
                        )
                    )
                }
            }
            list
        }
    } catch (_: Exception) {
        emptyList()
    }

    private fun deduplicate(items: List<SavedLocation>): List<SavedLocation> {
        val result = mutableListOf<SavedLocation>()
        for (item in items) {
            val isDuplicate = result.any {
                abs(it.latitude - item.latitude) < 0.015 && abs(it.longitude - item.longitude) < 0.015
            }
            if (!isDuplicate) result.add(item)
        }
        return result.take(12)
    }
}
