package it.franco.meteo

import it.franco.meteo.domain.consensus.ConsensusEngine
import it.franco.meteo.domain.consensus.ModelDailySample
import it.franco.meteo.domain.consensus.ModelHourlySample
import it.franco.meteo.domain.consensus.PrecipModelInput
import it.franco.meteo.domain.excursion.ExcursionConsensusEngine
import it.franco.meteo.domain.excursion.MountainHourlyConsensus
import it.franco.meteo.domain.model.RiskLevel
import it.franco.meteo.domain.model.WmoCodeMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsensusEngineTest {

    @Test
    fun `circularMeanDeg averages 355 and 5 to 0`() {
        val mean = ConsensusEngine.circularMeanDeg(listOf(355, 5))
        assertEquals(0, mean)
    }

    @Test
    fun `computeWeightedPrecipProbability weights European models higher than GFS and blends extra mm`() {
        val prob = ConsensusEngine.computeWeightedPrecipProbability(
            inputs = listOf(
                PrecipModelInput("ecmwf_ifs025", declaredProb = 10, precipMm = 0.0),
                PrecipModelInput("icon_eu", declaredProb = 10, precipMm = 0.0),
                PrecipModelInput("gfs_seamless", declaredProb = 90, precipMm = 1.0),
                PrecipModelInput("meteofrance_arome_france_hd", declaredProb = null, precipMm = 0.0)
            )
        )
        assertTrue("Expected European models to dominate GFS outlier, got $prob", prob < 30)
    }

    @Test
    fun `computeWeightedPrecipProbability handles snow cm when declared probs are absent`() {
        val prob = ConsensusEngine.computeWeightedPrecipProbability(
            inputs = listOf(
                PrecipModelInput("meteofrance_arome_france_hd", declaredProb = null, precipMm = 0.0, snowfallCm = 0.4),
                PrecipModelInput("met_norway", declaredProb = null, precipMm = 0.0, snowfallCm = 0.0)
            )
        )
        assertTrue(prob in 50..60)
    }

    @Test
    fun `mergeHourly suppresses rain icon at or below 35 percent`() {
        val hourlySamples = mapOf(
            "2026-11-26T14:00" to listOf(
                ModelHourlySample(
                    "ecmwf_ifs025", "2026-11-26T14:00", 1000L,
                    temperatureC = 14.0, weatherCode = 61, precipitationProbability = 25, cloudCoverPercent = 80
                ),
                ModelHourlySample(
                    "icon_eu", "2026-11-26T14:00", 1000L,
                    temperatureC = 15.0, weatherCode = 80, precipitationProbability = 30, cloudCoverPercent = 85
                ),
                ModelHourlySample(
                    "gfs_seamless", "2026-11-26T14:00", 1000L,
                    temperatureC = 13.0, weatherCode = 63, precipitationProbability = 20, cloudCoverPercent = 75
                )
            )
        )
        val merged = ConsensusEngine.mergeHourly(hourlySamples).first()
        assertFalse(WmoCodeMapper.isPrecipitation(merged.weatherCode))
        assertEquals(3, merged.weatherCode)
    }

    @Test
    fun `intermediate band uses weighted family vote to avoid single wet outlier on 1-1-1 tie`() {
        val hourlySamples = mapOf(
            "2026-11-27T14:00" to listOf(
                ModelHourlySample("ecmwf_ifs025", "2026-11-27T14:00", 1000L, temperatureC = 9.0, weatherCode = 51, precipitationProbability = 42),
                ModelHourlySample("icon_eu", "2026-11-27T14:00", 1000L, temperatureC = 9.0, weatherCode = 45, precipitationProbability = 40),
                ModelHourlySample("gfs_seamless", "2026-11-27T14:00", 1000L, temperatureC = 9.0, weatherCode = 3, precipitationProbability = 40)
            )
        )
        val merged = ConsensusEngine.mergeHourly(hourlySamples).first()
        assertEquals(45, merged.weatherCode)
    }

    @Test
    fun `high probability uses snow fallback 71 when cold and no precip code present`() {
        val hourlySamples = mapOf(
            "2026-12-20T14:00" to listOf(
                ModelHourlySample(
                    "ecmwf_ifs025", "2026-12-20T14:00", 1000L,
                    temperatureC = 0.2, weatherCode = 3, precipitationProbability = 70, snowfallCm = 0.5
                ),
                ModelHourlySample(
                    "icon_eu", "2026-12-20T14:00", 1000L,
                    temperatureC = 0.4, weatherCode = 3, precipitationProbability = 65, snowfallCm = 0.4
                )
            )
        )
        val merged = ConsensusEngine.mergeHourly(hourlySamples).first()
        assertEquals(71, merged.weatherCode)
        assertTrue(merged.snowfallCm >= 0.4)
    }

    @Test
    fun `mergeDaily uses daytime hourly consensus when available to ignore overnight showers`() {
        val date = "2026-11-28"
        val hourly = (0..23).map { h ->
            val iso = "${date}T${h.toString().padStart(2, '0')}:00"
            val isNightRain = h <= 3
            it.franco.meteo.domain.model.HourlyForecast(
                timeIso = iso,
                epochMs = h * 3_600_000L,
                temperatureC = 7.0,
                apparentTemperatureC = 6.0,
                weatherCode = if (isNightRain) 61 else 1,
                isDay = h in 7..17,
                precipitationProbability = if (isNightRain) 60 else 5,
                precipitationMm = if (isNightRain) 0.5 else 0.0,
                snowfallCm = 0.0,
                windSpeedKmh = 10.0,
                windGustsKmh = 15.0,
                windDirectionDeg = 315,
                humidityPercent = 80,
                pressureHpa = 1020.0,
                uvIndex = 1.0
            )
        }
        val dailySamples = mapOf(
            date to listOf(
                ModelDailySample(
                    "ecmwf_ifs025", date, weatherCode = 61,
                    tempMinC = 4.0, tempMaxC = 9.0, precipitationProbabilityMax = 60, precipitationSumMm = 2.0
                ),
                ModelDailySample(
                    "icon_eu", date, weatherCode = 61,
                    tempMinC = 4.0, tempMaxC = 9.0, precipitationProbabilityMax = 60, precipitationSumMm = 2.0
                )
            )
        )
        val mergedDaily = ConsensusEngine.mergeDaily(dailySamples, hourly).first()
        assertEquals(5, mergedDaily.precipitationProbabilityMax)
        assertEquals(1, mergedDaily.weatherCode)
    }

    @Test
    fun `formatHeroSubtitle hides low probabilities and formats rain and snow amounts`() {
        assertEquals("Coperto", WmoCodeMapper.formatHeroSubtitle(3, 10))
        assertEquals("Coperto · Possibili piogge 30%", WmoCodeMapper.formatHeroSubtitle(3, 30, precipMm = 0.0))
        assertEquals("Pioggia debole · Pioggia 65% · 1,4 mm", WmoCodeMapper.formatHeroSubtitle(61, 65, precipMm = 1.4))
        assertEquals("Neve moderata · Neve 75% · 2,5 cm", WmoCodeMapper.formatHeroSubtitle(73, 75, snowfallCm = 2.5, temperatureC = -1.0))
    }

    @Test
    fun `weightedStdDevOrNull handles fewer than two samples and identical temperatures`() {
        assertNull(ConsensusEngine.weightedStdDevOrNull(emptyList()))
        assertNull(ConsensusEngine.weightedStdDevOrNull(listOf("ecmwf_ifs025" to 10.0)))
        assertEquals(
            0.0,
            ConsensusEngine.weightedStdDevOrNull(listOf("ecmwf_ifs025" to 10.0, "icon_eu" to 10.0))!!,
            1e-6
        )
    }

    @Test
    fun `weightedStdDevOrNull dampens single low-weight gfs outlier compared to raw semi-range`() {
        val values = listOf(
            "italia_meteo_arpae_icon_2i" to 10.0,
            "meteoswiss_icon_ch1" to 10.0,
            "icon_d2" to 10.0,
            "ecmwf_ifs025" to 10.0,
            "icon_eu" to 10.0,
            "gfs_seamless" to 14.0
        )
        val spread = ConsensusEngine.weightedStdDevOrNull(values)!!
        assertTrue("Expected GFS outlier to be damped below 1.6 C, got $spread", spread < ConsensusEngine.SPREAD_MODERATE_MAX_C)
    }

    @Test
    fun `weightedStdDevOrNull reports high spread on broad high-res divergence`() {
        val values = listOf(
            "italia_meteo_arpae_icon_2i" to 8.0,
            "meteoswiss_icon_ch1" to 8.5,
            "meteofrance_arome_france_hd" to 14.0,
            "icon_eu" to 13.5
        )
        val spread = ConsensusEngine.weightedStdDevOrNull(values)!!
        assertTrue("Expected high spread > 1.6 C, got $spread", spread > ConsensusEngine.SPREAD_MODERATE_MAX_C)
    }

    @Test
    fun `computeModelSpread maps weighted std dev thresholds to LOW MODERATE HIGH`() {
        fun hourWithSpread(spread: Double) = MountainHourlyConsensus(
            timeIso = "2027-01-02T12:00",
            epochMs = 1000L,
            tempC = 10.0,
            apparentTempC = 9.0,
            precipMm = 0.0,
            rainMm = 0.0,
            snowfallCm = 0.0,
            snowDepthM = null,
            freezingLevelM = null,
            freezingLevelMinM = null,
            freezingLevelMaxM = null,
            snowlineM = null,
            visibilityM = null,
            capeJkg = null,
            windSpeed10mKmh = 10.0,
            windGusts10mKmh = 15.0,
            windSpeed80mKmh = null,
            windDirDeg = 0,
            humidityPercent = 60,
            cloudCoverPercent = 20,
            modelsUsed = listOf("italia_meteo_arpae_icon_2i", "meteoswiss_icon_ch1"),
            weatherCode = 1,
            tempSpreadC = spread,
            highResModelCount = 2
        )
        assertEquals(RiskLevel.LOW, ExcursionConsensusEngine.computeModelSpread(listOf(hourWithSpread(0.8))).level)
        assertEquals(RiskLevel.MODERATE, ExcursionConsensusEngine.computeModelSpread(listOf(hourWithSpread(1.2))).level)
        assertEquals(RiskLevel.HIGH, ExcursionConsensusEngine.computeModelSpread(listOf(hourWithSpread(1.7))).level)
    }
}
