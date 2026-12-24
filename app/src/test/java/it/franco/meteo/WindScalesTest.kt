package it.franco.meteo

import it.franco.meteo.domain.model.RiskLevel
import it.franco.meteo.domain.model.WindScales
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class WindScalesTest {

    @Test
    fun beaufortScaleMapsCorrectly() {
        assertEquals(0, WindScales.beaufortForKmh(0.5).force)
        assertEquals(4, WindScales.beaufortForKmh(24.0).force)
        assertEquals(7, WindScales.beaufortForKmh(55.0).force)
        assertEquals(RiskLevel.HIGH, WindScales.beaufortForKmh(65.0).severity)
        assertEquals(12, WindScales.beaufortForKmh(130.0).force)
    }

    @Test
    fun windAlertThresholdsTriggerExpectedSeverity() {
        assertNull(WindScales.windAlertForGusts(35.0))
        val mod = WindScales.windAlertForGusts(55.0)
        assertNotNull(mod)
        assertEquals(RiskLevel.MODERATE, mod?.severity)

        val high = WindScales.windAlertForGusts(80.0)
        assertEquals(RiskLevel.HIGH, high?.severity)

        val ext = WindScales.windAlertForGusts(105.0)
        assertEquals(RiskLevel.EXTREME, ext?.severity)
    }
}
