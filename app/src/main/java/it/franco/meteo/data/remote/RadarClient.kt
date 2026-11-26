package it.franco.meteo.data.remote

import it.franco.meteo.domain.model.RadarFrame
import it.franco.meteo.domain.model.RadarSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

class RadarClient(
    private val client: OkHttpClient = HttpClientProvider.client
) {
    private val dpcDateFormatter = DateTimeFormatter.ofPattern("yyyy/MM/dd/HHmm")
        .withZone(ZoneOffset.UTC)
    private val localTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
        .withZone(java.time.ZoneId.systemDefault())

    suspend fun fetchDpcItalyFrames(productType: String = "VMI"): List<RadarFrame> =
        withContext(Dispatchers.IO) {
            try {
                val url = "https://radar-api.protezionecivile.it/findLastProductByType?type=$productType"
                val request = Request.Builder()
                    .url(url)
                    .header("Origin", "https://radar.protezionecivile.it")
                    .header("Referer", "https://radar.protezionecivile.it/")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use emptyList()
                    val body = response.body?.string() ?: return@use emptyList()
                    val lastEpochMs = parseDpcLastEpochMs(body)
                    if (lastEpochMs <= 0L) return@use emptyList()
                    buildDpcFrames(lastEpochMs, productType)
                }
            } catch (_: Exception) {
                emptyList()
            }
        }

    suspend fun fetchRainViewerFrames(): List<RadarFrame> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("https://api.rainviewer.com/public/weather-maps.json")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList()
                val body = response.body?.string() ?: return@use emptyList()
                parseRainViewerJson(body)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    internal fun parseDpcLastEpochMs(jsonStr: String): Long {
        val json = JSONObject(jsonStr)
        val lastProducts = json.optJSONArray("lastProducts")
        val firstTime = lastProducts?.optJSONObject(0)?.optLong("time", 0L) ?: 0L
        return if (firstTime > 0L) firstTime else json.optLong("lastProductDate", 0L)
    }

    internal fun buildDpcFrames(
        latestEpochMs: Long,
        productType: String = "VMI",
        frameCount: Int = 12
    ): List<RadarFrame> {
        val fiveMinMs = 5 * 60 * 1000L
        val prodUpper = productType.uppercase()
        val prodLower = productType.lowercase()

        return (frameCount - 1 downTo 0).map { step ->
            val ts = latestEpochMs - step * fiveMinMs
            val instant = Instant.ofEpochMilli(ts)
            val pathDate = dpcDateFormatter.format(instant)
            val label = localTimeFormatter.format(instant)
            val tileUrl = "https://s3-prod-dpc-radar-webp-cache.s3.eu-south-1.amazonaws.com/" +
                "$prodUpper/$pathDate/{z}/{x}/{y}/$prodLower.webp"

            RadarFrame(
                timestampEpochMs = ts,
                label = label,
                tileUrlTemplate = tileUrl,
                maxZoom = 10,
                source = RadarSource.DPC_ITALY
            )
        }
    }

    internal fun parseRainViewerJson(jsonStr: String): List<RadarFrame> {
        val root = JSONObject(jsonStr)
        val host = root.optString("host", "https://tilecache.rainviewer.com")
        val radar = root.optJSONObject("radar") ?: return emptyList()
        val past = radar.optJSONArray("past") ?: return emptyList()

        val frames = mutableListOf<RadarFrame>()
        for (i in 0 until past.length()) {
            val item = past.getJSONObject(i)
            val timeSec = item.optLong("time", 0L)
            val path = item.optString("path", "")
            if (timeSec <= 0L || path.isBlank()) continue

            val tsMs = timeSec * 1000L
            val label = localTimeFormatter.format(Instant.ofEpochMilli(tsMs))
            val tileUrl = "$host$path/256/{z}/{x}/{y}/2/1_1.png"

            frames.add(
                RadarFrame(
                    timestampEpochMs = tsMs,
                    label = label,
                    tileUrlTemplate = tileUrl,
                    maxZoom = 7,
                    source = RadarSource.RAINVIEWER_GLOBAL
                )
            )
        }
        return frames
    }
}
