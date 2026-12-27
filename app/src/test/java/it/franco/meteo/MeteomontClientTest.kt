package it.franco.meteo

import it.franco.meteo.data.remote.MeteomontClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MeteomontClientTest {

    private val client = MeteomontClient()

    @Test
    fun resolvesSectorsOnlyForMountainZonesAndSkipsPlainCity() {
        assertEquals("08" to "centrale", client.resolveSector(44.1939, 10.7011, "Emilia-Romagna", 2165))
        assertEquals("08" to "romagnolo", client.resolveSector(43.8800, 11.7173, "Emilia-Romagna", 1450))
        assertEquals("09" to "settentrionale", client.resolveSector(44.0300, 10.2200, "Toscana", 1750))
        assertNull(client.resolveSector(44.4949, 11.3426, "Emilia-Romagna", 54))
    }

    @Test
    fun parsesRealMeteomontBulletinSelectingElevationBand() {
        val sample = """
            [
              {
                "sector": "APPENNINO EMILIANO - ROMAGNOLO",
                "date": "27/12/2026",
                "northElevation": "1700",
                "southElevation": "1900",
                "situationAltitudinalDivisionLine": "1800",
                "situationAQ": {
                  "subsector": "Appennino Emiliano Centrale",
                  "dangerLevel": "3snow",
                  "snowDepth": "045",
                  "newSnowDepth": "015",
                  "snowDepthElevation": "1840",
                  "avalancheProblem": "LASTRONI DA VENTO",
                  "avalancheSituation": "NEVE A DEBOLE COESIONE E VENTO"
                },
                "situationBQ": {
                  "subsector": "Appennino Emiliano Centrale",
                  "dangerLevel": "1snow",
                  "snowDepth": "008",
                  "newSnowDepth": "000",
                  "snowDepthElevation": "1550",
                  "avalancheProblem": "NESSUN PROBLEMA VALANGHE EVIDENTE",
                  "avalancheSituation": "NO"
                }
              }
            ]
        """.trimIndent()

        val high = client.parseGradoPericoloJson(sample, "centrale", 2165)
        assertNotNull(high)
        assertTrue(high!!.isOfficial)
        assertEquals(3, high.dangerLevel)
        assertEquals("Marcato", high.dangerLabel)
        assertEquals("1700", high.snowElevationNorth)
        assertEquals("1900", high.snowElevationSouth)
        assertTrue(high.problems.any { it.contains("Lastroni", ignoreCase = true) })

        val low = client.parseGradoPericoloJson(sample, "centrale", 1500)
        assertEquals(1, low?.dangerLevel)
        assertEquals("Sotto 1800 m", low?.elevationBound)
    }

    @Test
    fun parsesNearestManualStationUsingHaversine() {
        val sample = """
            [
              {
                "nomeStazione": "PASSO PRADARENA",
                "stazioneDTO": {
                  "comune": "Ventasso", "quota": "1585", "esposizione": "NE",
                  "latitudineWGS84GD": 44.28575, "longitudineWGS84GD": 10.30161
                },
                "rilevamentiDTO": {
                  "altezzaNeve": "19", "neveCaduta24": "1", "tempMin": "-2",
                  "tempMax": "+1", "ventoInQuota": "Assente", "dataRil": "2026-12-23T00:00:00"
                }
              },
              {
                "nomeStazione": "PIANCAVALLARO",
                "stazioneDTO": {
                  "comune": "Sestola", "quota": "1840", "esposizione": "N",
                  "latitudineWGS84GD": 44.2000, "longitudineWGS84GD": 10.7100
                },
                "rilevamentiDTO": {
                  "altezzaNeve": "10", "neveCaduta24": "0", "tempMin": "-4",
                  "tempMax": "0", "ventoInQuota": "Forte da NW", "dataRil": "2026-12-27T00:00:00"
                }
              }
            ]
        """.trimIndent()
        val nearCimone = client.parseManualStationsJson(sample, 44.1939, 10.7011)
        assertNotNull(nearCimone)
        assertEquals("PIANCAVALLARO", nearCimone!!.name)
        assertEquals("10 cm", nearCimone.snowDepthCm)
        assertEquals("2026-12-27", nearCimone.observedAt)
    }
}
