// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, fetchAllFromSource, fetchMangaFromSource and fetchChaptersFromSource of
// app/src/main/java/eu/kanade/tachiyomi/ui/manga/MangaViewModel.kt.
// Modified for Novel Realm: split out of the view model; the details and the list are two requests that end apart, of
// which one failure is told; the server's list and news beside the site's.
package com.novelrealm.mobile.feature.novel.refresh

import com.novelrealm.mobile.core.data.link.LinkReason
import com.novelrealm.mobile.core.data.link.NovelLink
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novelpage.NovelRefreshRepository
import com.novelrealm.mobile.core.data.novelsource.NovelSite
import com.novelrealm.mobile.core.data.source.catalogue.NoChaptersException
import com.novelrealm.mobile.core.data.source.catalogue.Source
import com.novelrealm.mobile.core.data.source.catalogue.sourceResult
import com.novelrealm.mobile.feature.novel.chapters.ChapterListPhase
import com.novelrealm.mobile.feature.novel.opening.ListingHold
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Where the site's list stands, whether the member's refresh is under way, and how the list waits while the site
 * lists, its [hold].
 */
data class RefreshStatus(
    val phase: ChapterListPhase = ChapterListPhase.READY,
    val refreshing: Boolean = false,
    val hold: ListingHold = ListingHold.None,
) {

    /** Whether the indicator at the top turns: the member's refresh, or the site listing, as on Mihon's page. */
    val turning: Boolean get() = refreshing || phase == ChapterListPhase.LISTING

    /** Whether the list still grows, so that its header tells it loads rather than a count that changes. */
    val growing: Boolean get() = phase == ChapterListPhase.LISTING && hold == ListingHold.Growing

    /** A listing that begins under [next], or under the hold of one already running, which it keeps. */
    fun listing(next: ListingHold): RefreshStatus =
        copy(phase = ChapterListPhase.LISTING, hold = if (hold == ListingHold.None) next else hold)
}

/** Why a fetch brought nothing, which the page tells the member. */
sealed interface RefreshFailure {

    /** The site failed to give its details or its list. */
    data class Site(val cause: Throwable) : RefreshFailure

    /** The site lists no chapter of the novel. */
    data object NoChapters : RefreshFailure

    /** The index no longer lists the site of the novel. */
    data object NoSource : RefreshFailure
}

/** A novel, its site and its link, as a fetch reads them. */
data class RefreshTarget(val novel: Novel, val site: NovelSite, val link: NovelLink?)

/**
 * Mihon's fetches of a novel's page: its details and its chapter list from the site, each page written as it comes,
 * and beside them the server's list of its edition as provisional rows the site's list confirms.
 */
internal class NovelRefresh(
    private val refresh: NovelRefreshRepository,
    private val scope: CoroutineScope,
    private val shownIds: suspend (Long) -> Set<Long>,
    private val onFailure: (RefreshFailure) -> Unit,
) {

    private val current = MutableStateFlow(RefreshStatus())

    val state: StateFlow<RefreshStatus> = current.asStateFlow()

    /** The first fetches on opening: what the device lacks, and the figures when an hour old. */
    fun open(target: RefreshTarget) {
        val novel = target.novel
        val source = target.site.source
        val incomplete = novel.chapterListCompleteAt == null

        if (source != null) scope.launch { fetch(target, source, manual = false) }

        if (!refresh.signedIn) return

        // One lookup at most: the server's list asks for the edition only when the figures are an hour old too
        scope.launch {
            if (incomplete) refresh.fetchServerList(novel, target.site)

            refresh.lookUpIfStale(novel, target.site)
            refresh.wakeLinks()
        }
    }

    /**
     * The member's pull: the site always, the server's news of a linked novel within its budget, a sync, and the
     * figures of the novel, which the indicator does not wait for.
     */
    fun refresh(target: RefreshTarget) {
        val source = target.site.source ?: return onFailure(RefreshFailure.NoSource)

        refresh.requestSync()
        current.update { it.copy(refreshing = true) }

        if (refresh.signedIn) scope.launch { refresh.lookUp(target.novel, target.site) }

        scope.launch {
            coroutineScope {
                launch { refresh.fetchNews(target.link) }
                fetch(target, source, manual = true)
            }

            current.update { it.copy(refreshing = false) }
        }
    }

    /** The site's list again, after it failed, and the details when the site never gave them. */
    fun retry(target: RefreshTarget) {
        val source = target.site.source ?: return onFailure(RefreshFailure.NoSource)

        scope.launch { fetch(target, source, manual = true, withDetails = !target.novel.initialized) }
    }

    /**
     * The details and the list at once, both when the member asks, otherwise what the device lacks. One failure is
     * told: a site that fails both would say the same thing twice.
     */
    private suspend fun fetch(
        target: RefreshTarget,
        source: Source,
        manual: Boolean,
        withDetails: Boolean = manual || !target.novel.initialized,
    ) = coroutineScope {
        val novel = target.novel
        val details = async { if (withDetails) fetchDetails(novel, source, manual) else null }
        val listed = if (manual || novel.chapterListCompleteAt == null) listChapters(target, source, manual) else null

        (listed ?: details.await())?.let(onFailure)
    }

    private suspend fun fetchDetails(novel: Novel, source: Source, manual: Boolean): RefreshFailure? =
        sourceResult { refresh.fetchDetails(novel, source, manual) }.exceptionOrNull()?.let(RefreshFailure::Site)

    /**
     * A refresh of a list complete and drawn waits for its end, as Mihon's does; a first listing grows, a novel's list
     * running to tens of the site's pages.
     */
    private suspend fun holdFor(novel: Novel): ListingHold {
        val shown = shownIds(novel.id)

        val complete = shown.isNotEmpty() && novel.chapterListCompleteAt != null

        return if (complete) ListingHold.Whole(shown) else ListingHold.Growing
    }

    private suspend fun listChapters(target: RefreshTarget, source: Source, manual: Boolean): RefreshFailure? {
        val hold = holdFor(target.novel)

        current.update { it.listing(hold) }

        val listing = sourceResult {
            val fresh = refresh.fetchChapters(target.novel, source, manual)
            val linked = target.link?.serverEditionId != null

            if (fresh.isNotEmpty() && linked) refresh.requestLink(target.novel.id, LinkReason.NEW_CHAPTERS)
        }

        val failure = listing.exceptionOrNull()?.let {
            if (it is NoChaptersException) RefreshFailure.NoChapters else RefreshFailure.Site(it)
        }

        current.update {
            it.copy(phase = if (failure == null) ChapterListPhase.READY else ChapterListPhase.FAILED,
                hold = ListingHold.None)
        }

        return failure
    }
}
