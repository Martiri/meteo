package it.franco.meteo

import it.franco.meteo.data.remote.AirQualityClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class AirQualityParserTest {

    @Test
    fun `parseAirQualityJson selects closest current hour and slices 24h uv`() {
        val times = (0 until 30).joinToString(",") { idx ->
            val day = if (idx < 24) "2026-11-27" else "2026-11-28"
            val hour = (idx % 24).toString().padStart(2, '0')
            "\"${day}T$hour:00\""
        }
        val aqis = (0 until 30).joinToString(",") { (20 + it).toString() }
        val pm25 = (0 until 30).joinToString(",") { (10.0 + it).toString() }
        val uvs = (0 until 30).joinToString(",") { (it * 0.1).toString() }
        val grass = (0 until 30).joinToString(",") { if (it == 11) "12.5" else "0.0" }

        val json = """
            {
              "hourly": {
                "time": [$times],
                "european_aqi": [$aqis],
                "pm2_5": [$pm25],
                "pm10": [$pm25],
                "nitrogen_dioxide": [$pm25],
                "ozone": [$pm25],
                "uv_index": [$uvs],
                "grass_pollen": [$grass]
              }
            }
        """.trimIndent()

        val targetMs = LocalDateTime.of(2026, 11, 27, 11, 15)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

        val parsed = AirQualityClient().parseAirQualityJson(json, nowEpochMs = targetMs)
        assertNotNull(parsed)
        assertEquals(31, parsed!!.europeanAqi)
        assertEquals(21.0, parsed.pm25, 0.01)
        assertEquals(1.1, parsed.uvIndexCurrent, 0.01)
        assertEquals(19, parsed.hourlyUv.size)
        assertEquals("11:00", parsed.hourlyUv.first().hourLabel)
        assertEquals(1, parsed.pollens.size)
        assertEquals("Graminacee", parsed.pollens.first().name)
    }
}
