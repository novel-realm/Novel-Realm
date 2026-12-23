package com.novelrealm.mobile.feature.explore.migrationconfig

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.migration.MigrationTestbed
import com.novelrealm.mobile.core.preference.store.plusAssign
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class MigrationConfigScreenTest {
    @get:Rule val screen = ScreenshotRule()

    @get:Rule val folder = TemporaryFolder()

    private fun text(id: Int) = screen.compose.activity.getString(id)

    @Test
    fun nothingSavesAnEmptyChoiceWhileTheSourcesLoad() = runTest {
        val testbed = MigrationTestbed(folder.root, StandardTestDispatcher(testScheduler), backgroundScope)

        testbed.preferences.addedExtensions += "alpha"
        screen.provide(MigrationConfigViewModel::class.java,
            MigrationConfigViewModel(testbed.candidates, testbed.preferences))
        screen.show {
            MigrationConfigScreen(MigrationConfigRoute(listOf(7)), MigrationConfigNavigation({}, {}, { _, _ -> }))
        }

        screen.compose.onAllNodesWithContentDescription(text(R.string.migration_continue_label)).assertCountEquals(0)
        screen.compose.onAllNodesWithContentDescription(text(R.string.migration_select_none_label)).assertCountEquals(0)

        runCurrent()

        screen.compose.onNodeWithText("Alpha").assertIsDisplayed()
        screen.compose.onNodeWithContentDescription(text(R.string.migration_continue_label)).assertIsDisplayed()
    }
}
