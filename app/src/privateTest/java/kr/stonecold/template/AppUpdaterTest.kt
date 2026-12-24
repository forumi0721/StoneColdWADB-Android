package kr.stonecold.wadb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {
    @Test
    fun comparesSemanticReleaseVersions() {
        assertTrue(AppUpdater.isNewerVersion("1.2.3", 1_002_003, "v1.2.4"))
        assertFalse(AppUpdater.isNewerVersion("1.2.3", 1_002_003, "v1.2.3"))
        assertFalse(AppUpdater.isNewerVersion("1.2.3", 1_002_003, "v1.1.9"))
        assertNull(AppUpdater.parseVersionCode("invalid"))
    }
    @Test
    fun selectsTagsOnlyForTheCurrentApp() {
        assertEquals("v1.2.3", AppUpdater.releaseVersionTag("MyApp/v1.2.3", "MyApp/"))
        assertNull(AppUpdater.releaseVersionTag("OtherApp/v9.0.0", "MyApp/"))
        assertEquals("v1.2.3", AppUpdater.releaseVersionTag("v1.2.3", ""))
    }
}
