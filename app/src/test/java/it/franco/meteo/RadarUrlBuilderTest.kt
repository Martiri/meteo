package it.franco.meteo

import it.franco.meteo.data.remote.RadarClient
import it.franco.meteo.domain.model.RadarSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RadarUrlBuilderTest {

    @Test
    fun `parseDpcLastEpochMs parses lastProducts array and falls back to lastProductDate`() {
        val client = RadarClient()
        val liveJson = """{"total":1,"lastProducts":[{"productType":"VMI","time":1795732800000,"period":"PT5M"}]}"""
        val legacyJson = """{"lastProductDate":1795700400000}"""
        assertEquals(1795732800000L, client.parseDpcLastEpochMs(liveJson))
        assertEquals(1795700400000L, client.parseDpcLastEpochMs(legacyJson))
    }

    @Test
    fun `buildDpcFrames generates 12 five-minute WebP frames`() {
        val client = RadarClient()
        val frames = client.buildDpcFrames(latestEpochMs = 1795700400000L, productType = "VMI", frameCount = 12)
        assertEquals(12, frames.size)
        assertEquals(RadarSource.DPC_ITALY, frames.first().source)
        assertTrue(frames.last().tileUrlTemplate.contains("/VMI/"))
        assertTrue(frames.last().tileUrlTemplate.endsWith("/vmi.webp"))
    }

    @Test
    fun `parseRainViewerJson uses color 2 and maxZoom 7`() {
        val json = """
            {
              "host": "https://tilecache.rainviewer.com",
              "radar": {
                "past": [
                  { "time": 1795700400, "path": "/v2/radar/1795700400" }
                ]
              }
            }
        """.trimIndent()
        val client = RadarClient()
        val frames = client.parseRainViewerJson(json)
        assertEquals(1, frames.size)
        assertEquals(7, frames.first().maxZoom)
        assertEquals("https://tilecache.rainviewer.com/v2/radar/1795700400/256/{z}/{x}/{y}/2/1_1.png", frames.first().tileUrlTemplate)
    }
}
