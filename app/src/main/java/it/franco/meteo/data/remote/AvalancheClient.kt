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

class AvalancheClient(
    private val client: OkHttpClient = HttpClientProvider.client,
    private val meteomontClient: MeteomontClient = MeteomontClient(client)
) {
    private data class CachedRawFeed(val jsonStr: String, val fetchedAtMs: Long)

    internal data class FeedTarget(
        val sourceName: String,
        val regionLabel: String,
        val url: String,
        val attribution: String,
        val regionIdPrefix: String? = null
    )

    private val rawCache = ConcurrentHashMap<String, CachedRawFeed>()
    private val cacheTtlMs = 60 * 60 * 1000L

    suspend fun fetchBulletin(
        lat: Double,
        lon: Double,
        regionHint: String? = null,
        peakElevationM: Int? = null
    ): AvalancheBulletin? = withContext(Dispatchers.IO) {
        val target = resolveFeedTarget(lat, lon, regionHint)
            ?: return@withContext meteomontClient.fetchBulletin(lat, lon, regionHint, peakElevationM)
        val now = System.currentTimeMillis()
        val rawJson = rawCache[target.url]?.takeIf { now - it.fetchedAtMs < cacheTtlMs }?.jsonStr
            ?: fetchRawJson(target.url)?.also { rawCache[target.url] = CachedRawFeed(it, now) }
            ?: return@withContext null

        parseCaamlV6Json(
            jsonStr = rawJson,
            sourceName = target.sourceName,
            fallbackRegion = target.regionLabel,
            attribution = target.attribution,
            regionIdPrefix = target.regionIdPrefix,
            peakElevationM = peakElevationM
        )
    }

    suspend fun fetchNearestStation(
        lat: Double,
        lon: Double,
        regionHint: String? = null
    ): NearestSnowStation? = meteomontClient.fetchNearestStation(lat, lon, regionHint)

    private fun fetchRawJson(url: String): String? = try {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "MeteoApp/2.0 (Android)")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use null
            response.body?.string()
        }
    } catch (_: Exception) {
        null
    }

    internal fun parseCaamlV6Json(
        jsonStr: String,
        sourceName: String,
        fallbackRegion: String,
        attribution: String,
        regionIdPrefix: String? = null,
        peakElevationM: Int? = null
    ): AvalancheBulletin? {
        val root = try {
            JSONObject(jsonStr)
        } catch (_: Exception) {
            return null
        }
        val bulletins = root.optJSONArray("bulletins") ?: return null
        if (bulletins.length() == 0) return null

        var bestLevel = 0
        var bestElevation: String? = null
        var bestRegion = fallbackRegion
        var bestValidUntil: String? = null
        var bestSummary = ""
        val problems = linkedSetOf<String>()

        for (i in 0 until bulletins.length()) {
            val b = bulletins.optJSONObject(i) ?: continue
            val regions = b.optJSONArray("regions")
            if (regionIdPrefix != null && !bulletinMatchesRegion(regions, regionIdPrefix)) continue

            val ratings = selectRatings(b.optJSONArray("dangerRatings"), peakElevationM)
            for (ro in ratings) {
                val lvl = mapDangerValue(ro.optString("mainValue", ""))
                if (lvl > bestLevel) {
                    bestLevel = lvl
                    bestElevation = formatElevation(ro.optJSONObject("elevation"))
                    bestRegion = pickRegionName(regions, regionIdPrefix, fallbackRegion)
                    bestValidUntil = b.optJSONObject("validTime")?.optString("endTime")?.takeIf { it.isNotBlank() }
                    val activity = b.optJSONObject("avalancheActivity")
                    bestSummary = activity?.optString("highlights", "").orEmpty()
                        .ifBlank { activity?.optString("comment", "").orEmpty() }
                        .trim()
                }
            }
            collectProblems(b.optJSONArray("avalancheProblems"), problems)
        }

        if (bestLevel <= 0) return null
        return AvalancheBulletin(
            isOfficial = true,
            sourceName = sourceName,
            regionName = bestRegion,
            validUntil = bestValidUntil?.take(10),
            dangerLevel = bestLevel,
            dangerLabel = dangerLabelFor(bestLevel),
            elevationBound = bestElevation,
            problems = problems.toList(),
            summary = bestSummary.ifBlank { "Consultare sempre il bollettino completo prima della gita." },
            attribution = attribution
        )
    }

    internal fun resolveFeedTarget(
        lat: Double,
        lon: Double,
        regionHint: String? = null
    ): FeedTarget? {
        val hint = regionHint?.trim()?.lowercase()?.takeIf { it.isNotBlank() && it != "traccia gpx" }
        if (hint != null) {
            if (UNCOVERED_REGIONS.any { hint.contains(it) }) return null
            resolveByHint(hint)?.let { return it }
        }
        return resolveByCoordinates(lat, lon)
    }

    private fun resolveByHint(hint: String): FeedTarget? {
        val rules: List<Pair<List<String>, () -> FeedTarget>> = listOf(
            listOf("veneto", "belluno", "cortina") to ::targetVeneto,
            listOf("friuli", "venezia giulia", "udine", "pordenone") to ::targetFvg,
            listOf("valle d'aosta", "valle d’aosta", "aosta", "aoste") to ::targetVda,
            listOf("piemonte", "piedmont", "torino", "cuneo") to ::targetPiemonte,
            listOf("lombardia", "lombardy", "sondrio", "bergamo", "brescia") to ::targetLombardia,
            listOf("alto adige", "südtirol", "sudtirol", "bolzano", "bozen") to { targetEuregio("IT-32-BZ", "Alto Adige") },
            listOf("trentino", "trento") to { targetEuregio("IT-32-TN", "Trentino") },
            listOf("tirol", "tyrol", "innsbruck") to { targetEuregio("AT-07", "Tirolo") },
            listOf("marche", "ascoli", "macerata", "pesaro", "ancona") to ::targetMarche
        )
        return rules.firstOrNull { (keywords, _) -> keywords.any { hint.contains(it) } }?.second?.invoke()
    }

    private fun resolveByCoordinates(lat: Double, lon: Double): FeedTarget? = when {
        lat in 47.0..47.7 && lon in 10.1..12.8 -> targetEuregio("AT-07", "Tirolo")
        lat in 45.47..46.0 && lon in 6.80..7.92 -> targetVda()
        lat in 44.10..46.45 && lon in 6.62..8.75 -> targetPiemonte()
        lat in 45.65..46.63 && lon in 8.75..10.55 -> targetLombardia()
        lat in 46.00..46.65 && lon in 12.50..13.85 -> targetFvg()
        (lat in 45.75..46.68 && lon in 11.98..12.50) || (lat in 45.65..46.15 && lon in 11.25..12.50) -> targetVeneto()
        lat in 46.30..47.09 && lon in 10.45..12.48 -> targetEuregio("IT-32-BZ", "Alto Adige")
        lat in 45.70..46.30 && lon in 10.45..11.98 -> targetEuregio("IT-32-TN", "Trentino")
        lat in 42.75..43.95 && lon in 12.25..13.85 -> targetMarche()
        else -> null
    }

    private fun targetEuregio(prefix: String, label: String) = FeedTarget(
        sourceName = "EUREGIO / ALBINA",
        regionLabel = label,
        url = "https://static.avalanche.report/bulletins/latest/EUREGIO_it_CAAMLv6.json",
        attribution = "Fonte: EUREGIO / avalanche.report (CC BY 4.0)",
        regionIdPrefix = prefix
    )

    private fun targetVda() = FeedTarget(
        sourceName = "AINEVA · Valle d'Aosta",
        regionLabel = "Valle d'Aosta",
        url = "https://bollettini.aineva.it/albina_files/latest/IT-23_it_CAAMLv6.json",
        attribution = "Fonte: AINEVA / Regione Valle d'Aosta (CC BY 4.0)"
    )

    private fun targetPiemonte() = FeedTarget(
        sourceName = "AINEVA · Piemonte",
        regionLabel = "Piemonte",
        url = "https://bollettini.aineva.it/albina_files/latest/IT-21_it_CAAMLv6.json",
        attribution = "Fonte: AINEVA / ARPA Piemonte (CC BY 4.0)"
    )

    private fun targetLombardia() = FeedTarget(
        sourceName = "AINEVA · Lombardia",
        regionLabel = "Lombardia",
        url = "https://bollettini.aineva.it/albina_files/latest/IT-25_it_CAAMLv6.json",
        attribution = "Fonte: AINEVA / ARPA Lombardia (CC BY 4.0)"
    )

    private fun targetVeneto() = FeedTarget(
        sourceName = "AINEVA · Veneto",
        regionLabel = "Veneto",
        url = "https://bollettini.aineva.it/albina_files/latest/IT-34_it_CAAMLv6.json",
        attribution = "Fonte: AINEVA / ARPA Veneto (CC BY 4.0)"
    )

    private fun targetFvg() = FeedTarget(
        sourceName = "AINEVA · Friuli-Venezia Giulia",
        regionLabel = "Friuli-Venezia Giulia",
        url = "https://bollettini.aineva.it/albina_files/latest/IT-36_it_CAAMLv6.json",
        attribution = "Fonte: AINEVA / ARPA FVG (CC BY 4.0)"
    )

    private fun targetMarche() = FeedTarget(
        sourceName = "AINEVA · Marche",
        regionLabel = "Marche",
        url = "https://bollettini.aineva.it/albina_files/latest/IT-57_it_CAAMLv6.json",
        attribution = "Fonte: AINEVA / Protezione Civile Marche (CC BY 4.0)"
    )

    private fun bulletinMatchesRegion(regions: JSONArray?, prefix: String): Boolean {
        if (regions == null) return false
        for (i in 0 until regions.length()) {
            val id = regions.optJSONObject(i)?.optString("regionID", "").orEmpty()
            if (id.startsWith(prefix, ignoreCase = true)) return true
        }
        return false
    }

    private fun pickRegionName(regions: JSONArray?, prefix: String?, fallback: String): String {
        if (regions == null || regions.length() == 0) return fallback
        if (prefix != null) {
            for (i in 0 until regions.length()) {
                val obj = regions.optJSONObject(i) ?: continue
                if (obj.optString("regionID", "").startsWith(prefix, ignoreCase = true)) {
                    val name = obj.optString("name", "")
                    if (name.isNotBlank()) return name
                }
            }
        }
        return regions.optJSONObject(0)?.optString("name", fallback)?.ifBlank { fallback } ?: fallback
    }

    private fun selectRatings(ratings: JSONArray?, peakElevationM: Int?): List<JSONObject> {
        if (ratings == null || ratings.length() == 0) return emptyList()
        val all = buildList {
            for (r in 0 until ratings.length()) {
                ratings.optJSONObject(r)?.let { add(it) }
            }
        }
        if (peakElevationM == null) return all
        val matched = all.filter { matchesElevation(it.optJSONObject("elevation"), peakElevationM) }
        return matched.ifEmpty { all }
    }

    private fun matchesElevation(elevObj: JSONObject?, peakElevationM: Int): Boolean {
        if (elevObj == null) return true
        val lower = parseElevationBound(elevObj.optString("lowerBound", ""))
        val upper = parseElevationBound(elevObj.optString("upperBound", ""))
        if (lower != null && peakElevationM < lower) return false
        if (upper != null && peakElevationM > upper) return false
        return true
    }

    private fun parseElevationBound(raw: String): Int? = when {
        raw.isBlank() -> null
        raw.equals("treeline", ignoreCase = true) -> TREELINE_ELEVATION_M
        else -> raw.toIntOrNull()
    }

    private fun collectProblems(probs: JSONArray?, out: MutableSet<String>) {
        if (probs == null) return
        for (p in 0 until probs.length()) {
            val pType = probs.optJSONObject(p)?.optString("problemType", "").orEmpty()
            if (pType.isNotBlank()) {
                out.add(mapProblemType(pType))
            }
        }
    }

    private fun mapDangerValue(value: String): Int = when (value.lowercase()) {
        "low" -> 1
        "moderate" -> 2
        "considerable" -> 3
        "high" -> 4
        "very_high" -> 5
        else -> 0
    }

    private fun dangerLabelFor(level: Int): String = when (level) {
        1 -> "Debole"
        2 -> "Moderato"
        3 -> "Marcato"
        4 -> "Forte"
        5 -> "Molto forte"
        else -> "Non definito"
    }

    private fun mapProblemType(type: String): String = when (type.lowercase()) {
        "new_snow" -> "Neve fresca"
        "wind_slab" -> "Lastroni da vento"
        "persistent_weak_layers" -> "Strati deboli persistenti"
        "wet_snow" -> "Neve bagnata"
        "gliding_snow" -> "Slittamento di neve"
        "cornices" -> "Cornici"
        else -> type.replace("_", " ").replaceFirstChar { it.uppercase() }
    }

    private fun formatElevation(elevObj: JSONObject?): String? {
        if (elevObj == null) return null
        val lower = elevObj.optString("lowerBound", "")
        val upper = elevObj.optString("upperBound", "")
        return when {
            lower.equals("treeline", true) -> "Sopra il limite del bosco"
            upper.equals("treeline", true) -> "Sotto il limite del bosco"
            lower.isNotBlank() && upper.isNotBlank() -> "$lower–$upper m"
            lower.isNotBlank() -> "Oltre $lower m"
            upper.isNotBlank() -> "Sotto $upper m"
            else -> null
        }
    }

    companion object {
        private const val TREELINE_ELEVATION_M = 1800
        private val UNCOVERED_REGIONS = setOf(
            "abruzzo", "lazio", "emilia", "toscana", "umbria", "molise",
            "campania", "calabria", "sicilia", "sardegna", "liguria", "puglia", "basilicata"
        )
    }
}
