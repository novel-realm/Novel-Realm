package com.novelrealm.mobile.feature.explore.novelgrid

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.paging.LoadState
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.source.browse.NoResultsException
import com.novelrealm.mobile.core.database.networkNovel
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val NOVEL_COUNT = 100
private const val FAR_DOWN = 60

/** The place of the browse of a source in its novels, kept as Mihon keeps it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class SourceNovelGridTest {
    @get:Rule val compose = createComposeRule()

    private val display = NovelGridDisplay(BrowseLayout.List, 1, {}, null)

    @Test
    fun aMigrationPicksOnTapAndOpensTheNovelOnLongPress() {
        val opened = mutableListOf<Long>()
        val picked = mutableListOf<Long>()
        val novels = listing("Moon")
        val migration = display.copy(openNovel = { opened += it }, pickNovel = { picked += it })

        compose.setContent { SourceNovelGrid(novels.collectAsLazyPagingItems(), migration) }
        compose.onNodeWithText("Moon 0").performClick()
        compose.onNodeWithText("Moon 1").performTouchInput { longClick() }

        assertEquals(listOf("Moon 0".hashCode().toLong()), picked)
        assertEquals(listOf("Moon 1".hashCode().toLong()), opened)
    }

    @Test
    fun aNovelOpenedThenClosedLeavesTheGridWhereTheMemberLeftIt() {
        val popular = listing("Popular")
        var browsing by mutableStateOf(true)

        // As the back stack does: the browse leaves the composition under the novel, and its saved state stays.
        compose.setContent {
            val saved = rememberSaveableStateHolder()

            if (browsing) saved.SaveableStateProvider("browse") { Grid(popular) }
        }

        scrollFarDown()
        compose.runOnIdle { browsing = false }
        compose.runOnIdle { browsing = true }

        compose.onNodeWithText("Popular $FAR_DOWN").assertExists()
        compose.onNodeWithText("Popular 0").assertDoesNotExist()
    }

    @Test
    fun aRecreatedScreenOpensTheGridWhereTheMemberLeftIt() {
        val popular = listing("Popular")
        val restoration = StateRestorationTester(compose)

        restoration.setContent { Grid(popular) }
        scrollFarDown()
        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("Popular $FAR_DOWN").assertExists()
        compose.onNodeWithText("Popular 0").assertDoesNotExist()
    }

    @Test
    fun anotherListingOpensAtItsTop() {
        var shown by mutableStateOf(listing("Popular"))

        compose.setContent { Grid(shown) }
        scrollFarDown()
        compose.runOnIdle { shown = listing("Latest") }

        compose.onNodeWithText("Latest 0").assertExists()
    }

    @Test
    fun retryAppearsOverExistingRowsForARefreshOrAnAppendThatFailed() {
        val refresh = LoadState.Error(IllegalStateException())
        val append = LoadState.Error(IllegalArgumentException())
        val loaded = LoadState.NotLoading(false)

        assertSame(refresh.error, pageError(2, refresh, append))
        assertSame(append.error, pageError(2, loaded, append))
        assertNull(pageError(0, refresh, loaded))
        assertNull(pageError(2, loaded, LoadState.Error(NoResultsException())))
        assertNull(pageError(2, loaded, LoadState.Loading))
    }

    private fun scrollFarDown() {
        compose.waitUntil { compose.onAllNodes(hasScrollToIndexAction()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(FAR_DOWN)
        compose.onNodeWithText("Popular 0").assertDoesNotExist()
    }

    /** A listing read anew at each collection: its first frame has no novel yet, as a page still loading. */
    private fun listing(name: String): Flow<PagingData<StateFlow<Novel>>> =
        flowOf(PagingData.from((0 until NOVEL_COUNT).map { index ->
            val title = "$name $index"

            MutableStateFlow(networkNovel(title, url = "/$name/$index").copy(id = title.hashCode().toLong()))
        }))

    @Composable
    private fun Grid(novels: Flow<PagingData<StateFlow<Novel>>>) =
        SourceNovelGrid(novels.collectAsLazyPagingItems(), display)
}
