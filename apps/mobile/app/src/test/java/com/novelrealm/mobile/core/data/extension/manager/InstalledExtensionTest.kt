package com.novelrealm.mobile.core.data.extension.manager

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InstalledExtensionTest {

    @Test
    fun versionsCompareNumberByNumber() {
        assertTrue(isNewer("1.10.0", "1.9.2"))
        assertTrue(isNewer("2.0", "1.9.9"))
        assertFalse(isNewer("1.0.0", "1.0"))
        assertFalse(isNewer("1.0.1", "1.1.0"))
    }
}
