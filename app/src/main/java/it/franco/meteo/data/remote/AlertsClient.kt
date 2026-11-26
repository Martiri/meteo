package it.franco.meteo.data.remote

import it.franco.meteo.domain.model.AlertSeverity
import it.franco.meteo.domain.model.WeatherAlert
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader

class AlertsClient(
    private val client: OkHttpClient = HttpClientProvider.client
) {
    suspend fun fetchItalyAlerts(regionFilter: String? = null): List<WeatherAlert> =
        withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url("https://feeds.meteoalarm.org/feeds/meteoalarm-legacy-atom-italy")
                    .header("User-Agent", "MeteoApp/1.0")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use emptyList()
                    val body = response.body?.string() ?: return@use emptyList()
                    parseAtomFeed(body, regionFilter)
                }
            } catch (_: Exception) {
                emptyList()
            }
        }

    internal fun parseAtomFeed(xml: String, regionFilter: String? = null): List<WeatherAlert> {
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))

        val alerts = mutableListOf<WeatherAlert>()
        var inEntry = false
        var id = ""
        var title = ""
        var areaDesc = ""
        var event = ""
        var severityText = ""
        var onset = ""
        var expires = ""
        var description = ""
        var currentTag = ""

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    currentTag = parser.name.lowercase()
                    if (currentTag == "entry") {
                        inEntry = true
                        id = ""
                        title = ""
                        areaDesc = ""
                        event = ""
                        severityText = ""
                        onset = ""
                        expires = ""
                        description = ""
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inEntry) {
                        val text = parser.text.orEmpty().trim()
                        if (text.isNotEmpty()) {
                            when (currentTag) {
                                "id" -> id = text
                                "title" -> title = text
                                "cap:areadesc", "areadesc" -> areaDesc = text
                                "cap:event", "event" -> event = text
                                "cap:severity", "severity" -> severityText = text
                                "cap:onset", "onset" -> onset = text
                                "cap:expires", "expires" -> expires = text
                                "summary", "content" -> if (description.isEmpty()) description = text
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name.equals("entry", ignoreCase = true) && inEntry) {
                        inEntry = false
                        val severity = mapSeverity(severityText, title)
                        val matchesRegion = regionFilter.isNullOrBlank() ||
                            areaDesc.contains(regionFilter, ignoreCase = true) ||
                            title.contains(regionFilter, ignoreCase = true)
                        if (matchesRegion && severity != AlertSeverity.UNKNOWN) {
                            alerts.add(
                                WeatherAlert(
                                    id = id.ifBlank { "$title-$onset" },
                                    title = title.ifBlank { event },
                                    event = event.ifBlank { "Allerta Meteo" },
                                    severity = severity,
                                    areaDesc = areaDesc,
                                    onsetIso = onset,
                                    expiresIso = expires,
                                    description = description
                                )
                            )
                        }
                    }
                    currentTag = ""
                }
            }
            eventType = parser.next()
        }
        return alerts.distinctBy { it.id }
    }

    internal fun mapSeverity(severity: String, title: String): AlertSeverity {
        val combined = "$severity $title".lowercase()
        return when {
            combined.contains("extreme") || combined.contains("red") || combined.contains("ross") ->
                AlertSeverity.RED
            combined.contains("severe") || combined.contains("orange") || combined.contains("aranc") ->
                AlertSeverity.ORANGE
            combined.contains("moderate") || combined.contains("yellow") || combined.contains("giall") ->
                AlertSeverity.YELLOW
            else -> AlertSeverity.UNKNOWN
        }
    }
}
