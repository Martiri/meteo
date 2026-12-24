package it.franco.meteo

import it.franco.meteo.domain.excursion.GpxParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GpxParserTest {

    @Test
    fun parsesTrackPointsAndComputesGainAndPeak() {
        val gpx = """
            <?xml version="1.0" encoding="UTF-8"?>
            <gpx version="1.1">
              <trk>
                <name>Giro delle Cime</name>
                <trkseg>
                  <trkpt lat="46.5000" lon="12.1000"><ele>1500</ele></trkpt>
                  <trkpt lat="46.5100" lon="12.1000"><ele>2050</ele></trkpt>
                  <trkpt lat="46.5200" lon="12.1100"><ele>1800</ele></trkpt>
                </trkseg>
              </trk>
            </gpx>
        """.trimIndent()

        val summary = GpxParser.parse(gpx)
        assertNotNull(summary)
        assertEquals("Giro delle Cime", summary!!.name)
        assertEquals(1500, summary.startPoint.elevationM)
        assertEquals(2050, summary.peakPoint.elevationM)
        assertEquals(1800, summary.endPoint.elevationM)
        assertEquals(550, summary.elevationGainM)
        assertTrue(summary.distanceKm > 1.5)
    }

    @Test
    fun returnsNullOnEmptyGpx() {
        assertNull(GpxParser.parse(""))
        assertNull(GpxParser.parse("<gpx></gpx>"))
    }
}
