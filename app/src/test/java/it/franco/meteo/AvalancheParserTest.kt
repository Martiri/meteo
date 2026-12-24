package it.franco.meteo

import it.franco.meteo.data.remote.AvalancheClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AvalancheParserTest {

    private val client = AvalancheClient()

    @Test
    fun parsesValidCaamlV6Bulletin() {
        val sample = """
            {
              "bulletins": [
                {
                  "validTime": { "endTime": "2026-12-25T17:00:00Z" },
                  "regions": [{ "name": "Dolomiti Bellunesi", "regionID": "IT-34-BL-04" }],
                  "dangerRatings": [
                    { "mainValue": "moderate", "elevation": { "upperBound": "treeline" } },
                    { "mainValue": "considerable", "elevation": { "lowerBound": "treeline" } }
                  ],
                  "avalancheProblems": [
                    { "problemType": "wind_slab" },
                    { "problemType": "new_snow" }
                  ],
                  "avalancheActivity": { "highlights": "Possibili distacchi di lastroni da vento." }
                }
              ]
            }
        """.trimIndent()

        val result = client.parseCaamlV6Json(sample, "AINEVA · Veneto", "Veneto", "CC BY 4.0")
        assertNotNull(result)
        assertTrue(result!!.isOfficial)
        assertEquals(3, result.dangerLevel)
        assertEquals("Marcato", result.dangerLabel)
        assertEquals("Dolomiti Bellunesi", result.regionName)
        assertTrue(result.problems.contains("Lastroni da vento"))
        assertTrue(result.problems.contains("Neve fresca"))
    }

    @Test
    fun returnsNullOnInvalidOrEmptyJson() {
        assertNull(client.parseCaamlV6Json("{}", "AINEVA", "Veneto", "CC BY 4.0"))
        assertNull(client.parseCaamlV6Json("not-json", "AINEVA", "Veneto", "CC BY 4.0"))
    }

    @Test
    fun filtersEuregioByRegionIdPrefix() {
        val euregio = """
            {
              "bulletins": [
                {
                  "regions": [{ "name": "Alto Adige", "regionID": "IT-32-BZ-01" }],
                  "dangerRatings": [{ "mainValue": "high" }],
                  "avalancheProblems": [{ "problemType": "persistent_weak_layers" }]
                },
                {
                  "regions": [{ "name": "Trentino", "regionID": "IT-32-TN-01" }],
                  "dangerRatings": [{ "mainValue": "moderate" }],
                  "avalancheProblems": [{ "problemType": "wet_snow" }]
                },
                {
                  "regions": [{ "name": "Tirolo", "regionID": "AT-07-01" }],
                  "dangerRatings": [{ "mainValue": "considerable" }],
                  "avalancheProblems": [{ "problemType": "wind_slab" }]
                }
              ]
            }
        """.trimIndent()

        val bz = client.parseCaamlV6Json(euregio, "EUREGIO", "Alto Adige", "CC BY 4.0", regionIdPrefix = "IT-32-BZ")
        val tn = client.parseCaamlV6Json(euregio, "EUREGIO", "Trentino", "CC BY 4.0", regionIdPrefix = "IT-32-TN")
        val at = client.parseCaamlV6Json(euregio, "EUREGIO", "Tirolo", "CC BY 4.0", regionIdPrefix = "AT-07")
        val missing = client.parseCaamlV6Json(euregio, "EUREGIO", "None", "CC BY 4.0", regionIdPrefix = "IT-99")

        assertEquals(4, bz?.dangerLevel)
        assertEquals("Alto Adige", bz?.regionName)
        assertEquals(2, tn?.dangerLevel)
        assertEquals("Trentino", tn?.regionName)
        assertEquals(3, at?.dangerLevel)
        assertEquals("Tirolo", at?.regionName)
        assertNull(missing)
    }

    @Test
    fun selectsDangerRatingMatchingPeakElevation() {
        val numericBounds = """
            {
              "bulletins": [
                {
                  "regions": [{ "name": "Dolomiti", "regionID": "IT-34-BL-01" }],
                  "dangerRatings": [
                    { "mainValue": "moderate", "elevation": { "upperBound": "2000" } },
                    { "mainValue": "considerable", "elevation": { "lowerBound": "2000" } }
                  ]
                }
              ]
            }
        """.trimIndent()

        assertEquals(
            2,
            client.parseCaamlV6Json(numericBounds, "AINEVA", "Veneto", "CC BY 4.0", peakElevationM = 1500)?.dangerLevel
        )
        assertEquals(
            3,
            client.parseCaamlV6Json(numericBounds, "AINEVA", "Veneto", "CC BY 4.0", peakElevationM = 2750)?.dangerLevel
        )
        assertEquals(
            3,
            client.parseCaamlV6Json(numericBounds, "AINEVA", "Veneto", "CC BY 4.0", peakElevationM = null)?.dangerLevel
        )

        val treelineBounds = """
            {
              "bulletins": [
                {
                  "regions": [{ "name": "Dolomiti", "regionID": "IT-34-BL-01" }],
                  "dangerRatings": [
                    { "mainValue": "low", "elevation": { "upperBound": "treeline" } },
                    { "mainValue": "high", "elevation": { "lowerBound": "treeline" } }
                  ]
                }
              ]
            }
        """.trimIndent()

        assertEquals(
            1,
            client.parseCaamlV6Json(treelineBounds, "AINEVA", "Veneto", "CC BY 4.0", peakElevationM = 1400)?.dangerLevel
        )
        assertEquals(
            4,
            client.parseCaamlV6Json(treelineBounds, "AINEVA", "Veneto", "CC BY 4.0", peakElevationM = 2400)?.dangerLevel
        )
    }

    @Test
    fun resolvesBoundaryRegionsCorrectly() {
        assertTrue(client.resolveFeedTarget(46.528, 12.008)?.url?.contains("IT-34") == true)
        assertTrue(client.resolveFeedTarget(46.54, 12.14)?.url?.contains("IT-34") == true)
        assertNull(client.resolveFeedTarget(42.469, 13.565))
        assertNull(client.resolveFeedTarget(42.825, 13.275, regionHint = "Abruzzo"))
        assertTrue(client.resolveFeedTarget(42.825, 13.275)?.url?.contains("IT-57") == true)
        assertEquals("IT-32-BZ", client.resolveFeedTarget(46.498, 11.354)?.regionIdPrefix)
        assertEquals("IT-32-TN", client.resolveFeedTarget(46.23, 10.826)?.regionIdPrefix)
        assertEquals("AT-07", client.resolveFeedTarget(47.269, 11.404)?.regionIdPrefix)
        assertTrue(client.resolveFeedTarget(45.797, 6.969)?.url?.contains("IT-23") == true)
        assertNull(client.resolveFeedTarget(44.4949, 11.3426))
    }
}
