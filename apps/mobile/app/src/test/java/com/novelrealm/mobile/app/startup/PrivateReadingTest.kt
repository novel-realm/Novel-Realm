package com.novelrealm.mobile.app.startup

import com.novelrealm.mobile.core.preference.settings.BasePreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivateReadingTest {
    @Test
    fun onlyAFreshLaunchEndsPrivateReadingAndLeavesDownloadedOnlyAlone() {
        val preferences = BasePreferences(InMemoryPreferenceStore())

        preferences.incognitoMode.set(true)
        preferences.downloadedOnly.set(true)
        preferences.preparePrivateReading(restored = true)

        assertTrue(preferences.incognitoMode.get())

        preferences.preparePrivateReading(restored = false)

        assertFalse(preferences.incognitoMode.get())
        assertTrue(preferences.downloadedOnly.get())
    }
}
