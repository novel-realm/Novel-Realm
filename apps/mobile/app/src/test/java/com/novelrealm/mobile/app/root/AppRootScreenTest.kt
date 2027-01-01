package com.novelrealm.mobile.app.root

import android.content.Intent
import android.net.Uri
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat.Type.statusBars
import androidx.core.view.WindowInsetsControllerCompat
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.test.platform.app.InstrumentationRegistry
import com.novelrealm.mobile.core.designsystem.surface.NrDarkSystemBars
import com.novelrealm.mobile.core.ui.backstack.EntryHandles
import com.novelrealm.mobile.core.ui.backstack.RouteStack
import com.novelrealm.mobile.core.ui.backstack.rememberRouteEntries
import com.novelrealm.mobile.core.ui.navigation.RetainedDisplay
import com.novelrealm.mobile.core.ui.navigation.SceneTransitions
import com.novelrealm.mobile.feature.profile.visit.PublicProfileRoute
import com.novelrealm.mobile.feature.reader.chapter.ReaderEffect
import com.novelrealm.mobile.feature.reader.chapter.ReaderRoute
import com.novelrealm.mobile.feature.reader.chapter.ReaderUiState
import com.novelrealm.mobile.feature.reader.page.screenState
import com.novelrealm.mobile.feature.socialfeed.post.PostRoute
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val FRAMES = 60
private const val POST = "novelrealm://posts/9"

