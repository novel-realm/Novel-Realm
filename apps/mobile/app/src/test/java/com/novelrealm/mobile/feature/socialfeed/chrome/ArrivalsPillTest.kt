package com.novelrealm.mobile.feature.socialfeed.chrome

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class ArrivalsPillTest {
    @get:Rule val compose = createComposeRule()

    @Test
    @Config(qualifiers = "en")
    fun oneLiveActionNamesTheNewPostsInEnglish() {
        checkArrivals("1 new post", "2 new posts")
    }

    @Test
    @Config(qualifiers = "fr")
    fun oneLiveActionNamesTheNewPostsInFrench() {
        checkArrivals("1 nouvelle publication", "2 nouvelles publications")
    }

    private fun checkArrivals(one: String, two: String) {
        val count = mutableIntStateOf(0)
        val authors = listOf(socialPost(1).author)
        val live = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)

        compose.setContent { NovelRealmTheme { ArrivalsPill(Arrivals(count.intValue, authors) {}) } }

        compose.onAllNodes(live).assertCountEquals(0)

        compose.runOnIdle { count.intValue = 1 }
        compose.onNode(live and hasContentDescription(one)).assertHasClickAction()

        compose.runOnIdle { count.intValue = 2 }
        compose.onAllNodes(live).assertCountEquals(1)
        compose.onNode(live and hasContentDescription(two)).assertHasClickAction()
    }
}
