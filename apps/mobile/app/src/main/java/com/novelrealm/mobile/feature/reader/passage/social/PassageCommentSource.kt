package com.novelrealm.mobile.feature.reader.passage.social

import com.novelrealm.client.model.CreatePassageCommentRequest
import com.novelrealm.client.model.SourceKind
import com.novelrealm.client.model.Target
import com.novelrealm.client.model.UpdatePassageCommentRequest
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.anchor.ChapterAnchors
import com.novelrealm.mobile.core.data.comments.discussion.CommentMessage
import com.novelrealm.mobile.core.data.comments.discussion.DiscussionOrigin
import com.novelrealm.mobile.core.data.comments.discussion.DiscussionPage
import com.novelrealm.mobile.core.data.comments.discussion.DiscussionSource
import com.novelrealm.mobile.core.data.comments.discussion.EditComment
import com.novelrealm.mobile.core.data.comments.draft.CommentField
import com.novelrealm.mobile.core.data.comments.discussion.ReadingReactions
import com.novelrealm.mobile.core.data.discussion.DiscussionComposerStore
import com.novelrealm.mobile.core.data.discussion.DiscussionUpdatesRepository
import com.novelrealm.mobile.core.data.passage.PassageRepository
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.map
import com.novelrealm.mobile.core.ui.comment.discussion.CommentInput
import com.novelrealm.mobile.core.ui.comment.discussion.CommentOrder
import com.novelrealm.mobile.core.ui.comment.discussion.ComposerTarget
import com.novelrealm.mobile.core.ui.comment.thread.toThreadComment
import com.novelrealm.mobile.feature.reader.passage.text.NO_BLOCK

internal class PassageCommentSource(
    private val chapterId: Long,
    private val passages: PassageRepository,
    private val updates: DiscussionUpdatesRepository,
    private val tools: DiscussionComposerStore,
    private val state: () -> PassageSocialUiState,
    private val anchors: () -> ChapterAnchors?,
) : DiscussionSource<CreatePassageCommentRequest>, ReadingReactions {
    override val origin = DiscussionOrigin(Target.PASSAGE_COMMENT, "chapter-$chapterId", chapterId)
    override val requestSerializer = CreatePassageCommentRequest.serializer()
    override val orders = listOf(CommentOrder.Oldest)
    override val changes = updates.changes(chapterId, SourceKind.PASSAGE_COMMENT)

    override val edit: EditComment = { id, message ->
        val request = UpdatePassageCommentRequest(message.body, message.mentionedUserIds, message.spoiler)

        passages.update(id, request).map { it.toThreadComment() }
    }

    override suspend fun page(order: CommentOrder, page: Int, size: Int): ApiResult<DiscussionPage> {
        val current = state()
        val block = checkNotNull(current.threadBlock)

        return passages.thread(chapterId, block, current.threadAnchors(block, anchors())).map { rows ->
            DiscussionPage(rows.map { it.toThreadComment() }, last = true,
                total = rows.sumOf { it.replies.size.toLong() } + rows.count { !it.deleted })
        }
    }

    override fun request(message: CommentMessage, parentId: Long?): CreatePassageCommentRequest {
        val block = checkNotNull(state().threadBlock)
        val text = anchors()
        val anchor = text.anchorOf(block)
        val gif = message.gif

        return CreatePassageCommentRequest(
            blockIndex = block, body = message.body, spoiler = message.spoiler, parentId = parentId,
            mentionedUserIds = message.mentionedUserIds, gifUrl = gif?.url, gifPreviewUrl = gif?.previewUrl,
            gifId = gif?.id?.takeIf { it.isNotBlank() }, gifWidth = gif?.width, gifHeight = gif?.height,
            textHash = anchor?.textHash, prevHash = anchor?.previousHash, nextHash = anchor?.nextHash,
            excerpt = anchor?.let { text?.excerptAt(block) },
        )
    }

    override suspend fun send(request: CreatePassageCommentRequest, key: String) =
        passages.comment(chapterId, request, key).map { it.toThreadComment() }

    override suspend fun delete(id: Long) = passages.delete(id)

    override suspend fun react(id: Long, emoji: String, active: Boolean) = passages.reactToComment(id, emoji, active)

    override suspend fun vote(id: Long, value: Int, active: Boolean) = passages.voteComment(id, value, active)

    override suspend fun reactors(id: Long) = passages.commentReactors(id)

    override suspend fun suggest(replyTo: Long?, query: String) =
        tools.mentionSuggestions(checkNotNull(state().mentionPlace(chapterId, anchors(), replyTo)), query)

    override suspend fun markSeen(id: Long) {
        updates.markSeen(SourceKind.PASSAGE_COMMENT, id)
    }
}

internal val PassageInput = CommentInput(PassageRepository.MAX_BODY_LENGTH,
    replyFallback = R.string.reader_passage_reply_default_label)

internal fun passageSlot(block: Int, hash: String?) = "passage-$block-${hash.orEmpty()}"

internal fun passageField(block: Int, hash: String?, recount: () -> Unit, changed: (Int) -> Unit): CommentField {
    val name = passageSlot(block, hash)

    return CommentField(name, slot = { target ->
        when (target) {
            ComposerTarget.NewThread -> name
            is ComposerTarget.Reply -> "$name-reply-${target.toCommentId}"
            is ComposerTarget.Edit -> "$name-edit-${target.comment.id}"
        }
    }, countChanged = changed, input = PassageInput.takeUnless { block == NO_BLOCK }, recount = recount)
}
