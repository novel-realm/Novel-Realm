package com.novelrealm.mobile.core.data.discussion

import com.novelrealm.client.model.SourceKind
import com.novelrealm.mobile.core.data.account.RestrictionChange
import com.novelrealm.mobile.core.data.live.ChapterLiveRepository
import com.novelrealm.mobile.core.data.live.DISCUSSION_CHANGED
import com.novelrealm.mobile.core.data.live.DiscussionChange
import com.novelrealm.mobile.core.data.notification.NotificationRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.transform

/**
 * What makes the discussion of a chapter be read again: what the others write there, which the server pushes, and the
 * [restrictions] the member sets or lifts and the comments they [reported], which change what the server lets them
 * read.
 */
internal class DiscussionUpdatesRepository(private val live: ChapterLiveRepository,
    private val notifications: NotificationRepository,
    private val restrictions: Flow<RestrictionChange> = emptyFlow(),
    private val reported: Flow<Long> = emptyFlow()) {
    fun changes(chapterId: Long): Flow<DiscussionChange> = merge(live.changes(chapterId),
        merge(restrictions, reported).transform { DISCUSSION_CHANGED.forEach { change -> emit(change) } })

    fun changes(chapterId: Long, kind: SourceKind): Flow<Int?> =
        changes(chapterId).filter { it.kind == kind }.map { it.blockIndex }

    suspend fun markSeen(kind: SourceKind, id: Long) = notifications.markCommentRead(kind, id)
}
