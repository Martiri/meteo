package it.franco.meteo.data.remote

import it.franco.meteo.domain.excursion.AvalancheBulletin
import it.franco.meteo.domain.excursion.NearestSnowStation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

class MeteomontClient(
    private val client: OkHttpClient = HttpClientProvider.client
) {
    private data class CachedText(val body: String, val fetchedAtMs: Long)

    private val rawCache = ConcurrentHashMap<String, CachedText>()
    private val cacheTtlMs = 60 * 60 * 1000L

    suspend fun fetchBulletin(
        lat: Double,
        lon: Double,
        regionHint: String? = null,
        peakElevationM: Int? = null
    ): AvalancheBulletin? = withContext(Dispatchers.IO) {
        val (sectorCode, subsectorHint) = resolveSector(lat, lon, regionHint, peakElevationM)
            ?: return@withContext null
        val url = "$BASE_API/gradopericolo/$sectorCode"
        val json = fetchCached(url) ?: return@withContext null
        parseGradoPericoloJson(json, subsectorHint, peakElevationM)
    }

    suspend fun fetchNearestStation(
        lat: Double,
        lon: Double,
        regionHint: String? = null
    ): NearestSnowStation? = withContext(Dispatchers.IO) {
        val (sectorCode, _) = resolveSector(lat, lon, regionHint, peakElevationM = 1500)
            ?: return@withContext null
        if (sectorCode != "08") return@withContext null
        val json = fetchCached("$BASE_API/datistazione/08") ?: return@withContext null
        parseManualStationsJson(json, lat, lon)
    }

    private fun fetchCached(url: String): String? {
        val now = System.currentTimeMillis()
        rawCache[url]?.takeIf { now - it.fetchedAtMs < cacheTtlMs }?.let { return it.body }
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "MeteoApp/2.2 (Android)")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                rawCache[url] = CachedText(body, now)
                body
            }
        } catch (_: Exception) {
            null
        }
    }

    internal fun resolveSector(
        lat: Double,
        lon: Double,
        regionHint: String? = null,
        peakElevationM: Int? = null
    ): Pair<String, String>? {
        val hint = regionHint?.lowercase().orEmpty()
        val isExplicitMountain = MOUNTAIN_HINTS.any { hint.contains(it) }
        if (peakElevationM != null && peakElevationM < 600 && !isExplicitMountain) return null

        val isToscHint = TOSC_HINTS.any { hint.contains(it) }
        val isErHint = ER_HINTS.any { hint.contains(it) }
        if (isToscHint && !isErHint) return "09" to "settentrionale"

        val inErApp = lat in 43.72..44.85 && lon in 9.20..12.35 && !(lat < 44.10 && lon < 10.65)
        if (isErHint || inErApp) {
            val sub = when {
                lon >= 11.45 -> "romagnolo"
                lon >= 10.15 -> "centrale"
                else -> "occidentale"
            }
            return "08" to sub
        }
        val inToscApp = lat in 43.40..44.45 && lon in 9.85..12.15
        return if (inToscApp) "09" to "settentrionale" else null
    }

    internal fun parseGradoPericoloJson(
        jsonStr: String,
        subsectorHint: String?,
        peakElevationM: Int?
    ): AvalancheBulletin? {
        val arr = runCatching { JSONArray(jsonStr) }.getOrNull() ?: return null
        val chosen = pickSubsectorObject(arr, subsectorHint) ?: return null
        val divLine = chosen.optString("situationAltitudinalDivisionLine", "").toIntOrNull()
        val aq = chosen.optJSONObject("situationAQ")
        val bq = chosen.optJSONObject("situationBQ")
        val isBq = divLine != null && bq != null && peakElevationM != null && peakElevationM < divLine
        val activeSit = (if (isBq) bq else aq ?: bq) ?: return null

        val rawDanger = activeSit.optString("dangerLevel", "")
        val numericDanger = parseDangerLevel(rawDanger)
        val problemRaw = activeSit.optString("avalancheProblem", "").trim()
        val sitRaw = activeSit.optString("avalancheSituation", "").trim()
        val snowDepth = activeSit.optString("snowDepth", "--").trim().trimStart('0').ifBlank { "0" }
        val newSnow = activeSit.optString("newSnowDepth", "--").trim().trimStart('0').ifBlank { "0" }
        val depthElev = activeSit.optString("snowDepthElevation", "").trim()

        val problems = buildList {
            if (problemRaw.isNotBlank() && !problemRaw.contains("NO NEVE", true) && !problemRaw.contains("NESSUN", true)) {
                add(problemRaw.lowercase().replaceFirstChar { it.uppercase() })
            }
        }
        return AvalancheBulletin(
            isOfficial = true,
            sourceName = "METEOMONT CARABINIERI",
            regionName = activeSit.optString("subsector", chosen.optString("sector", "Appennino")),
            validUntil = chosen.optString("date", "").takeIf { it.isNotBlank() },
            dangerLevel = numericDanger,
            dangerLabel = dangerLabelFor(numericDanger, rawDanger),
            elevationBound = resolveElevBound(divLine, isBq, depthElev),
            problems = problems,
            summary = buildBulletinSummary(numericDanger, snowDepth, newSnow, sitRaw),
            attribution = "Fonte: METEOMONT CARABINIERI",
            snowElevationNorth = chosen.optString("northElevation", "").takeIf { it.isNotBlank() && it != "null" },
            snowElevationSouth = chosen.optString("southElevation", "").takeIf { it.isNotBlank() && it != "null" }
        )
    }

    private fun resolveElevBound(divLine: Int?, isBq: Boolean, depthElev: String): String? = when {
        divLine != null && isBq -> "Sotto $divLine m"
        divLine != null -> "Oltre $divLine m"
        depthElev.isNotBlank() && depthElev != "--" -> "Rif. $depthElev m"
        else -> null
    }

    private fun buildBulletinSummary(
        numericDanger: Int?,
        snowDepth: String,
        newSnow: String,
        sitRaw: String
    ): String {
        val parts = buildList {
            if (numericDanger == null) add("Assenza di neve significativa o grado non attivo nel settore.")
            else add("Neve al suolo ~$snowDepth cm (fresca 24h: $newSnow cm).")
            if (sitRaw.isNotBlank() && !sitRaw.contains("NO NEVE", true)) {
                add(sitRaw.lowercase().replaceFirstChar { it.uppercase() })
            }
        }
        return parts.joinToString(" ")
    }

    internal fun parseManualStationsJson(
        jsonStr: String,
        targetLat: Double,
        targetLon: Double,
        maxDistanceKm: Double = 55.0
    ): NearestSnowStation? {
        val arr = runCatching { JSONArray(jsonStr) }.getOrNull() ?: return null
        var best: NearestSnowStation? = null
        var bestDist = Double.MAX_VALUE

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val dto = obj.optJSONObject("stazioneDTO") ?: continue
            val rel = obj.optJSONObject("rilevamentiDTO") ?: continue
            val lat = dto.optDouble("latitudineWGS84GD", Double.NaN)
            val lon = dto.optDouble("longitudineWGS84GD", Double.NaN)
            if (lat.isNaN() || lon.isNaN()) continue
            val dist = haversineKm(targetLat, targetLon, lat, lon)
            if (dist > maxDistanceKm || dist >= bestDist) continue

            bestDist = dist
            best = NearestSnowStation(
                name = obj.optString("nomeStazione", dto.optString("campoRilevamento", "Stazione")).trim(),
                municipality = dto.optString("comune", "").trim(),
                elevationM = dto.optString("quota", "0").toIntOrNull() ?: 0,
                distanceKm = (dist * 10.0).roundToInt() / 10.0,
                aspect = dto.optString("esposizione", "").trim(),
                snowDepthCm = cleanMetric(rel.optString("altezzaNeve", ""), "cm"),
                freshSnow24hCm = cleanMetric(rel.optString("neveCaduta24", ""), "cm"),
                tempMinC = cleanMetric(rel.optString("tempMin", ""), "°C"),
                tempMaxC = cleanMetric(rel.optString("tempMax", ""), "°C"),
                windNote = rel.optString("ventoInQuota", "").trim(),
                observedAt = rel.optString("dataRil", "").take(10)
            )
        }
        return best
    }

    private fun pickSubsectorObject(arr: JSONArray, hint: String?): JSONObject? {
        if (!hint.isNullOrBlank()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val sub = obj.optJSONObject("situationAQ")?.optString("subsector", "").orEmpty()
                if (sub.contains(hint, ignoreCase = true)) return obj
            }
        }
        return arr.optJSONObject(0)
    }

    private fun parseDangerLevel(raw: String): Int? {
        val digit = raw.firstOrNull { it.isDigit() }?.digitToIntOrNull()
        return digit?.takeIf { it in 1..5 }
    }

    private fun dangerLabelFor(level: Int?, raw: String): String = when (level) {
        1 -> "Debole"
        2 -> "Moderato"
        3 -> "Marcato"
        4 -> "Forte"
        5 -> "Molto forte"
        else -> if (raw.contains("nosnow", true)) "Assenza neve" else "Non definito"
    }

    private fun cleanMetric(raw: String, unit: String): String {
        val t = raw.trim()
        return if (t.isBlank() || t.equals("null", true) || t.equals("N.P.", true) || t == "--") {
            "N/D"
        } else {
            "$t $unit"
        }
    }

    private fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * r * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    companion object {
        private const val BASE_API = "https://servizimeteomont.csifa.carabinieri.it/api/news/json"
        private val MOUNTAIN_HINTS = setOf("appennin", "cimone", "corno", "cusna", "apuane")
        private val TOSC_HINTS = setOf("toscana", "apuane")
        private val ER_HINTS = setOf("emilia", "romagna", "bologna", "cimone", "corno", "cusna")
    }
}
