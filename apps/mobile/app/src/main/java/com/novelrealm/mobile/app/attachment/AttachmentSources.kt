package com.novelrealm.mobile.app.attachment

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.novelrealm.client.model.QuoteResponse
import com.novelrealm.mobile.core.data.card.shown.face
import com.novelrealm.mobile.core.data.card.store.cards.CardStore
import com.novelrealm.mobile.core.data.card.store.cards.cards
import com.novelrealm.mobile.core.data.card.store.cards.latest
import com.novelrealm.mobile.core.data.chapterlookup.applyFilters
import com.novelrealm.mobile.core.data.communitypick.CommunityPickRepository
import com.novelrealm.mobile.core.data.download.queue.Download
import com.novelrealm.mobile.core.data.novel.fetchable
import com.novelrealm.mobile.core.data.novelpage.NovelPages
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.data.passage.QuoteFilter
import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.core.ui.attachment.chapter.ChapterIndex
import com.novelrealm.mobile.core.ui.attachment.chapter.ChapterOption
import com.novelrealm.mobile.core.ui.attachment.drawer.SelectedChapter
import com.novelrealm.mobile.core.ui.attachment.drawer.SelectedNovel
import com.novelrealm.mobile.core.ui.attachment.novel.NovelOption
import com.novelrealm.mobile.core.ui.attachment.quote.QuoteSelection
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

interface AttachmentOwner {
    val attachmentSources: AttachmentSources
}

@Composable
internal fun attachmentSources(): AttachmentSources {
    val owner = checkNotNull(LocalActivity.current as? AttachmentOwner)

    return remember(owner) { owner.attachmentSources }
}

class AttachmentSources internal constructor(
    private val picks: CommunityPickRepository,
    private val pages: NovelPages,
    private val quotes: QuoteRepository,
    private val store: () -> CardStore,
) {
    internal suspend fun quotes(selection: QuoteSelection, number: Int) =
        quotes.list(QuoteFilter(query = selection.query, novelIds = selection.novels), number)

    internal suspend fun counts() = quotes.counts()

    internal suspend fun latest(source: CardSource) = store().latest(source)

    internal fun cards(quotes: List<QuoteResponse>) = store().cards(quotes.map { it.id }).map { held ->
        quotes.associate { it.id to CardSource.of(it).live(held[it.id]).face }
    }

    internal suspend fun novels() = picks.novels().map { row ->
        val book = SelectedNovel(row.novelId, row.title, row.artwork.url, row.serverNovelId, row.author)

        NovelOption(book, row.artwork.fetchable(), row.artwork.isNovelFavorite, row.readAt)
    }

    internal suspend fun chapters(id: Long, selected: Long?): ChapterIndex? {
        val novel = pages.page.novel(id).first()
        val held = pages.page.chapters(id).first().filter { it.removedAt == null }
        val chapters = held.ifEmpty {
            pages.refresh.fetchServerList(novel, pages.page.site(novel).site) ?: return null

            pages.page.chapters(id).first().filter { it.removedAt == null }
        }

        val downloads = pages.marks.downloads.statesOf(novel, chapters)
        val rows = chapters.associate { chapter ->
            val number = chapter.chapterNumber.takeIf { chapter.isRecognizedNumber }
            val choice = SelectedChapter(chapter.id, chapter.name, number)

            chapter.id to ChapterOption(choice, chapter.read)
        }

        return ChapterIndex(selected ?: picks.readerChapter(id)) { settings ->
            chapters.applyFilters(novel.copy(chapterFlags = settings.chapterFlags), false) {
                downloads[it.id] == Download.State.DOWNLOADED
            }.map { rows.getValue(it.id) }
        }
    }
}