private enum class Page { Plain, LightPaper, AlwaysDark }

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class AppRootScreenTest {
    @get:Rule val compose = createComposeRule()

    private var darkTheme by mutableStateOf(false)
    private var pages by mutableStateOf(listOf(Page.Plain))
    private lateinit var bars: WindowInsetsControllerCompat
    private lateinit var window: Window

    @Test
    fun onlyMemberAndPostLinksWithAPositiveIdResolve() {
        assertEquals(PublicProfileRoute(4), socialDestination("novelrealm://members/4"))
        assertEquals(PostRoute(9), socialDestination("novelrealm://posts/9?revealed=true"))
        assertNull(socialDestination("novelrealm://posts/-1"))
        assertNull(socialDestination("novelrealm://posts/1/2"))
        assertNull(socialDestination("https://members/4"))
        assertNull(socialDestination("novelrealm://someone@posts/9"))
    }

    @Test
    fun aLinkThatOffersARepositoryCarriesItsWholeAddress() {
        val list = "https://raw.githubusercontent.com/LNReader/lnreader-plugins/plugins/v3.0.0/.dist/plugins.min.json"

        assertEquals(list, offeredRepository("novelrealm://add-repo?url=$list"))
        assertEquals("$list?a=1&b=2", offeredRepository("novelrealm://add-repo?url=${Uri.encode("$list?a=1&b=2")}"))
        assertNull(offeredRepository("novelrealm://add-repo?url="))
        assertNull(offeredRepository("novelrealm://add-repo"))
        assertNull(offeredRepository("novelrealm://posts/9?url=$list"))
    }

    @Test
    fun aLinkReceivedSignedOutWaitsForTheTaskTheSignInStarts() {
        var account by mutableStateOf<Long?>(null)
        var link: String? = null
        lateinit var activity: ComponentActivity

        compose.setContent {
            activity = LocalActivity.current as ComponentActivity
            link = rememberAppLink(account).first
        }

        receive(activity)
        compose.runOnIdle { assertEquals(POST, link) }
        compose.runOnIdle { account = 5 }
        compose.runOnIdle { assertEquals(null to POST, link to activity.intent.dataString) }
    }

    @Test
    fun aLinkFollowedDoesNotOpenTheNextTask() {
        var consume = {}
        lateinit var activity: ComponentActivity

        compose.setContent {
            activity = LocalActivity.current as ComponentActivity
            consume = rememberAppLink(accountId = 5).second
        }

        receive(activity)
        compose.runOnIdle { consume() }
        compose.runOnIdle { assertNull(activity.intent.data) }
    }

    private fun receive(activity: ComponentActivity) = compose.runOnIdle {
        InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(activity,
            Intent(Intent.ACTION_VIEW, POST.toUri()))
    }

    @Test
    fun aDarkScreenKeepsItsLightIconsOnceTheChapterUnderItLeaves() {
        start(dark = false)

        open(Page.LightPaper)
        assertIcons(dark = true)

        open(Page.AlwaysDark)
        assertIcons(dark = false)
    }

    @Test
    fun aPageOpenedFromADarkScreenOverAChapterTakesTheIconsOfTheTheme() {
        start(dark = true)

        open(Page.LightPaper)
        open(Page.AlwaysDark)
        open(Page.Plain)

        assertIcons(dark = false)
    }

    @Test
    fun aChapterOpenedFromADarkScreenKeepsTheIconsOfItsPaper() {
        start(dark = true)

        open(Page.AlwaysDark)
        open(Page.LightPaper)

        assertIcons(dark = true)
    }

    @Test
    fun aThemeChangedUnderADarkScreenWaitsForTheNextPage() {
        start(dark = true)
        open(Page.AlwaysDark)

        compose.runOnIdle { darkTheme = false }
        assertIcons(dark = false)

        open(Page.Plain)
        assertIcons(dark = true)
    }

    @Test
    fun theBarsStayHiddenFromAChapterToAnotherAndBackThenReturnAsSoonAsTheChapterIsLeft() {
        val stack = navigate()

        val opening = shownWhile { stack.push(ReaderRoute(1)) }
        assertTrue(opening.first())
        assertFalse(opening.last())

        assertEquals(setOf(false), shownWhile { stack.push(ReaderRoute(2)) }.toSet())
        assertEquals(setOf(false), shownWhile { stack.pop() }.toSet())

        // The first frame is the one that reads the move.
        assertEquals(setOf(true), shownWhile { stack.pop() }.drop(1).toSet())
    }

    private fun navigate(): RouteStack {
        val stack = RouteStack(mutableStateListOf(PostRoute(9)), EntryHandles())
        val slide = SceneTransitions({ slideInHorizontally() togetherWith slideOutHorizontally() },
            { slideInHorizontally() togetherWith slideOutHorizontally() })
        val provider = { route: NavKey ->
            NavEntry(route) {
                if (route is ReaderRoute) ReaderEffect(ReaderUiState(), remember { screenState(emptyList()) }, {})
            }
        }

        compose.setContent {
            window = checkNotNull(LocalActivity.current).window
            AppSystemBars(dark = true)
            stack.AppBarsEffect(dark = true)
            RetainedDisplay(rememberRouteEntries(stack.places, stack.entries, provider), { stack.pop() }, slide)
        }

        return stack
    }

    /** Whether the bar of the clock shows, at each frame of the passage that [move] starts and after it. */
    private fun shownWhile(move: () -> Unit): List<Boolean> {
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread(move)

        val frames = List(FRAMES) {
            compose.mainClock.advanceTimeByFrame()
            compose.runOnIdle {
                checkNotNull(ViewCompat.getRootWindowInsets(window.decorView)).isVisible(statusBars())
            }
        }

        compose.mainClock.autoAdvance = true

        return frames
    }

    private fun start(dark: Boolean) {
        darkTheme = dark
        compose.setContent {
            bars = WindowCompat.getInsetsController(checkNotNull(LocalActivity.current).window, LocalView.current)
            AppSystemBars(darkTheme)

            pages.forEach { page ->
                key(page) {
                    when (page) {
                        Page.Plain -> Unit
                        Page.LightPaper -> ReaderEffect(ReaderUiState(), remember { screenState(emptyList()) }, {},
                            darkTheme)
                        Page.AlwaysDark -> NrDarkSystemBars()
                    }
                }
            }
        }
    }

    /** As a navigation does: the new page comes in over the old one, which leaves once it is covered. */
    private fun open(page: Page) {
        compose.runOnIdle { pages += page }
        compose.runOnIdle { pages = listOf(page) }
    }

    private fun assertIcons(dark: Boolean) = compose.runOnIdle {
        assertEquals(dark, bars.isAppearanceLightStatusBars)
        assertEquals(dark, bars.isAppearanceLightNavigationBars)
    }
}
