package it.franco.meteo

import it.franco.meteo.domain.consensus.ConsensusEngine
import it.franco.meteo.domain.consensus.ModelHourlySample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsensusEngineTest {

    @Test
    fun `circularMeanDeg averages 355 and 5 to 0`() {
        val mean = ConsensusEngine.circularMeanDeg(listOf(355, 5))
        assertEquals(0, mean)
    }

    @Test
    fun `computeIntegratedRainProbability reflects model agreement`() {
        val allAgree = ConsensusEngine.computeIntegratedRainProbability(
            declaredProbs = listOf(80, 90, 80, 70),
            precipAmountsMm = listOf(1.2, 0.5, 0.3, 2.0)
        )
        val oneAgrees = ConsensusEngine.computeIntegratedRainProbability(
            declaredProbs = listOf(80, 10, 10, 10),
            precipAmountsMm = listOf(0.5, 0.0, 0.0, 0.0)
        )
        assertTrue(allAgree > 80)
        assertTrue(oneAgrees < 40)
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
