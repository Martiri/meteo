package it.franco.meteo

import it.franco.meteo.domain.excursion.AvalancheBulletin
import it.franco.meteo.domain.excursion.ExcursionActivity
import it.franco.meteo.domain.excursion.ExcursionConsensusEngine
import it.franco.meteo.domain.excursion.ExcursionMacroSlot
import it.franco.meteo.domain.excursion.ExcursionRiskEngine
import it.franco.meteo.domain.excursion.ExcursionTarget
import it.franco.meteo.domain.excursion.MountainHourlyConsensus
import it.franco.meteo.domain.excursion.MountainModelSample
import it.franco.meteo.domain.model.RiskLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExcursionRiskEngineTest {

    private fun sampleHour(
        snowfallCm: Double = 0.0,
        gustKmh: Double = 20.0,
        cape: Double = 0.0,
        visM: Double = 10000.0
    ) = MountainHourlyConsensus(
        timeIso = "2026-12-25T12:00",
        epochMs = 1_000_000L,
        tempC = -2.0,
        apparentTempC = -6.0,
        precipMm = 0.0,
        rainMm = 0.0,
        snowfallCm = snowfallCm,
        snowDepthM = 0.5,
        freezingLevelM = 1800.0,
        freezingLevelMinM = 1700.0,
        freezingLevelMaxM = 1900.0,
        snowlineM = 1500,
        visibilityM = visM,
        capeJkg = cape,
        windSpeed10mKmh = 15.0,
        windGusts10mKmh = gustKmh,
        windSpeed80mKmh = gustKmh * 0.9,
        windDirDeg = 315,
        humidityPercent = 70,
        cloudCoverPercent = 50,
        modelsUsed = listOf("meteoswiss_icon_ch1", "italia_meteo_arpae_icon_2i")
    )

    @Test
    fun officialAvalancheBulletinRaisesRiskForSkiTouring() {
        val target = ExcursionTarget("Lagazuoi", "Veneto", 46.52, 12.01, 2100, 2750)
        val bulletin = AvalancheBulletin(
            isOfficial = true,
            sourceName = "AINEVA",
            regionName = "Dolomiti",
            dangerLevel = 4,
            dangerLabel = "Forte",
            summary = "Instabilità diffusa."
        )
        val report = ExcursionRiskEngine.buildReport(
            target = target,
            activity = ExcursionActivity.SKI_TOURING,
            hourly = listOf(sampleHour()),
            officialBulletin = bulletin,
            nowEpochMs = 1_000_000L
        )
        assertEquals(RiskLevel.EXTREME, report.overallLevel)
        assertTrue(report.risks.any { it.id == "avalanche" && it.level == RiskLevel.EXTREME })
    }

    @Test
    fun windThresholdsAreStricterForPisteSkiThanRunning() {
        val target = ExcursionTarget("Test", "IT", 46.0, 11.0, 1000, 2000)
        val hours = listOf(sampleHour(gustKmh = 55.0))
        val skiReport = ExcursionRiskEngine.buildReport(
            target, ExcursionActivity.PISTE_SKI, hours, null, nowEpochMs = 1_000_000L
        )
        val runReport = ExcursionRiskEngine.buildReport(
            target, ExcursionActivity.RUNNING, hours, null, nowEpochMs = 1_000_000L
        )
        val skiWind = skiReport.risks.first { it.id == "wind" }
        val runWind = runReport.risks.first { it.id == "wind" }
        assertTrue(skiWind.level.priority > runWind.level.priority)
    }

    @Test
    fun highResModelsExcludeGfsOutliersOnFreezingLevelGustsAndWind80m() {
        val time = "2026-12-25T12:00"
        val samples = mapOf(
            time to listOf(
                MountainModelSample(
                    modelId = "meteoswiss_icon_ch1",
                    timeIso = time,
                    epochMs = 1_000_000L,
                    freezingLevelM = 2000.0,
                    windSpeed10mKmh = 20.0,
                    windGusts10mKmh = 40.0,
                    windSpeed80mKmh = 50.0
                ),
                MountainModelSample(
                    modelId = "italia_meteo_arpae_icon_2i",
                    timeIso = time,
                    epochMs = 1_000_000L,
                    freezingLevelM = 2200.0,
                    windSpeed10mKmh = 22.0,
                    windGusts10mKmh = 44.0,
                    windSpeed80mKmh = 54.0
                ),
                MountainModelSample(
                    modelId = "gfs_seamless",
                    timeIso = time,
                    epochMs = 1_000_000L,
                    freezingLevelM = 400.0,
                    windSpeed10mKmh = 8.0,
                    windGusts10mKmh = 12.0,
                    windSpeed80mKmh = 16.0
                )
            )
        )

        val merged = ExcursionConsensusEngine.merge(samples).single()
        assertTrue((merged.freezingLevelM ?: 0.0) > 1900.0)
        assertEquals(2000.0, merged.freezingLevelMinM ?: 0.0, 0.1)
        assertEquals(42.0, merged.windGusts10mKmh, 0.5)
        assertEquals(52.0, merged.windSpeed80mKmh ?: 0.0, 0.5)
    }

    @Test
    fun fallsBackToGlobalModelsWhenHighResAbsent() {
        val time = "2026-12-25T12:00"
        val samples = mapOf(
            time to listOf(
                MountainModelSample(
                    modelId = "ecmwf_ifs025",
                    timeIso = time,
                    epochMs = 1_000_000L,
                    freezingLevelM = 1800.0,
                    windGusts10mKmh = 30.0,
                    windSpeed80mKmh = 40.0
                ),
                MountainModelSample(
                    modelId = "gfs_seamless",
                    timeIso = time,
                    epochMs = 1_000_000L,
                    freezingLevelM = 1600.0,
                    windGusts10mKmh = 20.0,
                    windSpeed80mKmh = 30.0
                )
            )
        )

        val merged = ExcursionConsensusEngine.merge(samples).single()
        assertNotNull(merged.freezingLevelM)
        assertTrue((merged.freezingLevelM ?: 0.0) in 1600.0..1800.0)
        assertTrue(merged.windGusts10mKmh in 20.0..30.0)
        assertTrue((merged.windSpeed80mKmh ?: 0.0) in 30.0..40.0)
    }

    @Test
    fun blizzardWhiteoutTriggersExtremeAndMissingBulletinUsesPreliminaryEstimate() {
        val target = ExcursionTarget("Lagazuoi", "Veneto", 46.52, 12.01, 2100, 2750)
        val hours = listOf(sampleHour(snowfallCm = 15.0, gustKmh = 55.0, visM = 200.0))
        val report = ExcursionRiskEngine.buildReport(
            target = target,
            activity = ExcursionActivity.SKI_TOURING,
            hourly = hours,
            officialBulletin = null,
            nowEpochMs = 1_000_000L
        )
        assertTrue(report.risks.any { it.id == "blizzard" && it.level == RiskLevel.EXTREME })
        assertFalse(report.avalanche.isOfficial)
        assertNotNull(report.avalanche.estimatedNotice)
        assertTrue(report.risks.any { it.id == "avalanche" && it.level == RiskLevel.HIGH })
    }

    @Test
    fun tomorrowForecastAggregatesFourMacroBands() {
        val target = ExcursionTarget("Lagazuoi", "Veneto", 46.52, 12.01, 2100, 2750)
        val hours = listOf(
            sampleHour().copy(timeIso = "2026-12-25T12:00", epochMs = 1_000_000L),
            sampleHour(gustKmh = 18.0).copy(
                timeIso = "2026-12-26T02:00",
                epochMs = 2_000_000L,
                tempC = -6.0,
                apparentTempC = -9.0,
                weatherCode = 0
            ),
            sampleHour(gustKmh = 20.0).copy(
                timeIso = "2026-12-26T09:00",
                epochMs = 3_000_000L,
                tempC = -3.0,
                apparentTempC = -5.0,
                weatherCode = 2
            ),
            sampleHour(snowfallCm = 3.0, gustKmh = 58.0, visM = 250.0).copy(
                timeIso = "2026-12-26T15:00",
                epochMs = 4_000_000L,
                tempC = -4.0,
                apparentTempC = -14.0,
                weatherCode = 73
            ),
            sampleHour(gustKmh = 22.0).copy(
                timeIso = "2026-12-26T20:00",
                epochMs = 5_000_000L,
                tempC = -5.0,
                apparentTempC = -8.0,
                weatherCode = 3
            )
        )

        val report = ExcursionRiskEngine.buildReport(
            target = target,
            activity = ExcursionActivity.SKI_TOURING,
            hourly = hours,
            officialBulletin = null,
            nowEpochMs = 1_000_000L
        )
        val tomorrow = report.tomorrow
        assertNotNull(tomorrow)
        assertEquals("2026-12-26", tomorrow!!.dateIso)
        assertEquals(4, tomorrow.bands.size)
        assertEquals(
            listOf(
                ExcursionMacroSlot.NIGHT,
                ExcursionMacroSlot.MORNING,
                ExcursionMacroSlot.AFTERNOON,
                ExcursionMacroSlot.EVENING
            ),
            tomorrow.bands.map { it.slot }
        )
        assertEquals(-6.0, tomorrow.tempMinC, 0.1)
        assertEquals(-3.0, tomorrow.tempMaxC, 0.1)
        assertEquals(3.0, tomorrow.totalSnowfallCm, 0.1)
        assertEquals(58.0, tomorrow.maxGustKmh, 0.1)

        val morning = tomorrow.bands.first { it.slot == ExcursionMacroSlot.MORNING }
        val afternoon = tomorrow.bands.first { it.slot == ExcursionMacroSlot.AFTERNOON }
        assertTrue(afternoon.riskLevel.priority > morning.riskLevel.priority)
        assertNotNull(afternoon.riskHighlight)
        assertEquals(afternoon.riskLevel, tomorrow.overallLevel)
        assertEquals(1, afternoon.hours.size)
        assertEquals("2026-12-26T15:00", afternoon.hours.single().timeIso)
        assertNotNull(report.today)
        assertEquals("2026-12-25", report.today!!.dateIso)
    }

    @Test
    fun tomorrowForecastIsNullWhenNextDayMissing() {
        val target = ExcursionTarget("Test", "IT", 46.0, 11.0, 1000, 1500)
        val report = ExcursionRiskEngine.buildReport(
            target = target,
            activity = ExcursionActivity.TREKKING,
            hourly = listOf(sampleHour().copy(timeIso = "2026-12-25T12:00", epochMs = 1_000_000L)),
            officialBulletin = null,
            nowEpochMs = 1_000_000L
        )
        assertNull(report.tomorrow)
    }

    @Test
    fun consensusPrefersHighResWeatherCodeAndFallsBackPhysically() {
        val time = "2026-12-26T12:00"
        val withHighRes = mapOf(
            time to listOf(
                MountainModelSample(
                    modelId = "meteoswiss_icon_ch1",
                    timeIso = time,
                    epochMs = 1_000_000L,
                    weatherCode = 73
                ),
                MountainModelSample(
                    modelId = "gfs_seamless",
                    timeIso = time,
                    epochMs = 1_000_000L,
                    weatherCode = 0
                )
            )
        )
        assertEquals(73, ExcursionConsensusEngine.merge(withHighRes).single().weatherCode)

        val physicalFallback = mapOf(
            time to listOf(
                MountainModelSample(
                    modelId = "ecmwf_ifs025",
                    timeIso = time,
                    epochMs = 1_000_000L,
                    precipitationMm = 2.0,
                    capeJkg = 600.0
                )
            )
        )
        assertEquals(95, ExcursionConsensusEngine.merge(physicalFallback).single().weatherCode)
    }

    @Test
    fun clampsNegativePrecipAndSkipsSnowIconOnDryBand() {
        val time = "2026-12-26T20:00"
        val merged = ExcursionConsensusEngine.merge(
            mapOf(
                time to listOf(
                    MountainModelSample(
                        modelId = "meteoswiss_icon_ch1",
                        timeIso = time,
                        epochMs = 2_000_000L,
                        precipitationMm = -0.02,
                        rainMm = -0.01,
                        snowfallCm = -0.01,
                        weatherCode = 71,
                        cloudCoverPercent = 50
                    )
                )
            )
        ).single()
        assertEquals(0.0, merged.precipMm, 0.0001)
        assertEquals(0.0, merged.rainMm, 0.0001)
        assertEquals(0.0, merged.snowfallCm, 0.0001)

        val target = ExcursionTarget("Helbronner", "VdA", 45.84, 6.93, 3000, 3462)
        val report = ExcursionRiskEngine.buildReport(
            target = target,
            activity = ExcursionActivity.SKI_TOURING,
            hourly = listOf(merged),
            officialBulletin = null,
            nowEpochMs = 2_000_000L
        )
        val band = report.today?.bands?.single()
        assertNotNull(band)
        assertEquals(2, band!!.weatherCode)
    }

    @Test
    fun ferrataSummerThunderstormAndPostFloodMudOnGravelTriggerHighRisks() {
        val target = ExcursionTarget("FerrataTest", "Emilia-Romagna", 44.45, 11.35, 120, 380)
        val pastHours = (1..3).flatMap { d ->
            listOf(
                sampleHour().copy(timeIso = "2026-07-0${d}T12:00", epochMs = d * 86_400_000L, precipMm = 14.0, tempC = 24.0, humidityPercent = 80)
            )
        }
        val todayHour = sampleHour(gustKmh = 52.0, cape = 1100.0).copy(
            timeIso = "2026-07-04T14:00",
            epochMs = 4 * 86_400_000L,
            tempC = 29.0,
            apparentTempC = 32.0,
            humidityPercent = 72
        )
        val erAlert = it.franco.meteo.domain.excursion.EmiliaRomagnaAlertSummary(
            zoneCode = "C2",
            zoneLabel = "Bologna / Colli",
            title = "Allerta Arancione Idrogeologica",
            hazards = mapOf("idrogeologica" to "orange", "ghiaccio_pioggia_gela" to "green")
        )
        val ctx = it.franco.meteo.domain.excursion.ExcursionAnalysisContext(
            selectedDateIso = "2026-07-04",
            departureHour = 14,
            estimatedDurationMin = 240,
            dailyMetaByDate = mapOf("2026-07-04" to it.franco.meteo.domain.excursion.MountainDailyMeta("2026-07-04", "05:30", "17:00", 8.5)),
            regionalAlert = erAlert
        )
        val ferrataReport = ExcursionRiskEngine.buildReport(target, ExcursionActivity.VIA_FERRATA_CLIMBING, pastHours + todayHour, null, 4 * 86_400_000L, ctx)
        assertTrue(ferrataReport.risks.any { it.id == "storm" && it.level == RiskLevel.EXTREME })
        assertTrue(ferrataReport.risks.any { it.id == "daylight" && it.level == RiskLevel.HIGH })
        assertTrue(ferrataReport.risks.any { it.id == "mud_72h" && it.level.priority >= RiskLevel.HIGH.priority })
        assertTrue(ferrataReport.risks.any { it.id == "heat_thom_uv" && it.level == RiskLevel.HIGH })
        assertTrue(ferrataReport.risks.any { it.id == "er_alerts" && it.level == RiskLevel.HIGH })

        val gravelReport = ExcursionRiskEngine.buildReport(target, ExcursionActivity.ROAD_GRAVEL_CYCLING, pastHours + todayHour, null, 4 * 86_400_000L, ctx)
        assertTrue(gravelReport.risks.any { it.id == "mud_72h" && it.level == RiskLevel.EXTREME })
        assertTrue(gravelReport.risks.any { it.id == "wind" && it.level.priority >= RiskLevel.HIGH.priority })
    }

    @Test
    fun sevenDayOutlookLabelsOggiDomaniAndPicksBestDay() {
        val target = ExcursionTarget("Corno", "ER", 44.12, 10.82, 1420, 1945)
        val hours = (0L..6L).map { offset ->
            val date = java.time.LocalDate.of(2026, 12, 27).plusDays(offset)
            sampleHour(gustKmh = if (offset == 2L) 12.0 else 58.0, snowfallCm = if (offset == 2L) 0.0 else 4.0).copy(
                timeIso = "${date}T12:00",
                epochMs = (offset + 1) * 86_400_000L
            )
        }
        val report = ExcursionRiskEngine.buildReport(target, ExcursionActivity.TREKKING, hours, null, 86_400_000L)
        assertEquals(7, report.dayOutlooks.size)
        assertEquals("Oggi", report.dayOutlooks[0].shortLabel)
        assertEquals("Domani", report.dayOutlooks[1].shortLabel)
        assertTrue(report.dayOutlooks[2].isBestDay)
    }

    @Test
    fun refreezeAlertEscalatesIceRisk() {
        val target = ExcursionTarget("Cimone", "ER", 44.19, 10.70, 1500, 2165)
        val erAlert = it.franco.meteo.domain.excursion.EmiliaRomagnaAlertSummary(
            zoneCode = "E1",
            zoneLabel = "Appennino Modenese",
            title = "Allerta Arancione Pioggia che gela",
            hazards = mapOf("ghiaccio_pioggia_gela" to "orange")
        )
        val report = ExcursionRiskEngine.buildReport(
            target,
            ExcursionActivity.ALPINISM,
            listOf(sampleHour().copy(timeIso = "2026-12-27T04:00", tempC = -1.5, humidityPercent = 92)),
            null,
            1_000_000L,
            it.franco.meteo.domain.excursion.ExcursionAnalysisContext(regionalAlert = erAlert)
        )
        assertTrue(report.risks.any { it.id == "refreeze_ice" && it.level == RiskLevel.HIGH })
    }
}
