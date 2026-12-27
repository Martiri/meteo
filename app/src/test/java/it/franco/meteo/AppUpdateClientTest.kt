package it.franco.meteo

import it.franco.meteo.data.remote.AppUpdateClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateClientTest {

    @Test
    fun isRemoteNewer_comparesNumericSegmentsCorrectly() {
        assertTrue(AppUpdateClient.isRemoteNewer("2.1.2", "2.1.3"))
        assertTrue(AppUpdateClient.isRemoteNewer("2.1.2", "2.2.0"))
        assertTrue(AppUpdateClient.isRemoteNewer("2.1.2", "3.0.0"))
        assertTrue(AppUpdateClient.isRemoteNewer("2.1.2", "2.1.10"))
        assertTrue(AppUpdateClient.isRemoteNewer("v2.1.2", "v2.1.3"))
        assertTrue(AppUpdateClient.isRemoteNewer("2.1", "2.1.1"))
        assertTrue(AppUpdateClient.isRemoteNewer("2.1.2-beta", "2.1.3"))

        assertFalse(AppUpdateClient.isRemoteNewer("2.1.2", "2.1.2"))
        assertFalse(AppUpdateClient.isRemoteNewer("2.1.3", "2.1.2"))
        assertFalse(AppUpdateClient.isRemoteNewer("2.1.10", "2.1.2"))
        assertFalse(AppUpdateClient.isRemoteNewer("2.1.2", ""))
        assertFalse(AppUpdateClient.isRemoteNewer("2.1.2", "invalid"))
    }

    @Test
    fun parseReleaseJson_prefersVersionedMeteoApk() {
        val json = """
            {
              "tag_name": "v2.2.0",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/Martiri/meteo/releases/tag/v2.2.0",
              "body": "### Meteo v2.2.0\n\n- Aggiornamento automatico\n- Fix vari",
              "assets": [
                {
                  "name": "meteo-latest.apk",
                  "browser_download_url": "https://github.com/Martiri/meteo/releases/download/v2.2.0/meteo-latest.apk"
                },
                {
                  "name": "Meteo-v2.2.0.apk",
                  "browser_download_url": "https://github.com/Martiri/meteo/releases/download/v2.2.0/Meteo-v2.2.0.apk"
                }
              ]
            }
        """.trimIndent()

        val result = AppUpdateClient.parseReleaseJson(json, "2.1.3")
        assertNotNull(result)
        assertEquals("2.2.0", result?.latestVersion)
        assertEquals(
            "https://github.com/Martiri/meteo/releases/download/v2.2.0/Meteo-v2.2.0.apk",
            result?.downloadUrl
        )
        assertEquals("https://github.com/Martiri/meteo/releases/tag/v2.2.0", result?.releasePageUrl)
        assertEquals("Meteo v2.2.0\n- Aggiornamento automatico\n- Fix vari", result?.releaseNotes)
    }

    @Test
    fun parseReleaseJson_fallsBackToHtmlUrlWhenNoApkAsset() {
        val json = """
            {
              "tag_name": "v2.2.0",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/Martiri/meteo/releases/tag/v2.2.0",
              "body": "",
              "assets": []
            }
        """.trimIndent()

        val result = AppUpdateClient.parseReleaseJson(json, "2.1.3")
        assertNotNull(result)
        assertEquals("https://github.com/Martiri/meteo/releases/tag/v2.2.0", result?.downloadUrl)
    }

    @Test
    fun parseReleaseJson_ignoresDraftPrereleaseAndOlderVersions() {
        val draftJson = """{"tag_name":"v9.0.0","draft":true,"prerelease":false,"assets":[]}"""
        val preJson = """{"tag_name":"v9.0.0","draft":false,"prerelease":true,"assets":[]}"""
        val sameJson = """{"tag_name":"v2.1.3","draft":false,"prerelease":false,"assets":[]}"""
        val olderJson = """{"tag_name":"v2.1.2","draft":false,"prerelease":false,"assets":[]}"""

        assertNull(AppUpdateClient.parseReleaseJson(draftJson, "2.1.3"))
        assertNull(AppUpdateClient.parseReleaseJson(preJson, "2.1.3"))
        assertNull(AppUpdateClient.parseReleaseJson(sameJson, "2.1.3"))
        assertNull(AppUpdateClient.parseReleaseJson(olderJson, "2.1.3"))
    }
}
