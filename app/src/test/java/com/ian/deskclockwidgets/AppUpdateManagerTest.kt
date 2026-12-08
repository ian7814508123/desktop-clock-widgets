package com.ian.deskclockwidgets

import com.ian.deskclockwidgets.data.AppUpdateManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateManagerTest {

    @Test
    fun isNewerVersion_handlesSemanticVersions() {
        assertTrue(AppUpdateManager.isNewerVersion("2.0.0", "2.0.1"))
        assertTrue(AppUpdateManager.isNewerVersion("2.0.2", "2.0.10"))
        assertTrue(AppUpdateManager.isNewerVersion("1.1", "v2.0.0"))
        assertTrue(AppUpdateManager.isNewerVersion("v2.0.0", "V2.1.0-beta"))

        assertFalse(AppUpdateManager.isNewerVersion("2.0.0", "2.0.0"))
        assertFalse(AppUpdateManager.isNewerVersion("2.0.1", "v2.0.0"))
        assertFalse(AppUpdateManager.isNewerVersion("2.1.0", "2.0.9"))
    }
}
