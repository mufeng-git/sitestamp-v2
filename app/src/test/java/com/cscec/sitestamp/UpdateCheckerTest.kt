package com.cscec.sitestamp

import com.cscec.sitestamp.core.update.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class UpdateCheckerTest {

    private val releaseJson = """
        {
          "tag_name": "v2.0.1",
          "body": "修复若干问题",
          "assets": [
            {"name": "notes.txt", "browser_download_url": "https://example.com/notes.txt", "size": 10},
            {"name": "SiteStamp-v2.0.1.apk", "browser_download_url": "https://example.com/app.apk", "size": 22000000}
          ]
        }
    """.trimIndent()

    @Test
    fun newerTagReturnsUpdate() {
        val info = UpdateChecker.parseRelease(releaseJson, "2.0.0")
        assertNotNull(info)
        assertEquals("2.0.1", info!!.versionName)
        assertEquals("https://example.com/app.apk", info.apkUrl)
        assertEquals(22_000_000L, info.sizeBytes)
        assertEquals("修复若干问题", info.notes)
    }

    @Test
    fun sameOrOlderTagReturnsNull() {
        assertNull(UpdateChecker.parseRelease(releaseJson, "2.0.1"))
        assertNull(UpdateChecker.parseRelease(releaseJson, "2.1.0"))
    }

    @Test
    fun versionCompare() {
        assertEquals(1, UpdateChecker.compareVersions("2.0.1", "2.0.0"))
        assertEquals(-1, UpdateChecker.compareVersions("2.0.0", "2.0.1"))
        assertEquals(0, UpdateChecker.compareVersions("v2.0.0", "2.0.0"))
        assertEquals(1, UpdateChecker.compareVersions("2.1.0", "2.0.9"))
    }
}
