package it.franco.meteo.data.remote

import it.franco.meteo.domain.excursion.EmiliaRomagnaAlertSummary
import it.franco.meteo.domain.model.AlertSeverity
import it.franco.meteo.domain.model.WeatherAlert
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

class EmiliaRomagnaAlertsClient(
    private val client: OkHttpClient = HttpClientProvider.client
) {
    private data class CachedText(val body: String, val fetchedAtMs: Long)

    private val rawCache = ConcurrentHashMap<String, CachedText>()
    private val cacheTtlMs = 30 * 60 * 1000L

    suspend fun fetchAlertSummary(
        lat: Double,
        lon: Double,
        regionHint: String? = null,
        elevationM: Int? = null
    ): EmiliaRomagnaAlertSummary? = withContext(Dispatchers.IO) {
        val zoneCode = resolveZoneCode(lat, lon, regionHint, elevationM) ?: return@withContext null
        val allertaBody = fetchCached(URL_STATO_ALLERTA) ?: return@withContext null
        val summary = parseStatoAllertaJson(allertaBody, zoneCode) ?: return@withContext null

        val avZone = avalancheSubzoneFor(zoneCode)
        val avLevel = if (avZone != null) {
            fetchCached(URL_STATO_VALANGHE)?.let { parseStatoValangheJson(it, avZone) }
        } else {
            null
        }
        summary.copy(avalancheLevel = avLevel)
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

    internal fun parseStatoAllertaJson(jsonStr: String, zoneCode: String): EmiliaRomagnaAlertSummary? {
        val root = runCatching { JSONObject(jsonStr) }.getOrNull() ?: return null
        val zoneObj = root.optJSONObject(zoneCode) ?: return null
        val hazards = linkedMapOf<String, String>()
        for ((key, _) in HAZARD_LABELS) {
            val raw = zoneObj.optString(key, "").takeIf { it.isNotBlank() && it != "null" } ?: continue
            hazards[key] = raw.lowercase()
        }
        return EmiliaRomagnaAlertSummary(
            zoneCode = zoneCode,
            zoneLabel = ZONE_LABELS[zoneCode] ?: "Emilia-Romagna $zoneCode",
            title = root.optString("titolo", "Bollettino Allerta Meteo ER").trim(),
            description = root.optString("descrizionemeteo", "")
                .replace(HTML_TAG_REGEX, " ")
                .replace(MULTI_SPACE_REGEX, " ")
                .trim(),
            validFrom = root.optString("dataInizio", "").trim(),
            validTo = root.optString("dataFine", "").trim(),
            hazards = hazards
        )
    }

    internal fun parseStatoValangheJson(jsonStr: String, subZoneKey: String): String? {
        val root = runCatching { JSONObject(jsonStr) }.getOrNull() ?: return null
        return root.optString(subZoneKey, "").trim().lowercase().takeIf { it.isNotBlank() }
    }

    fun toWeatherAlerts(summary: EmiliaRomagnaAlertSummary): List<WeatherAlert> {
        val active = summary.hazards.entries.filter { (_, level) -> level != "green" }
        if (active.isEmpty()) return emptyList()
        return active.map { (key, level) ->
            val label = HAZARD_LABELS[key] ?: key
            val severity = when (level) {
                "red" -> AlertSeverity.RED
                "orange" -> AlertSeverity.ORANGE
                "yellow" -> AlertSeverity.YELLOW
                else -> AlertSeverity.UNKNOWN
            }
            val colorIt = when (level) {
                "red" -> "Rossa"
                "orange" -> "Arancione"
                "yellow" -> "Gialla"
                else -> level
            }
            WeatherAlert(
                id = "er-${summary.zoneCode}-$key-${summary.validFrom}",
                title = "Allerta $colorIt ER: $label",
                event = label,
                severity = severity,
                areaDesc = "Zona ${summary.zoneCode} · ${summary.zoneLabel}",
                onsetIso = summary.validFrom,
                expiresIso = summary.validTo,
                description = summary.description.ifBlank { summary.title }
            )
        }
    }

    internal fun resolveZoneCode(
        lat: Double,
        lon: Double,
        regionHint: String? = null,
        elevationM: Int? = null
    ): String? {
        val hint = regionHint?.lowercase().orEmpty()
        val explicitOutside = OUTSIDE_ER_HINTS.any { hint.contains(it) }
        if (explicitOutside) return null
        val inErBox = lat in 43.74..45.14 && lon in 9.20..12.75
        if (!inErBox && !hint.contains("emilia") && !hint.contains("romagna") && !hint.contains("bologna")) {
            return null
        }
        val highGround = (elevationM != null && elevationM >= 550) || lat < 44.36
        val isBolognaZone = lon >= 11.05 || (lat < 44.32 && lon >= 10.79)
        return when {
            lon >= 11.75 -> if (lat < 44.20) "A1" else if (highGround) "B1" else "B2"
            isBolognaZone -> if (highGround && lat < 44.38) "C1" else "C2"
            lon >= 10.22 -> if (highGround) "E1" else "E2"
            else -> if (highGround) "G1" else "G2"
        }
    }

    private fun avalancheSubzoneFor(zoneCode: String): String? = when (zoneCode) {
        "A1", "B1" -> "appennino_romagnolo"
        "C1", "E1" -> "appennino_centrale"
        "G1" -> "appennino_occidentale"
        else -> null
    }

    companion object {
        const val URL_STATO_ALLERTA = "https://allertameteo.regione.emilia-romagna.it/o/get-stato-allerta"
        const val URL_STATO_VALANGHE = "https://allertameteo.regione.emilia-romagna.it/o/stato-valanghe"
        private val HTML_TAG_REGEX = Regex("<[^>]+>")
        private val MULTI_SPACE_REGEX = Regex("\\s+")

        val HAZARD_LABELS: Map<String, String> = linkedMapOf(
            "idrogeologica" to "Frane / Idrogeologica",
            "idraulica" to "Piene fiumi / Idraulica",
            "temporali" to "Temporali",
            "vento" to "Vento",
            "neve" to "Neve",
            "ghiaccio_pioggia_gela" to "Pioggia che gela",
            "temperature_estreme" to "Temp. estreme"
        )

        private val ZONE_LABELS = mapOf(
            "A1" to "Appennino Romagnolo",
            "A2" to "Romagna Costa/Pianura",
            "B1" to "Collina Romagnola",
            "B2" to "Pianura Romagnola",
            "C1" to "Appennino Bolognese",
            "C2" to "Bologna / Colli Bolognesi",
            "E1" to "Appennino Modenese-Reggiano",
            "E2" to "Collina Modenese-Reggiana",
            "G1" to "Appennino Parmense-Piacentino",
            "G2" to "Collina Parmense-Piacentina"
        )

        private val OUTSIDE_ER_HINTS = listOf(
            "valle d'aosta", "valle d’aosta", "piemonte", "lombardia", "veneto",
            "trentino", "alto adige", "friuli", "liguria", "toscana", "marche",
            "umbria", "lazio", "abruzzo", "campania", "sicilia", "sardegna", "tirol"
        )
    }
}
