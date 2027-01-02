package com.novelrealm.mobile.core.sitenetwork.checks

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.app.navigation.explore.browseSource
import com.novelrealm.mobile.app.navigation.explore.migrateSearch
import com.novelrealm.mobile.app.navigation.explore.migrationList
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.ui.backstack.EntryHandles
import com.novelrealm.mobile.core.ui.backstack.RouteStack
import com.novelrealm.mobile.core.ui.navigation.EntryNavigator
import com.novelrealm.mobile.feature.explore.migratesearch.MigrateSearchRoute
import com.novelrealm.mobile.feature.explore.migratesearch.MigrateSearchScreen
import com.novelrealm.mobile.feature.explore.migratesearch.MigrateSearchViewModel
import com.novelrealm.mobile.feature.explore.migrationlist.MatchResult
import com.novelrealm.mobile.feature.explore.migrationlist.MigrationListRoute
import com.novelrealm.mobile.feature.explore.migrationlist.MigrationListScreen
import com.novelrealm.mobile.feature.explore.migrationlist.MigrationListViewModel
import com.novelrealm.mobile.feature.explore.sourcebrowse.BrowseSourceRoute
import com.novelrealm.mobile.feature.explore.sourcebrowse.BrowseSourceScreen
import com.novelrealm.mobile.feature.explore.sourcebrowse.BrowseSourceViewModel
import com.novelrealm.mobile.feature.explore.sourcesearch.SearchItemResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SiteChecksMigrationTest : SiteCheckTestbed(Dispatchers.Unconfined) {
    @Test
    fun aManualMigrationCanOpenOneFailedSiteAndPickItsNovelForTheList() = journey(2) {
        val original = novel()
        val saved = SavedStateHandle(mapOf("novelId" to original.id, "fromList" to true))
        val model = withContext(Dispatchers.Main) {
            MigrateSearchViewModel(app.candidateRepository, app.migrations, app.migrationPickStore, saved)
                .also { models += it }
        }

        val state = model.uiState.first { it.search.progress == 2 }

        assertTrue(state.search.items.all { it.result is SearchItemResult.Error })
        assertEquals(List(2) { listOf(SEARCH) }, sites.map { it.browserVisits.toList() })
        assertTrue(prompts.isEmpty())

        val target = sites.last()
        val list = unmatchedList(original.id)

        target.allowed.add(BOOK)
        pickInSource(model, list, target)

        assertSelectedMatch(list, original.id, target)
        assertEquals(listOf(SEARCH), prompts)
    }

    private suspend fun assertSelectedMatch(list: MigrationListViewModel, novelId: Long, target: CheckSite) {
        val item = list.uiState.first { it.items.single().result is MatchResult.Found }.items.single()
        val match = (item.result as MatchResult.Found).candidate

        assertEquals(novelId, item.id)
        assertEquals(target.id, match.sourceId)
        assertEquals(TITLE, match.novel.title)
        assertEquals(1L, match.chapterCount)
    }

    /** Leave the row without an automatic match so only the manual pick can fill it. */
    private suspend fun unmatchedList(novelId: Long): MigrationListViewModel {
        first.allowed.add(BOOK)
        app.sourcePreferences.migrationSources.set(emptyList())

        val saved = SavedStateHandle(mapOf("novelIds" to novelId.toString(), "extraQuery" to ""))
        val list = withContext(Dispatchers.Main) {
            MigrationListViewModel(app.candidateRepository, app.migrations, app.sourcePreferences,
                app.migrationPickStore, saved).also { models += it }
        }

        list.uiState.first { it.items.singleOrNull()?.result == MatchResult.NotFound }

        return list
    }

    private suspend fun pickInSource(model: MigrateSearchViewModel, matches: MigrationListViewModel, target: CheckSite) {
        val novelId = matches.uiState.value.items.single().id
        val list = MigrationListRoute(listOf(novelId), "")
        val manual = MigrateSearchRoute(novelId, fromList = true)
        val stack = RouteStack(mutableStateListOf<NavKey>(list, manual), EntryHandles())
        val browse = mutableStateOf<BrowseSourceViewModel?>(null)

        showSearch(model, matches, stack, browse)

        val route = openSourceByArrowAndName(stack, target)

        withContext(Dispatchers.Main) {
            val handle = SavedStateHandle(mapOf("sourceId" to route.sourceId, "query" to route.query))

            browse.value = BrowseSourceViewModel(app.sourceBrowseRepository, app.explorer.browseFavoriteRepository,
                app.sourcePreferences, app.libraryPreferences, handle).also { models += it }
        }

        compose.waitUntil(SCREEN_TIMEOUT_MILLIS) { app.memberCheckStore.shown.value != null }
        pass(SEARCH, target)

        val book = hasText(TITLE) and !hasSetTextAction()

        compose.waitUntil(SCREEN_TIMEOUT_MILLIS) { compose.onAllNodes(book).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(book).performClick()
        compose.runOnIdle { assertEquals(listOf<NavKey>(list), stack.routes) }
    }

    private fun openSourceByArrowAndName(stack: RouteStack, target: CheckSite): BrowseSourceRoute {
        compose.onNodeWithContentDescription(target.name).assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(BrowseSourceRoute(target.id, query = TITLE), stack.top)
            stack.pop()
        }

        compose.onNodeWithText(target.name).performClick()

        val route = stack.top as BrowseSourceRoute

        assertEquals(BrowseSourceRoute(target.id, query = TITLE), route)

        return route
    }

    private fun showSearch(model: MigrateSearchViewModel, matches: MigrationListViewModel, stack: RouteStack,
        browse: MutableState<BrowseSourceViewModel?>) {
        val lifecycle = compose.activity.lifecycle

        compose.setContent {
            val nav = EntryNavigator(stack, stack.top, lifecycle, stack.handleOf(stack.routes.lastIndex))

            NovelRealmTheme {
                when (stack.top) {
                    is MigrationListRoute -> MigrationListScreen(nav.migrationList(), viewModel = matches)
                    is MigrateSearchRoute -> MigrateSearchScreen(nav.migrateSearch(), viewModel = model)
                    is BrowseSourceRoute -> browse.value?.let {
                        BrowseSourceScreen(stack.browseSource(nav), viewModel = it)
                    }
                }
            }
        }
    }

    @Test
    fun automaticMigrationChecksTitlesSearchAndCandidateWithoutAsking() = journey(3) {
        val blocked = sites[1]
        val target = sites.last()
        target.allowed.add(SEARCH)
        app.sourcePreferences.migrationSources.set(listOf(blocked.id, target.id))

        val saved = SavedStateHandle(mapOf("novelIds" to novel().id.toString(), "extraQuery" to ""))
        val model = withContext(Dispatchers.Main) {
            MigrationListViewModel(app.candidateRepository, app.migrations, app.sourcePreferences,
                app.migrationPickStore, saved).also { models += it }
        }

        model.uiState.first { it.items.singleOrNull()?.result is MatchResult.Found }

        assertEquals(listOf(BOOK), first.browserVisits)
        assertEquals(listOf(SEARCH), blocked.browserVisits)
        assertEquals(listOf(SEARCH, BOOK), target.requests)
        assertEquals(listOf(BOOK), target.browserVisits)
        assertTrue(prompts.isEmpty())
    }
}
