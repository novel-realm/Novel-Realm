package com.novelrealm.mobile.app.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.core.designsystem.hidingheader.NrHidingBarState
import com.novelrealm.mobile.core.designsystem.hidingheader.NrHidingHeaderState
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.feature.socialfeed.timeline.FeedRoute
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The bottom bar of the shell, which only the Fil slides away with its list. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class ShellRouteBarTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun onlyTheFilHidesTheBarAndEveryOtherTabKeepsIt() {
        val header = NrHidingHeaderState(100f)
        val hiding = NrHidingBarState().apply { follow(header) }
        var top by mutableStateOf<NavKey>(FeedRoute)

        compose.setContent {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f))
                ShellBottomBar({ top }, hiding) { Box(Modifier.fillMaxWidth().height(80.dp).testTag(BAR)) }
            }
        }

        compose.onNodeWithTag(BAR).assertIsDisplayed()
        compose.runOnIdle { header.follow(-100f) }
        compose.onNodeWithTag(BAR).assertIsNotDisplayed()

        TopLevelDestination.entries.filter { it != TopLevelDestination.Feed }.forEach { tab ->
            compose.runOnIdle { top = tab.route }
            compose.onNodeWithTag(BAR).assertIsDisplayed()
        }
    }

    @Test
    fun theExplorerTabSaysHowManyExtensionsToUpdateAndTheOthersNothing() {
        var extensions by mutableIntStateOf(2)

        compose.setContent {
            NovelRealmTheme {
                ShellNavigationBar(TopLevelDestination.Library, AvatarIdentity(1, "Lia", null),
                    ShellBarStyle(extensions = extensions)) {}
            }
        }

        val told = SemanticsMatcher.keyIsDefined(SemanticsProperties.StateDescription)

        compose.onNode(told).assertTextContains("Explore").assert(hasStateDescription("2 extension updates available"))

        compose.runOnIdle { extensions = 0 }
        compose.onNode(told).assertDoesNotExist()
    }

    private companion object {
        const val BAR = "bottom bar"
    }
}
