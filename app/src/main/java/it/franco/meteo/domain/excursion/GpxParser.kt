package it.franco.meteo.domain.excursion

import kotlin.math.asin
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

object GpxParser {

    private const val MAX_PROFILE_POINTS = 120
    private val nameRegex = Regex("<name[^>]*>\\s*([^<]+?)\\s*</name>", RegexOption.IGNORE_CASE)
    private val trackPointRegex = Regex(
        "<(?:trkpt|rtept)\\b([^>]*)>(.*?)</(?:trkpt|rtept)>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val anyPointRegex = Regex(
        "<(?:trkpt|rtept|wpt)\\b([^>]*)>(.*?)</(?:trkpt|rtept|wpt)>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val wptRegex = Regex(
        "<wpt\\b([^>]*)>(.*?)</wpt>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val selfClosingPointRegex = Regex(
        "<(?:trkpt|rtept|wpt)\\b([^>]*)/>",
        RegexOption.IGNORE_CASE
    )
    private val latRegex = Regex("lat\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
    private val lonRegex = Regex("lon\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
    private val trkBlockRegex = Regex(
        "<trk\\b[^>]*>(.*?)</trk>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val eleRegex = Regex("<ele[^>]*>\\s*([^<]+?)\\s*</ele>", RegexOption.IGNORE_CASE)

    fun parse(xml: String, fallbackName: String = "Percorso GPX"): GpxSummary? {
        if (xml.isBlank()) return null
        val trkXml = trkBlockRegex.find(xml)?.groupValues?.getOrNull(1).orEmpty()
        val trackName = nameRegex.find(trkXml)?.groupValues?.getOrNull(1)?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: nameRegex.find(xml)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val rawPoints = extractTrackPoints(xml)
        if (rawPoints.isEmpty()) return null
        val rawWaypoints = extractWaypoints(xml)
        return buildSummary(trackName.ifBlank { fallbackName }, rawPoints, rawWaypoints)
    }

    private fun extractTrackPoints(xml: String): List<GpxPoint> {
        val points = extractMatchingPoints(xml, trackPointRegex)
            .ifEmpty { extractMatchingPoints(xml, anyPointRegex) }
        if (points.isNotEmpty()) return points

        return buildList {
            for (match in selfClosingPointRegex.findAll(xml)) {
                val attrs = match.groupValues[1]
                val lat = latRegex.find(attrs)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: continue
                val lon = lonRegex.find(attrs)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: continue
                add(GpxPoint(lat, lon, 0))
            }
        }
    }

    private fun extractMatchingPoints(xml: String, regex: Regex): List<GpxPoint> = buildList {
        for (match in regex.findAll(xml)) {
            val attrs = match.groupValues[1]
            val body = match.groupValues[2]
            val lat = latRegex.find(attrs)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: continue
            val lon = lonRegex.find(attrs)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: continue
            val ele = eleRegex.find(body)?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.roundToInt() ?: 0
            add(GpxPoint(lat, lon, ele))
        }
    }

    private fun extractWaypoints(xml: String): List<Triple<String, GpxPoint, String>> = buildList {
        for (match in wptRegex.findAll(xml)) {
            val attrs = match.groupValues[1]
            val body = match.groupValues[2]
            val lat = latRegex.find(attrs)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: continue
            val lon = lonRegex.find(attrs)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: continue
            val ele = eleRegex.find(body)?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.roundToInt() ?: 0
            val wName = nameRegex.find(body)?.groupValues?.getOrNull(1)?.trim().orEmpty().ifBlank { "Waypoint" }
            add(Triple(wName, GpxPoint(lat, lon, ele), "Da file GPX"))
        }
    }

    private fun buildSummary(
        name: String,
        rawPoints: List<GpxPoint>,
        rawWaypoints: List<Triple<String, GpxPoint, String>>
    ): GpxSummary {
        var totalDistKm = 0.0
        var gainM = 0
        val enriched = mutableListOf<GpxPoint>()
        enriched.add(rawPoints.first().copy(distanceKm = 0.0, slopePercent = 0))

        for (i in 1 until rawPoints.size) {
            val prev = rawPoints[i - 1]
            val curr = rawPoints[i]
            val stepKm = haversineKm(prev.latitude, prev.longitude, curr.latitude, curr.longitude)
            totalDistKm += stepKm
            val diff = curr.elevationM - prev.elevationM
            if (diff > 0) gainM += diff
            val slope = if (stepKm >= 0.005) ((diff / (stepKm * 1000.0)) * 100.0).roundToInt().coerceIn(-45, 45) else 0
            enriched.add(curr.copy(distanceKm = totalDistKm, slopePercent = slope))
        }

        val peakIdx = enriched.indices.maxByOrNull { enriched[it].elevationM } ?: 0
        val peak = enriched[peakIdx]
        val profile = downsamplePreservingPeak(enriched, peakIdx)

        val pins = rawWaypoints.take(12).mapIndexed { idx, (wName, pt, note) ->
            val nearest = profile.minByOrNull { haversineKm(pt.latitude, pt.longitude, it.latitude, it.longitude) }
            RoutePin(
                id = "wpt_${idx}_${wName.hashCode()}",
                name = wName,
                distanceKm = nearest?.distanceKm ?: 0.0,
                elevationM = if (pt.elevationM > 0) pt.elevationM else (nearest?.elevationM ?: 0),
                note = note
            )
        }

        return GpxSummary(
            name = name,
            distanceKm = totalDistKm,
            elevationGainM = gainM,
            startPoint = enriched.first(),
            peakPoint = peak,
            endPoint = enriched.last(),
            profilePoints = profile,
            waypoints = pins
        )
    }

    private fun downsamplePreservingPeak(points: List<GpxPoint>, peakIdx: Int): List<GpxPoint> {
        if (points.size <= MAX_PROFILE_POINTS) return points
        val step = ceil(points.size.toDouble() / MAX_PROFILE_POINTS).toInt().coerceAtLeast(1)
        val raw = points.filterIndexed { i, _ ->
            i == 0 || i == points.lastIndex || i == peakIdx || i % step == 0
        }
        return raw.mapIndexed { i, pt ->
            if (i == 0) pt.copy(slopePercent = 0)
            else {
                val prev = raw[i - 1]
                val dd = (pt.distanceKm - prev.distanceKm) * 1000.0
                val slope = if (dd >= 5.0) (((pt.elevationM - prev.elevationM) / dd) * 100.0).roundToInt().coerceIn(-45, 45) else 0
                pt.copy(slopePercent = slope)
            }
        }
    }

    internal fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * r * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }
}
