package it.franco.meteo.domain.excursion

import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

object RoutePresetsCatalog {

    private data class AnchorSpec(val distKm: Double, val elevM: Int, val lat: Double, val lon: Double)

    val presets: List<ExcursionTarget> by lazy {
        listOf(
            buildPreset(
                name = "Corno alle Scale — Cresta",
                region = "Appennino Bolognese (ER)",
                anchors = listOf(
                    AnchorSpec(0.0, 1420, 44.1325, 10.8380),
                    AnchorSpec(3.1, 1795, 44.1245, 10.8330),
                    AnchorSpec(5.1, 1945, 44.1190, 10.8240),
                    AnchorSpec(6.5, 1847, 44.1155, 10.8185),
                    AnchorSpec(10.2, 1420, 44.1325, 10.8380)
                ),
                pins = listOf(
                    RoutePin("p_cavone", "Rifugio Cavone", 0.0, 1420, "Partenza"),
                    RoutePin("p_balzi", "Balzi dell'Ora", 3.1, 1795, "Cresta esposta"),
                    RoutePin("p_croce", "Croce Corno alle Scale", 5.1, 1945, "Vetta")
                ),
                amp = 9.0,
                seed = 1.3
            ),
            buildPreset(
                name = "Colli — San Luca & Talon",
                region = "Bologna / Emilia-Romagna",
                anchors = listOf(
                    AnchorSpec(0.0, 65, 44.4892, 11.3090),
                    AnchorSpec(2.1, 280, 44.4792, 11.2981),
                    AnchorSpec(4.7, 295, 44.4715, 11.2810),
                    AnchorSpec(5.8, 145, 44.4710, 11.2695),
                    AnchorSpec(9.1, 62, 44.4785, 11.2755)
                ),
                pins = listOf(
                    RoutePin("p_meloncello", "Arco del Meloncello", 0.0, 65, "Fontana"),
                    RoutePin("p_sanluca", "Santuario San Luca", 2.1, 280, "Panorama")
                ),
                amp = 6.0,
                seed = 2.1
            ),
            buildPreset(
                name = "Parco dei Gessi & Monte Calvo",
                region = "San Lazzaro / Bologna (ER)",
                anchors = listOf(
                    AnchorSpec(0.0, 105, 44.4420, 11.3910),
                    AnchorSpec(3.2, 265, 44.4320, 11.3840),
                    AnchorSpec(5.8, 380, 44.4265, 11.3790),
                    AnchorSpec(8.6, 220, 44.4360, 11.3880),
                    AnchorSpec(11.0, 105, 44.4420, 11.3910)
                ),
                pins = listOf(
                    RoutePin("p_mcalvo", "Monte Calvo", 5.8, 380, "Terreno argilloso")
                ),
                amp = 7.0,
                seed = 2.8
            ),
            buildPreset(
                name = "Monte Cimone — Vetta",
                region = "Appennino Modenese (ER)",
                anchors = listOf(
                    AnchorSpec(0.0, 1500, 44.1980, 10.7280),
                    AnchorSpec(2.9, 1875, 44.1960, 10.7130),
                    AnchorSpec(4.8, 2165, 44.1939, 10.7011),
                    AnchorSpec(7.2, 1740, 44.1965, 10.7175),
                    AnchorSpec(9.5, 1500, 44.1980, 10.7280)
                ),
                pins = listOf(
                    RoutePin("p_piancav", "Pian Cavallaro", 2.9, 1875, "Rifugio / Bivio"),
                    RoutePin("p_cimone", "Osservatorio Vetta", 4.8, 2165, "Quota massima")
                ),
                amp = 11.0,
                seed = 3.4
            ),
            buildPreset(
                name = "Monte Cusna — Crinale",
                region = "Appennino Reggiano (ER)",
                anchors = listOf(
                    AnchorSpec(0.0, 1250, 44.2740, 10.4220),
                    AnchorSpec(3.4, 1690, 44.2810, 10.4090),
                    AnchorSpec(6.1, 2121, 44.2886, 10.3919),
                    AnchorSpec(9.2, 1610, 44.2800, 10.4110),
                    AnchorSpec(12.0, 1250, 44.2740, 10.4220)
                ),
                pins = listOf(
                    RoutePin("p_cusna", "Vetta Monte Cusna", 6.1, 2121, "Crinale esposto")
                ),
                amp = 10.0,
                seed = 4.1
            ),
            buildPreset(
                name = "Via degli Dei — Tappa 1",
                region = "Bologna → Badolo (ER)",
                anchors = listOf(
                    AnchorSpec(0.0, 55, 44.4938, 11.3426),
                    AnchorSpec(4.5, 280, 44.4792, 11.2981),
                    AnchorSpec(8.2, 62, 44.4740, 11.2750),
                    AnchorSpec(14.8, 255, 44.4220, 11.2680),
                    AnchorSpec(17.4, 480, 44.4050, 11.2720),
                    AnchorSpec(21.0, 365, 44.3845, 11.2685)
                ),
                pins = listOf(
                    RoutePin("p_chiusa", "Chiusa Casalecchio", 8.2, 62, "Sosta"),
                    RoutePin("p_badolo", "Bivio Badolo", 17.4, 480, "Tratto argilla")
                ),
                amp = 10.0,
                seed = 4.7
            )
        )
    }

    private fun buildPreset(
        name: String,
        region: String,
        anchors: List<AnchorSpec>,
        pins: List<RoutePin>,
        amp: Double,
        seed: Double
    ): ExcursionTarget {
        val count = 52
        val totalD = anchors.last().distKm
        val points = mutableListOf<GpxPoint>()
        var gainM = 0
        for (i in 0 until count) {
            val d = (i.toDouble() / (count - 1)) * totalD
            val pairIdx = (0 until anchors.lastIndex).firstOrNull { d >= anchors[it].distKm && d <= anchors[it + 1].distKm }
                ?: (anchors.lastIndex - 1)
            val a = anchors[pairIdx]
            val b = anchors[pairIdx + 1]
            val t = if (b.distKm == a.distKm) 0.0 else (d - a.distKm) / (b.distKm - a.distKm)
            val s = t * t * (3.0 - 2.0 * t)
            var elev = a.elevM + (b.elevM - a.elevM) * s
            if (i in 1 until count - 1) {
                elev += sin(i * 0.9 + seed) * amp + cos(i * 1.9 + seed * 2) * (amp * 0.4)
            }
            val lat = a.lat + (b.lat - a.lat) * t
            val lon = a.lon + (b.lon - a.lon) * t
            val elevInt = elev.roundToInt().coerceAtLeast(10)
            val slope = if (i == 0) {
                0
            } else {
                val prev = points.last()
                val diff = elevInt - prev.elevationM
                if (diff > 0) gainM += diff
                val dd = ((d - prev.distanceKm) * 1000.0).coerceAtLeast(10.0)
                ((diff / dd) * 100.0).roundToInt().coerceIn(-40, 40)
            }
            points.add(GpxPoint(lat, lon, elevInt, d, slope))
        }
        val peak = points.maxByOrNull { it.elevationM } ?: points.first()
        val summary = GpxSummary(
            name = name,
            distanceKm = totalD,
            elevationGainM = gainM,
            startPoint = points.first(),
            peakPoint = peak,
            endPoint = points.last(),
            profilePoints = points,
            waypoints = pins
        )
        return ExcursionTarget(
            name = name,
            region = region,
            latitude = peak.latitude,
            longitude = peak.longitude,
            startElevationM = points.first().elevationM,
            peakElevationM = peak.elevationM,
            gpxTrack = summary,
            isPreset = true
        )
    }
}
