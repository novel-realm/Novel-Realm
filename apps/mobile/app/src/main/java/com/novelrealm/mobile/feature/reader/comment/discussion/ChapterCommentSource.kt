package com.novelrealm.mobile.feature.reader.comment.discussion

import com.novelrealm.client.model.CreateChapterCommentRequest
import com.novelrealm.client.model.SourceKind
import com.novelrealm.client.model.Target
import com.novelrealm.mobile.core.data.account.MentionPlace
import com.novelrealm.mobile.core.data.comments.discussion.DiscussionOrigin
import com.novelrealm.mobile.core.data.comments.discussion.EditComment
import com.novelrealm.mobile.core.data.comments.discussion.PagedCommentSource
import com.novelrealm.mobile.core.data.comments.discussion.sort
import com.novelrealm.mobile.core.data.comments.discussion.toDiscussionPage
import com.novelrealm.mobile.core.data.comments.discussion.updateRequest
import com.novelrealm.mobile.core.data.discussion.CommentRepository
import com.novelrealm.mobile.core.data.comments.discussion.ReadingReactions
import com.novelrealm.mobile.core.data.discussion.DiscussionComposerStore
import com.novelrealm.mobile.core.data.discussion.DiscussionUpdatesRepository
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.core.network.map
import com.novelrealm.mobile.core.ui.comment.discussion.CommentOrder
import com.novelrealm.mobile.core.ui.comment.thread.toThreadComment

internal class ChapterCommentSource(
    private val chapterId: Long,
    private val comments: CommentRepository,
    private val updates: DiscussionUpdatesRepository,
    private val tools: DiscussionComposerStore,
) : PagedCommentSource, ReadingReactions {
    override val origin = DiscussionOrigin(Target.CHAPTER_COMMENT, "chapter-$chapterId", chapterId)
    override val changes = updates.changes(chapterId, SourceKind.CHAPTER_COMMENT)
    override val edit: EditComment = { id, message ->
        comments.update(id, message.updateRequest()).map { it.toThreadComment() }
    }

    override suspend fun page(order: CommentOrder, page: Int, size: Int) =
        comments.getComments(chapterId, order.sort, page, size).map { it.toDiscussionPage() }

    override suspend fun count() = comments.getCount(chapterId).dataOrNull()

    override suspend fun send(request: CreateChapterCommentRequest, key: String) =
        comments.create(chapterId, request, key).map { it.toThreadComment() }

    override suspend fun delete(id: Long) = comments.delete(id)

    override suspend fun react(id: Long, emoji: String, active: Boolean) = comments.react(id, emoji, active)

    override suspend fun vote(id: Long, value: Int, active: Boolean) = comments.vote(id, value, active)

    override suspend fun reactors(id: Long) = comments.reactors(id)

    override suspend fun suggest(replyTo: Long?, query: String) =
        tools.mentionSuggestions(MentionPlace.Chapter(chapterId, replyTo), query)

    override suspend fun markSeen(id: Long) {
        updates.markSeen(SourceKind.CHAPTER_COMMENT, id)
    }
}
