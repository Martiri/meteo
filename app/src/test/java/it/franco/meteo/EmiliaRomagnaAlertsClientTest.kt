package it.franco.meteo

import it.franco.meteo.data.remote.EmiliaRomagnaAlertsClient
import it.franco.meteo.domain.model.AlertSeverity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmiliaRomagnaAlertsClientTest {

    private val client = EmiliaRomagnaAlertsClient()

    @Test
    fun resolvesOfficialZonesForBolognaAndAppennino() {
        assertEquals("C2", client.resolveZoneCode(44.4949, 11.3426, "Emilia-Romagna", 54))
        assertEquals("C1", client.resolveZoneCode(44.1200, 10.8250, "Emilia-Romagna", 1945))
        assertEquals("E1", client.resolveZoneCode(44.1939, 10.7011, "Emilia-Romagna", 2165))
        assertEquals("A1", client.resolveZoneCode(43.8800, 11.8200, "Emilia-Romagna", 1450))
        assertNull(client.resolveZoneCode(45.797, 6.969, "Valle d'Aosta", 1200))
        assertNull(client.resolveZoneCode(46.528, 12.008, "Veneto", 2750))
    }

    @Test
    fun parsesAllertaJsonAndConvertsActiveHazardsToWeatherAlerts() {
        val sample = """
            {
              "dataInizio": "Dec 27, 2026 12:00:00 AM",
              "dataFine": "Dec 28, 2026 12:00:00 AM",
              "titolo": "Bollettino 201/2026: allerta arancione idrogeologica",
              "descrizionemeteo": "<b>Piogge diffuse</b> su Appennino.",
              "C1": {
                "idrogeologica": "orange",
                "idraulica": "yellow",
                "vento": "yellow",
                "temporali": "green",
                "neve": "green",
                "ghiaccio_pioggia_gela": "orange",
                "temperature_estreme": "green"
              }
            }
        """.trimIndent()
        val parsed = client.parseStatoAllertaJson(sample, "C1")
        assertNotNull(parsed)
        assertEquals("orange", parsed!!.maxSeverity)
        assertEquals("Piogge diffuse su Appennino.", parsed.description)

        val alerts = client.toWeatherAlerts(parsed)
        assertEquals(4, alerts.size)
        assertTrue(alerts.any { it.severity == AlertSeverity.ORANGE && it.event.contains("Idrogeologica") })
        assertTrue(alerts.any { it.severity == AlertSeverity.ORANGE && it.event.contains("gela") })
        assertTrue(alerts.any { it.severity == AlertSeverity.YELLOW && it.event.contains("Vento") })
    }

    @Test
    fun parsesStatoValangheJson() {
        val sample = """
            {
              "appennino_centrale": "yellow",
              "appennino_romagnolo": "green",
              "appennino_occidentale": ""
            }
        """.trimIndent()
        assertEquals("yellow", client.parseStatoValangheJson(sample, "appennino_centrale"))
        assertEquals("green", client.parseStatoValangheJson(sample, "appennino_romagnolo"))
        assertNull(client.parseStatoValangheJson(sample, "appennino_occidentale"))
    }
}
