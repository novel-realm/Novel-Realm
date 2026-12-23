package com.novelrealm.mobile.core.data.syncprofile

import app.cash.sqldelight.async.coroutines.awaitAsOne
import com.novelrealm.client.model.SyncCategoryPull
import com.novelrealm.client.model.SyncChapterPull
import com.novelrealm.client.model.SyncNovelPull
import com.novelrealm.client.model.SyncRequest
import com.novelrealm.client.model.SyncResponse
import com.novelrealm.mobile.core.data.sync.acknowledgeChapters
import com.novelrealm.mobile.core.data.sync.acknowledgeNovels
import com.novelrealm.mobile.core.data.sync.acknowledgeSettings
import com.novelrealm.mobile.core.data.syncbatch.SentRows
import com.novelrealm.mobile.core.database.Database
import com.novelrealm.mobile.core.database.write.Hlc
import com.novelrealm.mobile.core.database.write.HlcSnapshot
import com.novelrealm.mobile.core.database.write.WriteScope

/**
 * The reading done signed out joins an account by Mihon's restore rules, which only add (plan 2.12): what the member
 * removed signed out never saw the account's state, so its stamp goes back to 0, which loses to any value the account
 * holds and is never pushed; a clear of History made signed out tidied this phone only.
 */
internal suspend fun Database.keepOnlyAdditions() = transaction {
    val merge = profile_mergeQueries

    merge.forgetUnfavorites()
    merge.forgetUnreads()
    merge.forgetUnbookmarks()
    merge.forgetRemovedReadings()
    merge.forgetLeftMemberships()
    merge.forgetDeletedCategories()
    merge.forgetClears()
}

/** Whether the profile holds changes no account has: a signed-out profile always marks what the member does. */
internal suspend fun Database.hasPending(): Boolean = sync_statusQueries.countUnsent().awaitAsOne().pending > 0

/** The finishes a batch of the signed-out profile names, which a page does not carry: the account sends them. */
internal suspend fun WriteScope.copyFinishes(copied: SyncRequest) = copied.novels.forEach { novel ->
    novel.chapters.forEach { chapter ->
        chapter.finishes?.forEach {
            database.chapter_finishQueries.insertByAddress(it, novel.source, novel.url, chapter.url)
        }
    }
}

/** The rows a batch of the signed-out profile names are in the account's file: they lose their mark there. */
internal suspend fun Database.forgetCopied(sent: SentRows) = transaction {
    val scope = WriteScope(this@forgetCopied, Hlc(HlcSnapshot()))

    scope.acknowledgeNovels(sent.novels)
    scope.acknowledgeChapters(sent.chapters)
    scope.acknowledgeSettings(sent)
}

/** A batch of the signed-out profile read as a page of the account's, to apply into the account's file. */
internal fun SyncRequest.asCopiedPage(): SyncResponse = SyncResponse(
    appliedBatch = batchId,
    categories = categories.map {
        SyncCategoryPull(deletedAt = it.deletedAt, flags = it.flags, name = it.name, order = it.order, serverId = 0,
            uuid = it.uuid)
    },
    categoryMerges = emptyList(),
    clamped = emptyList(),
    cursor = "",
    historyClears = emptyList(),
    merges = emptyList(),
    more = false,
    novels = novels.map { novel ->
        SyncNovelPull(
            categories = novel.categories,
            chapterFlags = novel.chapterFlags,
            chapters = novel.chapters.map { chapter ->
                SyncChapterPull(bookmark = chapter.bookmark, durationTotal = chapter.durationAdd,
                    finished = chapter.finished, history = chapter.history, link = null, name = chapter.name,
                    number = chapter.number, position = chapter.position, read = chapter.read, url = chapter.url)
            },
            customCover = novel.customCover,
            favorite = novel.favorite,
            link = null,
            movedTo = novel.movedTo,
            notes = novel.notes,
            snapshot = novel.snapshot,
            source = novel.source,
            url = novel.url,
        )
    },
    preferences = preferences,
    rejected = emptyList(),
    reset = false,
    serverTime = 0,
)
