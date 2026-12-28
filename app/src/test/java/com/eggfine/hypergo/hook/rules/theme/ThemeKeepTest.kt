package com.eggfine.hypergo.hook.rules.theme

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeKeepTest {
    @Test fun onlyFilesWithoutALicenceAreKept() {
        for (result in listOf("DRM_ERROR_ASSET_NOT_MATCH", "DRM_ERROR_RIGHT_OBJECT_IS_NULL", "DRM_ERROR_RIGHT_FILE_NOT_EXISTS", "DRM_ERROR_UNKNOWN"))
            assertTrue(result, ThemeKeepStrategy.isWithoutLicence(result))
        // A trial that is over, or somebody else's purchase.
        for (result in listOf("DRM_ERROR_TIME_NOT_MATCH", "DRM_ERROR_IMEI_NOT_MATCH", "DRM_SUCCESS", null, "DRM_ERROR_NEW"))
            assertFalse("$result", ThemeKeepStrategy.isWithoutLicence(result))
    }
}
