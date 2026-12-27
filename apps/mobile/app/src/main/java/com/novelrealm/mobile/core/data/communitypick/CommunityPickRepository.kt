package com.novelrealm.mobile.core.data.communitypick

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import com.novelrealm.mobile.core.data.link.LinkStanding
import com.novelrealm.mobile.core.data.novel.NovelCover
import com.novelrealm.mobile.core.database.profile.DatabaseHandler
import kotlin.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * The books and shelves a member can share, their reading history and the server ids of each selection.
 */
class CommunityPickRepository(private val handler: DatabaseHandler) {

    suspend fun novels(): List<PickNovel> = handler.await {
        community_pickQueries.pickNovels().awaitAsList().map { row ->
            val artwork = NovelCover(row.novelId, row.sourceId, row.favorite, row.cover, row.lastModified,
                row.customCover)

            PickNovel(row.novelId, row.title, artwork, row.author, row.serverNovelId, row.readAt)
        }
    }

    /** The novel of the phone that stands for the server's work [serverNovelId]; null when it holds none. */
    suspend fun novelOfWork(serverNovelId: Long): PickedNovel? = handler.await {
        community_pickQueries.novelOfWork(serverNovelId).awaitAsOneOrNull()?.let { id ->
            novelQueries.getNovelById(id).awaitAsOneOrNull()?.let {
                PickedNovel(it.remote_title, it.remote_cover, it.remote_author)
            }
        }
    }

    suspend fun readerChapter(novelId: Long): Long? = handler.await {
        community_pickQueries.readerChapter(novelId).awaitAsOneOrNull()
    }

    /** The member's shelves, the server's id of each arriving with the sync. */
    suspend fun shelves(): List<PickShelf> = handler.await {
        community_pickQueries.pickShelves().awaitAsList()
            .map { PickShelf(it.categoryId, it.name, it.position, it.serverCategoryId, it.novels) }
    }

    /** The server ids of [novelId] and of its chapter [chapterId], as far as the link lane gave them. */
    suspend fun linkOf(novelId: Long, chapterId: Long?): LinkedBook? = handler.await {
        val novel = novel_linkQueries.getLink(novelId).awaitAsOneOrNull()
        val serverNovelId = novel?.server_novel_id
        val serverEditionId = novel?.server_edition_id
        val serverChapterId = chapterId?.let { chapter_linkQueries.getLink(it).awaitAsOneOrNull()?.server_chapter_id }

        if (serverNovelId == null || serverEditionId == null) null
        else LinkedBook(serverNovelId, serverEditionId, serverChapterId)
    }

    /** The server ids of [novelId] and of [chapterId] each time the link lane writes them. */
    fun subscribeLink(novelId: Long, chapterId: Long?): Flow<LinkedBook?> {
        val novel = handler.subscribeToOneOrNull { novel_linkQueries.getLink(novelId) }
        val chapter = handler.subscribeToOneOrNull { chapter_linkQueries.getLink(chapterId ?: NO_CHAPTER) }

        return combine(novel, chapter) { link, chapterLink ->
            val serverNovelId = link?.server_novel_id
            val serverEditionId = link?.server_edition_id

            if (serverNovelId == null || serverEditionId == null) null
            else LinkedBook(serverNovelId, serverEditionId, chapterLink?.server_chapter_id)
        }.distinctUntilChanged()
    }

    /** Where the report of [novelId] stands in the link lane, each time it moves. */
    fun subscribeStanding(novelId: Long): Flow<LinkStanding> =
        handler.subscribeToOneOrNull { link_jobQueries.getJob(novelId) }
            .map { LinkStanding.of(it, Clock.System.now()) }
            .distinctUntilChanged()

    private companion object {
        const val NO_CHAPTER = -1L
    }
}
