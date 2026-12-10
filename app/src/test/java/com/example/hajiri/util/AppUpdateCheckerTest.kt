package com.example.hajiri.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppUpdateCheckerTest {

    @Test
    fun isNewerVersion_handlesSemanticAndTagFormats() {
        assertTrue(AppUpdateChecker.isNewerVersion("v1.0.1", "1.0"))
        assertTrue(AppUpdateChecker.isNewerVersion("v1.1.0", "1.0.9"))
        assertTrue(AppUpdateChecker.isNewerVersion("2.0", "1.9.9"))
        assertTrue(AppUpdateChecker.isNewerVersion("release-v1.10", "1.9"))
        assertFalse(AppUpdateChecker.isNewerVersion("v1.0", "1.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("v1.0.0", "1.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("v1.0.1", "1.0.2"))
    }

    @Test
    fun normalizeRepoSlug_extractsOwnerAndRepoFromUrlsAndSlugs() {
        assertEquals("revantram/hajiri-app", AppUpdateChecker.normalizeRepoSlug("revantram/hajiri-app"))
        assertEquals(
            "revantram/hajiri-app",
            AppUpdateChecker.normalizeRepoSlug("https://github.com/revantram/hajiri-app.git")
        )
        assertEquals(
            "myuser/my-hajiri",
            AppUpdateChecker.normalizeRepoSlug("https://github.com/myuser/my-hajiri/releases")
        )
        assertEquals("", AppUpdateChecker.normalizeRepoSlug("invalid"))
    }

    @Test
    fun parseReleaseJson_prefersReleaseApkAndDetectsUpdate() {
        val sampleJson = """
            {
              "tag_name": "v1.0.4",
              "name": "Hajiri v1.0.4",
              "body": "PDF Bill + Theme Update",
              "html_url": "https://github.com/revantram/hajiri-app/releases/tag/v1.0.4",
              "assets": [
                {
                  "name": "Hajiri-v1.0-Debug.apk",
                  "size": 1024000,
                  "browser_download_url": "https://github.com/revantram/hajiri-app/releases/download/v1.0.4/Hajiri-v1.0-Debug.apk"
                },
                {
                  "name": "Hajiri-v1.0-Release.apk",
                  "size": 2936012,
                  "browser_download_url": "https://github.com/revantram/hajiri-app/releases/download/v1.0.4/Hajiri-v1.0-Release.apk"
                }
              ]
            }
        """.trimIndent()

        val parsed = AppUpdateChecker.parseReleaseJson(sampleJson, currentVersion = "1.0")
        assertTrue(parsed.isUpdateAvailable)
        assertTrue(parsed.hasDirectApk)
        assertEquals(2936012L, parsed.apkSizeBytes)
        assertEquals("v1.0.4", parsed.latestTag)
        assertEquals(
            "https://github.com/revantram/hajiri-app/releases/download/v1.0.4/Hajiri-v1.0-Release.apk",
            parsed.downloadUrl
        )
    }

    @Test
    fun parseReleaseJson_withoutApkAsset_marksUpdateUnavailableForDirectDownload() {
        val jsonWithoutApk = """
            {
              "tag_name": "v2.0",
              "name": "Hajiri v2.0",
              "html_url": "https://github.com/revantram/hajiri-app/releases/tag/v2.0",
              "assets": []
            }
        """.trimIndent()

        val parsed = AppUpdateChecker.parseReleaseJson(jsonWithoutApk, currentVersion = "1.9")
        assertFalse(parsed.hasDirectApk)
        assertFalse(parsed.isUpdateAvailable)
    }

    @Test
    fun parseReleasesListJson_skipsDraftsAndReleasesWithoutApk() {
        val releasesList = """
            [
              {
                "tag_name": "v2.1",
                "draft": true,
                "assets": [
                  {
                    "name": "Hajiri-v2.1-Release.apk",
                    "size": 3000000,
                    "browser_download_url": "https://github.com/revantram/hajiri-app/releases/download/v2.1/Hajiri-v2.1-Release.apk"
                  }
                ]
              },
              {
                "tag_name": "v2.0",
                "draft": false,
                "assets": []
              },
              {
                "tag_name": "v1.10",
                "draft": false,
                "name": "Hajiri v1.10",
                "assets": [
                  {
                    "name": "Hajiri-v1.10-Release.apk",
                    "size": 2800000,
                    "browser_download_url": "https://github.com/revantram/hajiri-app/releases/download/v1.10/Hajiri-v1.10-Release.apk"
                  }
                ]
              }
            ]
        """.trimIndent()

        val parsed = AppUpdateChecker.parseReleasesListJson(releasesList, currentVersion = "1.9")
        assertNotNull(parsed)
        assertEquals("v1.10", parsed!!.latestTag)
        assertTrue(parsed.isUpdateAvailable)
        assertTrue(parsed.hasDirectApk)
        assertEquals(2800000L, parsed.apkSizeBytes)
    }

    @Test
    fun findCachedApk_matchesExactExpectedSizeAndIgnoresCorruptCache() {
        val context = RuntimeEnvironment.getApplication()
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val apkFile = AppUpdateChecker.buildApkTargetFile(updatesDir, "v1.10")
        apkFile.writeBytes(ByteArray(1024))

        assertNull(AppUpdateChecker.findCachedApk(context, "v1.10", expectedSizeBytes = 2048L))
        assertNotNull(AppUpdateChecker.findCachedApk(context, "v1.10", expectedSizeBytes = 1024L))
        assertNull(AppUpdateChecker.findCachedApk(context, "v1.10", expectedSizeBytes = -1L))

        apkFile.delete()
    }

    @Test
    fun extractSimpleChangePoints_stripsMarkdownAndApkBoilerplate() {
        val oldBoilerplate = """
            ### 📱 हाजिरी (Hajiri) — v1.8

            नीचे **Assets** से **`Hajiri-v1.8-Release.apk`** पर क्लिक करके सीधे अपने Android फोन में डाउनलोड और इंस्टॉल करें। ऐप के अंदर **ऑटो अपडेट** भी इसी GitHub Release से नया वर्ज़न अपने आप पहचान लेता है।

            - **`Hajiri-v1.8-Release.apk`** — ऑप्टिमाइज़्ड व छोटे साइज़ का मुख्य रिलीज़ ऐप (Recommended)
        """.trimIndent()

        val fallbackPoints = AppUpdateChecker.extractSimpleChangePoints(oldBoilerplate)
        assertTrue(fallbackPoints.isNotEmpty())
        assertTrue(fallbackPoints.none { it.contains(".apk", ignoreCase = true) || it.contains("**") || it.contains("###") })

        val cleanNotes = """
            - एक से ज़्यादा साइट की अलग-अलग हाजिरी और कुल कमाई
            - **कैलेंडर** में सभी साइट अलग-अलग रंगों में देखें
            - ऊपर से साइट चुनने का आसान विकल्प
        """.trimIndent()

        val parsed = AppUpdateChecker.extractSimpleChangePoints(cleanNotes)
        assertEquals(3, parsed.size)
        assertEquals("एक से ज़्यादा साइट की अलग-अलग हाजिरी और कुल कमाई", parsed[0])
        assertEquals("कैलेंडर में सभी साइट अलग-अलग रंगों में देखें", parsed[1])
    }
}
