package com.novelrealm.mobile.core.designsystem.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NavigationBarTest {
    @Test
    fun labelsShareTheAvailableWidthAndNeverMeasureBelowZero() {
        assertEquals(64.dp, navigationLabelWidth(360.dp, 5))
        assertEquals(172.dp, navigationLabelWidth(540.dp, 3))
        assertEquals(0.dp, navigationLabelWidth(0.dp, 0))
    }

    @Test
    fun theUpdatesBadgeShowsTheActualCountAndDisappearsAtZero() {
        val tab = NavigationDestination(1, "Recents", Icons.Rounded.History, count = 3269)

        assertEquals("3269", tab.countLabel)
        assertNull(tab.copy(count = 0).countLabel)
        assertNull(tab.copy(count = -1).countLabel)
    }
}
