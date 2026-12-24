package it.franco.meteo.domain.excursion

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

object GpxParser {

    private val nameRegex = Regex("<name[^>]*>\\s*([^<]+?)\\s*</name>", RegexOption.IGNORE_CASE)
    private val pointRegex = Regex(
        "<(?:trkpt|rtept|wpt)\\b([^>]*)>(.*?)</(?:trkpt|rtept|wpt)>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val selfClosingPointRegex = Regex(
        "<(?:trkpt|rtept|wpt)\\b([^>]*)/>",
        RegexOption.IGNORE_CASE
    )
    private val latRegex = Regex("lat\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
    private val lonRegex = Regex("lon\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
    private val eleRegex = Regex("<ele[^>]*>\\s*([^<]+?)\\s*</ele>", RegexOption.IGNORE_CASE)

    fun parse(xml: String, fallbackName: String = "Percorso GPX"): GpxSummary? {
        if (xml.isBlank()) return null
        val trackName = nameRegex.find(xml)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val points = extractTrackPoints(xml)
        if (points.isEmpty()) return null
        return buildSummary(trackName.ifBlank { fallbackName }, points)
    }

    private fun extractTrackPoints(xml: String): List<GpxPoint> {
        val points = mutableListOf<GpxPoint>()
        for (match in pointRegex.findAll(xml)) {
            val attrs = match.groupValues[1]
            val body = match.groupValues[2]
            val lat = latRegex.find(attrs)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: continue
            val lon = lonRegex.find(attrs)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: continue
            val ele = eleRegex.find(body)?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.roundToInt() ?: 0
            points.add(GpxPoint(lat, lon, ele))
        }
        if (points.isEmpty()) {
            for (match in selfClosingPointRegex.findAll(xml)) {
                val attrs = match.groupValues[1]
                val lat = latRegex.find(attrs)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: continue
                val lon = lonRegex.find(attrs)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: continue
                points.add(GpxPoint(lat, lon, 0))
            }
        }
        return points
    }

    private fun buildSummary(name: String, points: List<GpxPoint>): GpxSummary {
        var totalDistKm = 0.0
        var gainM = 0
        for (i in 1 until points.size) {
            val prev = points[i - 1]
            val curr = points[i]
            totalDistKm += haversineKm(prev.latitude, prev.longitude, curr.latitude, curr.longitude)
            val diff = curr.elevationM - prev.elevationM
            if (diff > 0) gainM += diff
        }
        val peak = points.maxByOrNull { it.elevationM } ?: points.first()
        return GpxSummary(name, totalDistKm, gainM, points.first(), peak, points.last())
    }

    private fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * r * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }
}

