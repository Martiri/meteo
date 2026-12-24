package it.franco.meteo

import it.franco.meteo.domain.excursion.AvalancheBulletin
import it.franco.meteo.domain.excursion.ExcursionActivity
import it.franco.meteo.domain.excursion.ExcursionConsensusEngine
import it.franco.meteo.domain.excursion.ExcursionRiskEngine
import it.franco.meteo.domain.excursion.ExcursionTarget
import it.franco.meteo.domain.excursion.MountainHourlyConsensus
import it.franco.meteo.domain.excursion.MountainModelSample
import it.franco.meteo.domain.model.RiskLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
}
