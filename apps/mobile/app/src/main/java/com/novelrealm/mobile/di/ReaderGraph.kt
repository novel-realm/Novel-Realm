package com.novelrealm.mobile.di

import android.content.Context
import androidx.annotation.MainThread
import androidx.lifecycle.VIEW_MODEL_STORE_OWNER_KEY
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.CreationExtras
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.mobile.core.data.account.UserRepository
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chaptercache.ChapterCache
import com.novelrealm.mobile.core.data.chaptercache.ChapterTextLoader
import com.novelrealm.mobile.core.data.chaptercache.DownloadedTexts
import com.novelrealm.mobile.core.data.chapterquotes.ChapterQuoteStore
import com.novelrealm.mobile.core.data.chaptertext.ChapterPreparation
import com.novelrealm.mobile.core.data.chaptertext.ProgressPreferences
import com.novelrealm.mobile.core.data.chaptertext.ProgressWrites
import com.novelrealm.mobile.core.data.chaptertext.ReaderDownloads
import com.novelrealm.mobile.core.data.chaptertext.ReaderProgressRepository
import com.novelrealm.mobile.core.data.chaptertext.ReaderRepository
import com.novelrealm.mobile.core.data.chaptertext.ReaderSources
import com.novelrealm.mobile.core.data.discussion.DiscussionComposerStore
import com.novelrealm.mobile.core.data.discussion.GifFavoritesRepository
import com.novelrealm.mobile.core.data.discussion.GifRepository
import com.novelrealm.mobile.core.data.download.manager.Downloads
import com.novelrealm.mobile.core.data.download.manager.ReaderDownloads as DownloadsOfReader
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.data.quotecreation.QuoteSubmissions
import com.novelrealm.mobile.core.ui.readertext.ReaderTextWarmup
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.merge
import retrofit2.create

internal fun AppContainer.buildQuoteRepository(): QuoteRepository {
    val posts = socialPublicationRepository
    val cache = ChapterQuoteStore(database.handler, sessionStore::userId, network.json,
        quoteReads(foreground.entries, posts.changes))

    // The composer needs these quotes for its cards: it is asked for its drafts once both exist.
    val submissions = QuoteSubmissions { composer.localDrafts }

    return QuoteRepository(network.retrofit.create(), network.retrofit.create(), cache, submissions) { id ->
        posts.announce(PostChange.Detached(SocialPostKind.QUOTE, id))
    }
}

/** The open chapter reads its quotes again when the app comes back, and when one may have gained or lost its post. */
internal fun quoteReads(entries: Flow<Int>, posts: Flow<PostChange>): Flow<Any> =
    merge(entries, posts.filter { it is PostChange.Published || it is PostChange.Withdrawn })

/**
 * The reader's pieces, each made when first used: the texts read from the downloads, the cache or the sites, the
 * repositories of what it reads and writes, and what other readers left on its chapter. The downloads are read where
 * the downloader writes them, shared by every profile.
 */
class ReaderGraph(private val container: AppContainer, context: Context, chapterCache: ChapterCache) {

    private val appContext = context.applicationContext

    private val texts by lazy {
        val registry = container.sourceRegistry

        ChapterTextLoader(DownloadedTexts(File(container.folders.files, Downloads.DOWNLOADS_FOLDER)), chapterCache,
            { registry.ofNovel(it.sourceId, it.chapter.familyKey) }, Dispatchers.IO)
    }

    private val preparation by lazy {
        val text = ReaderTextWarmup(appContext, Dispatchers.Default)
        val preferences = container.readerPreferences

        ChapterPreparation { chapterId, content, block ->
            text.warm(chapterId, content, preferences.settings().type, block)
        }
    }

    val readerRepository by lazy {
        val database = container.database

        val pages = container.novelPages

        ReaderRepository(ReaderSources(database.handler, database.chapterRepository, database.novelRepository, texts,
            preparation, pages::completeList), requestLinkWork = { pages.wakeLinkLane() })
    }

    private val progress = lazy {
        val interactors = container.interactors
        val writes = ProgressWrites(container.database.positionRepository, interactors.finishChapter,
            interactors.updateChapter, interactors.upsertHistory, container.database.chapterListRepository)
        val preferences = ProgressPreferences(container.basePreferences, container.libraryPreferences,
            container.downloadPreferences)

        ReaderProgressRepository(container.sync.writes, writes, preferences,
            ManagedDownloads(container.downloads.reader))
    }

    val progressRepository by progress
}

/** The downloads the reader drives, through the downloads' own reader rules, which choose the chapters as Mihon's. */
private class ManagedDownloads(private val reader: DownloadsOfReader) : ReaderDownloads {
    override suspend fun downloadAhead(novel: Novel, current: Chapter, next: Chapter) =
        reader.downloadAhead(novel, current, next)

    override suspend fun cancelQueued(chapterId: Long): Boolean = reader.cancelQueued(chapterId) != null

    override suspend fun queueFirst(chapterId: Long) = reader.queueFirst(chapterId)

    override suspend fun deleteAfterRead(novel: Novel, chapters: List<Chapter>, finished: Chapter) =
        reader.deleteAfterRead(novel, chapters, finished)

    override suspend fun deletePending() = reader.deletePending()
}

internal class DiscussionStores(private val users: UserRepository, private val gifs: GifRepository,
    private val scope: CoroutineScope, private val gifFavorites: GifFavoritesRepository) {
    private class Entry(val composer: DiscussionComposerStore, var panels: Int = 0)

    private val entries = mutableMapOf<ViewModelStore, Entry>()

    /** Rotation retains the entry. Popping it clears every panel and releases the shared lookup. */
    @MainThread
    fun <T : ViewModel> create(extras: CreationExtras, factory: (DiscussionComposerStore) -> T): T {
        val owner = checkNotNull(extras[VIEW_MODEL_STORE_OWNER_KEY]).viewModelStore
        val entry = entries.getOrPut(owner) { Entry(DiscussionComposerStore(users, gifs, scope, gifFavorites)) }
        val model = factory(entry.composer)
        entry.panels++
        model.addCloseable {
            entry.panels--

            if (entry.panels == 0) entries.remove(owner)?.composer?.close()
        }

        return model
    }
}
