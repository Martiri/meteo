package it.franco.meteo

import it.franco.meteo.domain.excursion.AnchorForecastSeries
import it.franco.meteo.domain.excursion.ExcursionActivity
import it.franco.meteo.domain.excursion.GpxParser
import it.franco.meteo.domain.excursion.GpxProfileEngine
import it.franco.meteo.domain.excursion.MountainHourlyConsensus
import it.franco.meteo.domain.excursion.RoutePresetsCatalog
import it.franco.meteo.domain.model.RiskLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GpxProfileEngineTest {

    @Test
    fun downsamplesLarge1000PointGpxPreservingPeakAndExtractsWaypoints() {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0"?><gpx>""")
        sb.append("""<wpt lat="44.1200" lon="10.8240"><ele>2000</ele><name>Rifugio Vetta</name></wpt>""")
        sb.append("""<trk><name>Test 1000</name><trkseg>""")
        for (i in 0 until 1000) {
            val lat = 44.10 + i * 0.0001
            val lon = 10.80 + i * 0.0001
            val ele = if (i == 537) 2165 else (1400 + (i % 200))
            sb.append("""<trkpt lat="$lat" lon="$lon"><ele>$ele</ele></trkpt>""")
        }
        sb.append("</trkseg></trk></gpx>")

        val summary = GpxParser.parse(sb.toString())
        assertNotNull(summary)
        assertTrue(summary!!.profilePoints.size <= 125)
        assertEquals(2165, summary.peakPoint.elevationM)
        assertTrue(summary.profilePoints.any { it.elevationM == 2165 })
        assertEquals(1, summary.waypoints.size)
        assertEquals("Rifugio Vetta", summary.waypoints.first().name)
    }

    @Test
    fun selectsAnchorsAndEvaluatesLapseRateAndCriticalPoints() {
        val preset = RoutePresetsCatalog.presets.first()
        val pts = preset.gpxTrack!!.profilePoints
        val anchors = GpxProfileEngine.selectAnchorPoints(pts, maxAnchors = 6)
        assertEquals(6, anchors.size)
        assertEquals(pts.first().elevationM, anchors.first().elevationM)
        assertEquals(pts.last().elevationM, anchors.last().elevationM)

        val dateIso = "2026-12-27"
        val anchorSeries = anchors.map { a ->
            val hours = (0..23).map { h ->
                MountainHourlyConsensus(
                    timeIso = "${dateIso}T${h.toString().padStart(2, '0')}:00",
                    epochMs = h * 3_600_000L,
                    tempC = if (a.elevationM > 1700) -2.0 else 4.0,
                    apparentTempC = -6.0,
                    precipMm = 0.5,
                    rainMm = 0.2,
                    snowfallCm = if (a.elevationM > 1700) 0.6 else 0.0,
                    snowDepthM = 0.2,
                    freezingLevelM = 1650.0,
                    freezingLevelMinM = 1600.0,
                    freezingLevelMaxM = 1700.0,
                    snowlineM = 1400,
                    visibilityM = if (a.elevationM > 1800) 280.0 else 5000.0,
                    capeJkg = 420.0,
                    windSpeed10mKmh = 30.0,
                    windGusts10mKmh = if (a.elevationM > 1750) 62.0 else 25.0,
                    windSpeed80mKmh = 68.0,
                    windDirDeg = 315,
                    humidityPercent = 82,
                    cloudCoverPercent = 90,
                    modelsUsed = listOf("italia_meteo_arpae_icon_2i", "icon_d2"),
                    weatherCode = 71,
                    tempSpreadC = 0.6,
                    highResModelCount = 2
                )
            }
            AnchorForecastSeries(a, hours)
        }

        val (evals, criticals) = GpxProfileEngine.evaluateContinuousProfile(
            points = pts,
            anchors = anchorSeries,
            targetDateIso = dateIso,
            departureHour = 13,
            paceMultiplier = 1.0,
            activity = ExcursionActivity.VIA_FERRATA_CLIMBING,
            pastRain72hMm = 24.0,
            sunsetMinutesFromMidnight = 16 * 60 + 45
        )
        assertEquals(pts.size, evals.size)
        assertTrue(evals.any { it.level == RiskLevel.HIGH })
        assertTrue(criticals.isNotEmpty())
        assertTrue(criticals.any { it.kind == "wind" || it.kind == "vis" || it.kind == "dark" })
    }
}
