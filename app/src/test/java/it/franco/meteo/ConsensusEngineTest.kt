package it.franco.meteo

import it.franco.meteo.domain.consensus.ConsensusEngine
import it.franco.meteo.domain.consensus.ModelDailySample
import it.franco.meteo.domain.consensus.ModelHourlySample
import it.franco.meteo.domain.model.WmoCodeMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsensusEngineTest {

    @Test
    fun `circularMeanDeg averages 355 and 5 to 0`() {
        val mean = ConsensusEngine.circularMeanDeg(listOf(355, 5))
        assertEquals(0, mean)
    }

    @Test
    fun `computeIntegratedRainProbability uses median of declared probabilities`() {
        val allAgree = ConsensusEngine.computeIntegratedRainProbability(
            declaredProbs = listOf(80, 90, 80, 70),
            precipAmountsMm = listOf(1.2, 0.5, 0.3, 2.0)
        )
        val lowTrace = ConsensusEngine.computeIntegratedRainProbability(
            declaredProbs = listOf(11, 35, 42),
            precipAmountsMm = listOf(0.1, 0.3, 0.0)
        )
        val lowWithOutlierPrecip = ConsensusEngine.computeIntegratedRainProbability(
            declaredProbs = listOf(8, 6),
            precipAmountsMm = listOf(0.2, 5.1)
        )
        assertEquals(80, allAgree)
        assertEquals(35, lowTrace)
        assertEquals(7, lowWithOutlierPrecip)
    }

    @Test
    fun `computeIntegratedRainProbability falls back to model agreement when declaredProbs empty`() {
        val fallback = ConsensusEngine.computeIntegratedRainProbability(
            declaredProbs = emptyList(),
            precipAmountsMm = listOf(1.0, 0.0, 0.0, 0.0)
        )
        assertEquals(25, fallback)
    }

    @Test
    fun `mergeHourly and mergeDaily suppress rain icon when probability is at most 25 percent`() {
        val hourlySamples = mapOf(
            "2026-11-26T14:00" to listOf(
                ModelHourlySample(
                    "ecmwf_ifs025",
                    "2026-11-26T14:00",
                    1000L,
                    temperatureC = 14.0,
                    weatherCode = 61,
                    precipitationProbability = 15,
                    cloudCoverPercent = 80
                ),
                ModelHourlySample(
                    "icon_eu",
                    "2026-11-26T14:00",
                    1000L,
                    temperatureC = 15.0,
                    weatherCode = 80,
                    precipitationProbability = 20,
                    cloudCoverPercent = 85
                ),
                ModelHourlySample(
                    "gfs_seamless",
                    "2026-11-26T14:00",
                    1000L,
                    temperatureC = 13.0,
                    weatherCode = 63,
                    precipitationProbability = 10,
                    cloudCoverPercent = 75
                )
            )
        )
        val mergedHourly = ConsensusEngine.mergeHourly(hourlySamples).first()
        assertEquals(15, mergedHourly.precipitationProbability)
        assertFalse(WmoCodeMapper.isPrecipitation(mergedHourly.weatherCode))
        assertEquals(3, mergedHourly.weatherCode)

        val dailySamples = mapOf(
            "2026-11-27" to listOf(
                ModelDailySample(
                    "ecmwf_ifs025",
                    "2026-11-27",
                    weatherCode = 3,
                    tempMinC = 5.0,
                    tempMaxC = 12.0,
                    precipitationProbabilityMax = 21,
                    precipitationSumMm = 0.0
                ),
                ModelDailySample(
                    "icon_eu",
                    "2026-11-27",
                    weatherCode = 61,
                    tempMinC = 4.0,
                    tempMaxC = 11.0,
                    precipitationProbabilityMax = 20,
                    precipitationSumMm = 0.4
                ),
                ModelDailySample(
                    "gfs_seamless",
                    "2026-11-27",
                    weatherCode = 61,
                    tempMinC = 5.0,
                    tempMaxC = 13.0,
                    precipitationProbabilityMax = 18,
                    precipitationSumMm = 0.0
                )
            )
        )
        val mergedDaily = ConsensusEngine.mergeDaily(dailySamples).first()
        assertEquals(20, mergedDaily.precipitationProbabilityMax)
        assertFalse(WmoCodeMapper.isPrecipitation(mergedDaily.weatherCode))
        assertEquals(3, mergedDaily.weatherCode)
    }

    @Test
    fun `mergeHourly keeps rain icon when probability is at least 50 percent`() {
        val hourlySamples = mapOf(
            "2026-11-26T14:00" to listOf(
                ModelHourlySample("ecmwf_ifs025", "2026-11-26T14:00", 1000L, temperatureC = 14.0, weatherCode = 61, precipitationProbability = 80),
                ModelHourlySample("icon_eu", "2026-11-26T14:00", 1000L, temperatureC = 15.0, weatherCode = 3, precipitationProbability = 70),
                ModelHourlySample("gfs_seamless", "2026-11-26T14:00", 1000L, temperatureC = 13.0, weatherCode = 3, precipitationProbability = 60)
            )
        )
        val mergedHourly = ConsensusEngine.mergeHourly(hourlySamples).first()
        assertEquals(70, mergedHourly.precipitationProbability)
        assertTrue(WmoCodeMapper.isPrecipitation(mergedHourly.weatherCode))
    }

    @Test
    fun `mergeHourly computes median temperature and handles missing regional model`() {
        val samples = mapOf(
            "2026-11-26T14:00" to listOf(
                ModelHourlySample("ecmwf_ifs025", "2026-11-26T14:00", 1000L, temperatureC = 14.0, precipitationMm = 0.2, precipitationProbability = 80),
                ModelHourlySample("icon_eu", "2026-11-26T14:00", 1000L, temperatureC = 15.0, precipitationMm = 0.4, precipitationProbability = 70),
                ModelHourlySample("gfs_seamless", "2026-11-26T14:00", 1000L, temperatureC = 13.0, precipitationMm = 0.0, precipitationProbability = 30)
            )
        )
        val merged = ConsensusEngine.mergeHourly(samples)
        assertEquals(1, merged.size)
        assertEquals(14.0, merged.first().temperatureC, 0.01)
    }
}
