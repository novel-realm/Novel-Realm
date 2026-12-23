package com.novelrealm.mobile.feature.reader.passage.social

import com.novelrealm.client.model.CreatePassageCommentRequest
import com.novelrealm.client.model.PassageCommentResponse
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.comment.thread.toThreadComment
import com.novelrealm.mobile.core.data.account.MentionPlace
import com.novelrealm.mobile.core.data.anchor.AnchorTrio
import com.novelrealm.mobile.core.data.anchor.ChapterAnchors
import com.novelrealm.mobile.core.data.anchor.StoredAnchor
import com.novelrealm.mobile.feature.reader.comment.composer.CommentDraft
import com.novelrealm.mobile.feature.reader.passage.text.NO_BLOCK

/**
 * The comment of the draft on the paragraph at [block], with the anchor and the excerpt of the paragraph when the
 * [anchors] of the chapter hold it.
 */
internal fun PassageSocialUiState.commentRequest(block: Int, mentioned: List<Long>, anchors: ChapterAnchors?):
    CreatePassageCommentRequest {
    val anchor = anchors.anchorOf(block)

    return CreatePassageCommentRequest(
        blockIndex = block, body = draft.trim(), spoiler = spoiler, parentId = replyTo?.id,
        mentionedUserIds = mentioned, gifUrl = attachedGif?.url, gifPreviewUrl = attachedGif?.previewUrl,
        gifId = attachedGif?.id?.takeIf { it.isNotBlank() }, gifWidth = attachedGif?.width,
        gifHeight = attachedGif?.height, textHash = anchor?.textHash, prevHash = anchor?.previousHash,
        nextHash = anchor?.nextHash, excerpt = anchor?.let { anchors?.excerptAt(block) },
    )
}

internal fun PassageSocialUiState.afterPost(block: Int, created: PassageCommentResponse,
    parent: Long?): PassageSocialUiState {
    if (draftBlock != block) return copy(activity = activity.withCommentCountChange(block, 1))

    val sent = withCommentSent(block, created.id)

    return if (threadBlock == block) sent.copy(thread = thread.withPost(created, parent))
    else sent.copy(highlightedCommentId = null)
}

/** Whether the draft holds only what the app wrote in it: nothing, or the mention its reply opened with. */
internal val PassageSocialUiState.nothingTyped: Boolean
    get() = attachedGif == null && (draft.isEmpty() || draft == replyTo?.let(::mentionOf))

/** The composer opened or closed on its draft: a reply nothing was typed in ends there. */
internal fun PassageSocialUiState.withEditing(active: Boolean): PassageSocialUiState =
    if (active || replyTo == null || !nothingTyped) copy(editing = active) else withDraftCleared()

internal fun PassageSocialUiState.mentionOf(comment: PassageCommentResponse): String =
    mentionedBy(comment)?.let { "$MENTION_TRIGGER${it.pseudo} " }.orEmpty()

/** The author a reply to [comment] mentions from the start. */
internal fun PassageSocialUiState.mentionedBy(comment: PassageCommentResponse): AvatarIdentity? =
    comment.toThreadComment().mentionedOnReply(root = thread.any { it.id == comment.id })

/**
 * The passages the thread of [block] is made of, each as stored, its index included, which tells apart identical
 * lines: the paragraph as hashed now, then the passages placed on it, whose comments may hang on a former text of it,
 * and the one a link opened the thread for. A thread of a passage gone from the text is made of that passage alone.
 */
internal fun PassageSocialUiState.threadAnchors(block: Int, anchors: ChapterAnchors?): List<StoredAnchor> {
    moved?.takeIf { block == NO_BLOCK }?.let { return it.anchors }

    val current = anchors.anchorOf(block)?.let { StoredAnchor(block, it.textHash, it.previousHash, it.nextHash) }
    val linked = landed?.takeIf { block == threadBlock }

    return (listOfNotNull(current) + placed[block].orEmpty().map { it.stored } + listOfNotNull(linked))
        .distinctBy { it.blockIndex to it.trio }
}

/** The paragraph of the open thread when [after] places other passages on it, whose thread is then read again. */
internal fun PassageSocialUiState.threadReplacedIn(after: PassageSocialUiState, anchors: ChapterAnchors?): Int? {
    val block = threadBlock?.takeIf { it == after.threadBlock } ?: return null

    val before = threadAnchors(block, anchors).map { anchor -> anchor.blockIndex to anchor.trio }
    val now = after.threadAnchors(block, anchors).map { anchor -> anchor.blockIndex to anchor.trio }

    return block.takeIf { before != now }
}

/**
 * Where the mentions of the open thread are suggested from: the members of the thread of the passage placed on its
 * paragraph with the most comments, else of the paragraph as hashed now, each named as stored.
 */
internal fun PassageSocialUiState.mentionPlace(chapterId: Long, anchors: ChapterAnchors?): MentionPlace? =
    threadBlock?.let { block ->
        val mostCommented = placed[block].orEmpty().filter { it.commentCount > 0 }.maxByOrNull { it.commentCount }
        val passage = mostCommented?.stored ?: threadAnchors(block, anchors).firstOrNull()

        MentionPlace.Passage(chapterId, passage?.blockIndex ?: block, replyTo?.id, passage?.trio)
    }

/** The anchor of the paragraph at [block] as hashed now; null without the hashes of the chapter, or past its end. */
internal fun ChapterAnchors?.anchorOf(block: Int): AnchorTrio? =
    this?.takeIf { block in it.hashes.indices }?.anchorAt(block)

internal fun PassageSocialUiState.toCommentDraft(mentions: Map<Long, String>) = CommentDraft(
    draft, mentions, attachedGif, spoiler, replyTo?.tombstone()?.copy(pseudo = replyTo.pseudo, replies = emptyList()),
)
