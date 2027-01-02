package com.novelrealm.mobile.core.sitenetwork.checks

import androidx.lifecycle.SavedStateHandle
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.novellookup.toDomainNovel
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.feature.explore.migrationlist.MatchResult
import com.novelrealm.mobile.feature.explore.migrationlist.MigrationListAction
import com.novelrealm.mobile.feature.explore.migrationlist.MigrationListUiState
import com.novelrealm.mobile.feature.explore.migrationlist.MigrationListViewModel
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val FOUR_TARGETS_AND_ORIGIN = 5
private const val ONE_TARGET_AND_ORIGIN = 2

class SiteChecksBulkMigrationTest : SiteCheckTestbed(Dispatchers.Unconfined) {
    private class Match(val original: Long, val target: Long, val site: CheckSite)

    private lateinit var model: MigrationListViewModel

    private suspend fun match(site: CheckSite): Match {
        val path = "$BOOK/${site.id}"

        first.allowed.add(path)
        site.allowed.add(BOOK)

        val original = app.interactors.networkToLocalNovel(SNovel(path, site.name).toDomainNovel(first.id))
        val target = app.interactors.networkToLocalNovel(SNovel(BOOK, TITLE).toDomainNovel(site.id))

        app.interactors.updateNovel.awaitUpdateFavorite(original.id, true)

        return Match(original.id, target.id, site)
    }

    /** All targets answer during selection. The checks start only when the move reads the chapters again. */
    private suspend fun readyList(): List<Match> {
        val matches = sites.drop(1).map { match(it) }
        val ids = matches.joinToString(",") { it.original.toString() }
        val saved = SavedStateHandle(mapOf("novelIds" to ids, "extraQuery" to ""))

        app.sourcePreferences.migrationSources.set(emptyList())
        model = withContext(Dispatchers.Main) {
            MigrationListViewModel(app.candidateRepository, app.migrations, app.sourcePreferences,
                app.migrationPickStore, saved).also { models += it }
        }

        model.uiState.first { state ->
            state.items.size == matches.size && state.items.all { it.result == MatchResult.NotFound }
        }

        withContext(Dispatchers.Main) {
            matches.forEach { model.onAction(MigrationListAction.PickFromSource(it.original, it.target)) }
        }

        val ready = model.uiState.first { state -> state.items.all { it.result is MatchResult.Found } }

        assertEquals(matches.map { it.target }, ready.items.map { (it.result as MatchResult.Found).candidate.novel.id })
        assertTrue(prompts.isEmpty())

        return matches
    }

    private suspend fun runBatch(copy: Boolean): MigrationListUiState = coroutineScope {
        // Dismiss any unexpected page so a regression reports every affected site instead of timing out on the first.
        val dismiss = launch(start = CoroutineStart.UNDISPATCHED) {
            app.memberCheckStore.shown.filterNotNull().collect { it.leave() }
        }

        try {
            withContext(Dispatchers.Main) {
                model.onAction(MigrationListAction.ShowMigrateDialog(copy))
                model.onAction(MigrationListAction.MigrateAll(copy))
            }

            model.uiState.first { it.dialog == null }
        } finally {
            dismiss.cancelAndJoin()
        }
    }

    private suspend fun assertMoved(match: Match, copy: Boolean) {
        val original = checkNotNull(app.migrations.novel(match.original))
        val target = checkNotNull(app.migrations.novel(match.target))

        assertTrue(target.favorite)
        assertEquals(copy, original.favorite)
        assertEquals(if (copy) null else BOOK, original.movedTo?.url)
    }

    private suspend fun assertBlocked(match: Match) {
        val original = checkNotNull(app.migrations.novel(match.original))

        assertEquals(listOf(BOOK), match.site.browserVisits)
        assertTrue(original.favorite)
        assertNull(original.movedTo)
        assertFalse(checkNotNull(app.migrations.novel(match.target)).favorite)
    }

    private suspend fun partialBatch(copy: Boolean): List<Match> {
        val matches = readyList()
        val blocked = matches.dropLast(1)

        blocked.forEach { it.site.allowed.remove(BOOK) }

        val result = runBatch(copy)
        val reason = UiText.Resource(R.string.error_site_cloudflare_message)

        assertEquals(emptyList<String>(), prompts)
        assertFalse(result.finished)
        assertEquals(blocked.map { it.original }, result.items.map { it.id })
        assertEquals(blocked.map { reason }, result.items.map { it.error })
        blocked.forEach { assertBlocked(it) }
        assertMoved(matches.last(), copy)

        return blocked
    }

    @Test
    fun migrateAllLeavesThreeBlockedRowsAndMovesTheFourth() = journey(FOUR_TARGETS_AND_ORIGIN) {
        partialBatch(copy = false)
    }

    @Test
    fun copyAllLeavesThreeBlockedRowsAndCopiesTheFourth() = journey(FOUR_TARGETS_AND_ORIGIN) {
        partialBatch(copy = true)
    }

    @Test
    fun aBlockedRowCanAskForVerificationImmediatelyAfterMigrateAll() = journey(FOUR_TARGETS_AND_ORIGIN) {
        retryRow(copy = false)
    }

    @Test
    fun aBlockedRowCanAskForVerificationImmediatelyAfterCopyAll() = journey(FOUR_TARGETS_AND_ORIGIN) {
        retryRow(copy = true)
    }

    private suspend fun retryRow(copy: Boolean) {
        val blocked = partialBatch(copy)
        val retry = blocked.first()

        withContext(Dispatchers.Main) {
            model.onAction(MigrationListAction.MigrateNow(retry.original, copy))
        }

        pass(BOOK, retry.site)

        val result = model.uiState.first { state -> state.items.none { it.id == retry.original } }

        assertEquals(listOf(BOOK), prompts)
        assertEquals(blocked.drop(1).map { it.original }, result.items.map { it.id })
        assertMoved(retry, copy)
    }

    @Test
    fun aSuccessfulHiddenCheckLetsMigrateAllFinishWithoutAPage() = journey(ONE_TARGET_AND_ORIGIN) {
        val match = readyList().single()
        val site = match.site
        val before = site.requests.size

        site.allowed.remove(BOOK)
        site.clearancePath = BOOK

        try {
            val result = runBatch(copy = false)

            assertEquals(listOf(BOOK), site.browserVisits)
            assertEquals(listOf(BOOK, BOOK), site.requests.drop(before))
            assertTrue(prompts.isEmpty())
            assertTrue(result.finished)
            assertTrue(result.items.isEmpty())
            assertMoved(match, copy = false)
        } finally {
            app.siteNetwork.cookieJar.remove((site.address + BOOK).toHttpUrl(), listOf("cf_clearance"), 0)
        }
    }
}
