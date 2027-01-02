package com.novelrealm.mobile.core.data.novelpage

import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.link.LinkRepository
import com.novelrealm.mobile.core.data.link.NovelLink
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.novellookup.toSNovel
import com.novelrealm.mobile.core.data.novelsource.NovelSite
import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** How a chapter list looks beside its rows: Mihon's swipes of a row and whether the missing chapters are told. */
data class ChapterListLook(
    val swipeStart: LibraryPreferences.ChapterSwipe,
    val swipeEnd: LibraryPreferences.ChapterSwipe,
    val hideMissing: Boolean,
)

/** The site of a novel as its screen shows it: its name, whether it is a stub, and its page. */
data class NovelSiteFacts(
    val site: NovelSite,
    val webUrl: String?,
)

/**
 * What the novel screen reads, each a flow of the phone's database that runs again when its tables change: the novel's
 * row, its chapters joined to their positions, and its link to the server. Nothing here waits on the network, so the
 * screen draws from the rows in its first frame.
 */
class NovelPageRepository internal constructor(
    private val novels: NovelRepository,
    private val chapters: ChapterRepository,
    private val links: LinkRepository,
    private val follow: (Novel) -> Flow<NovelSite>,
    private val library: LibraryPreferences,
    /** Where the chapter list is filtered and sorted, off the main thread. */
    val worker: CoroutineDispatcher = Dispatchers.Default,
) {

    fun novel(novelId: Long): Flow<Novel> = novels.subscribeNovel(novelId)

    /** The chapters of [novelId], those its site removed included, which the page shows while they are downloaded. */
    fun chapters(novelId: Long): Flow<List<Chapter>> =
        chapters.subscribeChaptersByNovelId(novelId, withRemoved = true).distinctUntilChanged()

    fun link(novelId: Long): Flow<NovelLink?> = links.subscribeNovelLink(novelId)

    fun look(): Flow<ChapterListLook> = combine(library.swipeToStartAction.changes(),
        library.swipeToEndAction.changes(), library.hideMissingChapters.changes(), ::ChapterListLook)
        .distinctUntilChanged()

    /** The site of [novel], again each time the extension that reads it comes, changes or leaves. */
    fun sites(novel: Novel): Flow<NovelSiteFacts> = follow(novel).map { site ->
        NovelSiteFacts(site, (site.source as? HttpSource)?.getNovelUrl(novel.toSNovel()))
    }

    suspend fun site(novel: Novel): NovelSiteFacts = sites(novel).first()
}
