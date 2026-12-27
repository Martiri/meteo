package it.franco.meteo

import it.franco.meteo.data.remote.ArpaeStationClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ArpaeStationClientTest {

    private val client = ArpaeStationClient()

    @Test
    fun parsesNearestLiveArpaeSensorsAndConvertsKelvinAndMs() {
        val tempJson = """
            [
              {"time":"1798380000000"},
              {"nomestaz":"Bologna idrografico","lat":"4449972","lon":"1134611","value":278.15},
              {"nomestaz":"Porretta Terme","lat":"4415404","lon":"1097730","value":281.65}
            ]
        """.trimIndent()
        val rhJson = """
            [
              {"time":"1798380000000"},
              {"nomestaz":"Bologna idrografico","lat":"4449972","lon":"1134611","value":82}
            ]
        """.trimIndent()
        val rainJson = """
            [
              {"time":"1798380000000"},
              {"nomestaz":"Bologna San Luca","lat":"4447870","lon":"1129836","value":1.2}
            ]
        """.trimIndent()
        val windJson = """
            [
              {"time":"1798380000000"},
              {"nomestaz":"Bologna Torre Asinelli","lat":"4449420","lon":"1134677","value":5.0}
            ]
        """.trimIndent()

        val reading = client.parseNearestReading(tempJson, rhJson, rainJson, windJson, 44.4949, 11.3426)
        assertNotNull(reading)
        assertEquals("Bologna idrografico", reading!!.stationName)
        assertEquals(5.0, reading.temperatureC ?: 0.0, 0.1)
        assertEquals(82, reading.humidityPercent)
        assertEquals(1.2, reading.rain1hMm ?: 0.0, 0.1)
        assertEquals(18.0, reading.windSpeedKmh ?: 0.0, 0.1)
    }

    @Test
    fun returnsNullWhenNoStationWithinMaxDistance() {
        val farTemp = """
            [{"time":"1798380000000"},{"nomestaz":"Rimini","lat":"4406780","lon":"1256950","value":280.15}]
        """.trimIndent()
        assertNull(client.parseNearestReading(farTemp, null, null, null, 44.4949, 11.3426, maxDistanceKm = 20.0))
    }
}
