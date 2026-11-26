package it.franco.meteo

import it.franco.meteo.data.remote.AlertsClient
import it.franco.meteo.domain.model.AlertSeverity
import org.junit.Assert.assertEquals
import org.junit.Test

class AlertsParserTest {

    @Test
    fun `mapSeverity maps Italian and CAP severities correctly`() {
        val client = AlertsClient()
        assertEquals(AlertSeverity.RED, client.mapSeverity("Extreme", "Allerta Rossa"))
        assertEquals(AlertSeverity.ORANGE, client.mapSeverity("Severe", "Allerta Arancione"))
        assertEquals(AlertSeverity.YELLOW, client.mapSeverity("Moderate", "Allerta Gialla"))
    }
}
