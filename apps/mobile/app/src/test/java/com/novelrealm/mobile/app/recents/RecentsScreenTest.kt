package com.novelrealm.mobile.app.recents

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.novelrealm.mobile.core.designsystem.pager.NrPageBar
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import kotlinx.coroutines.flow.count
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val BESIDE_DELAY_MILLIS = 1_000L
private const val SEARCH = "search of the history"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class RecentsScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun aScrollRequestReachesOnlyTheListShown() = runTest {
        var shown = RecentsTab.Updates.ordinal
        val requests = flow {
            emit(Unit)
            shown = RecentsTab.History.ordinal
            emit(Unit)
            emit(Unit)
        }

        val updates = requests.whileShown(RecentsTab.Updates) { shown }.count()
        shown = RecentsTab.Updates.ordinal

        val history = requests.whileShown(RecentsTab.History) { shown }.count()

        assertEquals(1 to 2, updates to history)
    }

    @Test
    fun theTabOpensOnItsShownPageAloneThenComposesTheOtherOne() {
        val composed = mutableStateListOf<RecentsTab>()

        compose.mainClock.autoAdvance = false
        compose.setContent {
            NovelRealmTheme { RecentsScreen(RecentsNavigation()) { tab, _ -> SideEffect { composed += tab } } }
        }

        compose.mainClock.advanceTimeByFrame()

        val first = composed.distinct()

        compose.mainClock.advanceTimeBy(BESIDE_DELAY_MILLIS)

        assertEquals(listOf(RecentsTab.Updates) to RecentsTab.entries, first to composed.distinct().sorted())
    }

    @Test
    fun aNotificationOfNewChaptersTurnsBackToThemOnce() {
        val asked = mutableStateOf(false)
        val shown = mutableStateMapOf<RecentsTab, Boolean>()

        compose.setContent {
            val navigation = RecentsNavigation(newChapters = asked.value, onNewChapters = { asked.value = false })

            NovelRealmTheme {
                RecentsScreen(navigation) { tab, page ->
                    shown[tab] = page.shown()
                    Box(Modifier.fillMaxSize().testTag(tab.name))
                }
            }
        }

        compose.onNodeWithText(ApplicationProvider.getApplicationContext<Context>()
            .getString(RecentsTab.History.label)).performClick()
        compose.waitForIdle()

        val left = shown[RecentsTab.Updates]

        asked.value = true
        compose.waitForIdle()

        assertEquals(listOf(false, true, false), listOf(left, shown[RecentsTab.Updates], asked.value))
    }

    @Test
    fun aSearchLeftInHistoryDoesNotCoverTheNewChapters() {
        val asked = mutableStateOf(false)

        compose.setContent {
            val navigation = RecentsNavigation(newChapters = asked.value, onNewChapters = { asked.value = false })

            NovelRealmTheme {
                RecentsScreen(navigation) { tab, page ->
                    SideEffect { if (tab == RecentsTab.History) page.onBar(NrPageBar(mode = { BasicText(SEARCH) })) }
                    Box(Modifier.fillMaxSize())
                }
            }
        }

        val history = compose.onNodeWithText(ApplicationProvider.getApplicationContext<Context>()
            .getString(RecentsTab.History.label))
        val search = compose.onAllNodesWithText(SEARCH)

        history.performClick()
        compose.waitForIdle()

        val open = search.fetchSemanticsNodes().size

        asked.value = true
        compose.waitForIdle()

        val covering = search.fetchSemanticsNodes().size

        history.performClick()
        compose.waitForIdle()

        assertEquals(listOf(1, 0, 1), listOf(open, covering, search.fetchSemanticsNodes().size))
    }
}
