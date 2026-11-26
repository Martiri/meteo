package it.franco.meteo

import it.franco.meteo.data.remote.OpenMeteoClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenMeteoParserTest {

    @Test
    fun `parseMultiModelJson extracts suffixed model series`() {
        val json = """
            {
              "hourly": {
                "time": ["2026-11-26T14:00"],
                "temperature_2m_ecmwf_ifs025": [14.2],
                "precipitation_ecmwf_ifs025": [0.5],
                "temperature_2m_icon_eu": [13.8],
                "precipitation_icon_eu": [0.2],
                "temperature_2m_meteofrance_arome_france_hd": [null],
                "precipitation_meteofrance_arome_france_hd": [null],
                "temperature_2m_gfs_seamless": [14.0],
                "precipitation_gfs_seamless": [0.0]
              },
              "daily": {
                "time": ["2026-11-26"],
                "temperature_2m_min_ecmwf_ifs025": [9.0],
                "temperature_2m_max_ecmwf_ifs025": [16.0]
              }
            }
        """.trimIndent()

        val client = OpenMeteoClient()
        val parsed = client.parseMultiModelJson(json)
        val samples = parsed.hourlyByTime["2026-11-26T14:00"]
        assertEquals(3, samples?.size)
        assertTrue(parsed.dailyByDate.containsKey("2026-11-26"))
    }
}
