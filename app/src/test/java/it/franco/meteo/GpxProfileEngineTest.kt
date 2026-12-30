package it.franco.meteo

import it.franco.meteo.domain.excursion.AnchorForecastSeries
import it.franco.meteo.domain.excursion.ExcursionActivity
import it.franco.meteo.domain.excursion.GpxParser
import it.franco.meteo.domain.excursion.GpxPoint
import it.franco.meteo.domain.excursion.GpxProfileEngine
import it.franco.meteo.domain.excursion.MountainDailyMeta
import it.franco.meteo.domain.excursion.MountainHourlyConsensus
import it.franco.meteo.domain.excursion.MultiDayProfileConfig
import it.franco.meteo.domain.excursion.RoutePresetsCatalog
import it.franco.meteo.domain.excursion.RouteStage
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

    @Test
    fun manualAvgSpeedMatchesTargetTotalDurationAndWeightsSlope() {
        val points = listOf(
            GpxPoint(44.10, 10.80, 1000, distanceKm = 0.0),
            GpxPoint(44.11, 10.81, 1600, distanceKm = 5.0),
            GpxPoint(44.12, 10.82, 1000, distanceKm = 10.0)
        )
        val offsets = GpxProfileEngine.computeCumulativeOffsetsMin(
            points = points,
            activity = ExcursionActivity.TREKKING,
            paceMultiplier = 1.0,
            customAvgSpeedKmh = 5.0
        )
        assertEquals(120.0, offsets.last(), 0.01)
        val uphillMin = offsets[1] - offsets[0]
        val downhillMin = offsets[2] - offsets[1]
        assertTrue("Uphill ($uphillMin m) should be slower than downhill ($downhillMin m)", uphillMin > downhillMin)
    }

    @Test
    fun multiDayProfileEvaluatesEachStageOnAssignedDateAndHour() {
        val points = listOf(
            GpxPoint(44.10, 10.80, 1200, distanceKm = 0.0),
            GpxPoint(44.11, 10.81, 1500, distanceKm = 4.0),
            GpxPoint(44.12, 10.82, 1800, distanceKm = 8.0),
            GpxPoint(44.13, 10.83, 1400, distanceKm = 12.0)
        )
        val d1 = "2026-12-28"
        val d2 = "2026-12-29"
        val hours = (0..23).flatMap { h ->
            val hh = h.toString().padStart(2, '0')
            listOf(
                MountainHourlyConsensus(
                    timeIso = "${d1}T$hh:00", epochMs = h * 3_600_000L, tempC = 5.0, apparentTempC = 4.0,
                    precipMm = 0.0, rainMm = 0.0, snowfallCm = 0.0, snowDepthM = 0.0,
                    freezingLevelM = 2800.0, freezingLevelMinM = 2700.0, freezingLevelMaxM = 2900.0,
                    snowlineM = 2500, visibilityM = 10000.0, capeJkg = 0.0,
                    windSpeed10mKmh = 10.0, windGusts10mKmh = 15.0, windSpeed80mKmh = 18.0,
                    windDirDeg = 180, humidityPercent = 50, cloudCoverPercent = 20,
                    modelsUsed = listOf("icon_eu")
                ),
                MountainHourlyConsensus(
                    timeIso = "${d2}T$hh:00", epochMs = (24 + h) * 3_600_000L, tempC = -2.0, apparentTempC = -8.0,
                    precipMm = 1.0, rainMm = 0.0, snowfallCm = 1.5, snowDepthM = 0.2,
                    freezingLevelM = 1200.0, freezingLevelMinM = 1100.0, freezingLevelMaxM = 1300.0,
                    snowlineM = 1000, visibilityM = 300.0, capeJkg = 0.0,
                    windSpeed10mKmh = 35.0, windGusts10mKmh = 65.0, windSpeed80mKmh = 72.0,
                    windDirDeg = 315, humidityPercent = 95, cloudCoverPercent = 100,
                    modelsUsed = listOf("icon_eu")
                )
            )
        }
        val stages = listOf(
            RouteStage("s1", "Tappa 1", 0.0, 4.0, d1, departureHour = 8),
            RouteStage("s2", "Tappa 2", 4.0, 12.0, d2, departureHour = 9)
        )
        val result = GpxProfileEngine.evaluateMultiDayProfile(
            MultiDayProfileConfig(
                points = points,
                stages = stages,
                anchors = listOf(AnchorForecastSeries(points.first(), hours), AnchorForecastSeries(points.last(), hours)),
                dailyMetaByDate = mapOf(
                    d1 to MountainDailyMeta(d1, sunsetIso = "${d1}T16:45"),
                    d2 to MountainDailyMeta(d2, sunsetIso = "${d2}T16:46")
                ),
                paceMultiplier = 1.0,
                globalCustomAvgSpeedKmh = null,
                activity = ExcursionActivity.TREKKING,
                pastRain72hMm = 0.0
            )
        )
        assertEquals(2, result.stageSummaries.size)
        assertEquals(d1, result.stageSummaries[0].stage.dateIso)
        assertEquals("08:00", result.stageSummaries[0].startEtaLabel)
        assertEquals(RiskLevel.LOW, result.stageSummaries[0].overallLevel)
        assertEquals(d2, result.stageSummaries[1].stage.dateIso)
        assertEquals("09:00", result.stageSummaries[1].startEtaLabel)
        assertEquals(RiskLevel.HIGH, result.stageSummaries[1].overallLevel)
    }

    @Test
    fun parsesCustomDepartureTimesCorrectly() {
        assertEquals(450, GpxProfileEngine.parseTimeToMinutes("07:30"))
        assertEquals(450, GpxProfileEngine.parseTimeToMinutes("7:30"))
        assertEquals(450, GpxProfileEngine.parseTimeToMinutes("07.30"))
        assertEquals(450, GpxProfileEngine.parseTimeToMinutes("0730"))
        assertEquals(420, GpxProfileEngine.parseTimeToMinutes("7"))
        assertEquals(0, GpxProfileEngine.parseTimeToMinutes("00:00"))
        assertEquals(1439, GpxProfileEngine.parseTimeToMinutes("23:59"))
        assertEquals(null, GpxProfileEngine.parseTimeToMinutes(""))
        assertEquals(null, GpxProfileEngine.parseTimeToMinutes("24:00"))
        assertEquals(null, GpxProfileEngine.parseTimeToMinutes("12:60"))
        assertEquals(null, GpxProfileEngine.parseTimeToMinutes("abc"))
    }

    @Test
    fun customDepartureMinutesPropagatesToContinuousAndMultiDayProfiles() {
        val points = listOf(
            GpxPoint(44.10, 10.80, 1200, distanceKm = 0.0),
            GpxPoint(44.12, 10.82, 1600, distanceKm = 6.0)
        )
        val dateIso = "2026-12-28"
        val hours = (0..23).map { h ->
            val hh = h.toString().padStart(2, '0')
            MountainHourlyConsensus(
                timeIso = "${dateIso}T$hh:00", epochMs = h * 3_600_000L, tempC = 4.0, apparentTempC = 3.0,
                precipMm = 0.0, rainMm = 0.0, snowfallCm = 0.0, snowDepthM = 0.0,
                freezingLevelM = 2400.0, freezingLevelMinM = 2300.0, freezingLevelMaxM = 2500.0,
                snowlineM = 2100, visibilityM = 10000.0, capeJkg = 0.0,
                windSpeed10mKmh = 12.0, windGusts10mKmh = 18.0, windSpeed80mKmh = 20.0,
                windDirDeg = 180, humidityPercent = 55, cloudCoverPercent = 25,
                modelsUsed = listOf("icon_eu")
            )
        }
        val anchors = listOf(AnchorForecastSeries(points.first(), hours), AnchorForecastSeries(points.last(), hours))
        val (evals, _) = GpxProfileEngine.evaluateContinuousProfile(
            points = points,
            anchors = anchors,
            targetDateIso = dateIso,
            departureHour = 8,
            paceMultiplier = 1.0,
            activity = ExcursionActivity.TREKKING,
            pastRain72hMm = 0.0,
            sunsetMinutesFromMidnight = 16 * 60 + 45,
            departureMinutes = 450
        )
        assertEquals(450, evals.first().etaMinutesFromMidnight)
        assertEquals("07:30", evals.first().etaLabel)

        val customStage = RouteStage("s1", "Tappa 1", 0.0, 6.0, dateIso, departureHour = 8, departureMinutes = 405)
        val legacyStage = RouteStage("s2", "Tappa 2", 0.0, 6.0, dateIso, departureHour = 9, departureMinutes = null)
        assertEquals(540, legacyStage.effectiveDepartureMinutes)
        val multi = GpxProfileEngine.evaluateMultiDayProfile(
            MultiDayProfileConfig(
                points = points,
                stages = listOf(customStage),
                anchors = anchors,
                dailyMetaByDate = mapOf(dateIso to MountainDailyMeta(dateIso, sunsetIso = "${dateIso}T16:45")),
                paceMultiplier = 1.0,
                globalCustomAvgSpeedKmh = null,
                activity = ExcursionActivity.TREKKING,
                pastRain72hMm = 0.0
            )
        )
        assertEquals("06:45", multi.stageSummaries.first().startEtaLabel)
    }
}
