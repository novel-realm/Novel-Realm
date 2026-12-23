package com.novelrealm.mobile.feature.reader.passage.social

import com.novelrealm.client.model.CreatePassageCommentRequest
import com.novelrealm.client.model.GifResponse
import com.novelrealm.client.model.PassageCommentResponse
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.comment.thread.toThreadComment
import com.novelrealm.mobile.core.data.account.MentionPlace
import com.novelrealm.mobile.core.data.anchor.AnchorTrio
import com.novelrealm.mobile.core.data.anchor.ChapterAnchors
import com.novelrealm.mobile.core.data.anchor.StoredAnchor
import com.novelrealm.mobile.core.data.submission.DraftRecovery
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.mentionpicker.MentionAutocomplete
import com.novelrealm.mobile.core.ui.mentionpicker.MentionSuggestionsUiState
import com.novelrealm.mobile.feature.reader.comment.composer.CommentDraft
import com.novelrealm.mobile.feature.reader.passage.text.NO_BLOCK
import kotlinx.coroutines.flow.StateFlow

internal data class PassageDraft(val text: String, val caret: Int, val gif: GifResponse?, val spoiler: Boolean,
    val reply: PassageCommentResponse?, val mentions: Map<Long, String>, val error: UiText?) {
    fun restore(state: PassageSocialUiState) = state.copy(draft = text, caret = caret, attachedGif = gif,
        spoiler = spoiler, replyTo = reply, error = error, editing = error != null)

    companion object {
        fun capture(state: PassageSocialUiState, mentions: Map<Long, String>) =
            PassageDraft(state.draft, state.caret, state.attachedGif, state.spoiler, state.replyTo,
                mentions, state.error)
    }
}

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
    get() = draft.isEmpty() || draft == replyTo?.let(::mentionOf)

internal fun PassageSocialUiState.mentionOf(comment: PassageCommentResponse): String =
    mentionedBy(comment)?.let { "$MENTION_TRIGGER${it.pseudo} " }.orEmpty()

/** The author a reply to [comment] mentions from the start. */
internal fun PassageSocialUiState.mentionedBy(comment: PassageCommentResponse): AvatarIdentity? =
    comment.toThreadComment().mentionedOnReply(root = thread.any { it.id == comment.id })

internal class PassageDrafts(private val state: StateFlow<PassageSocialUiState>,
    private val mentions: MentionAutocomplete<MentionPlace>,
    private val update: ((PassageSocialUiState) -> PassageSocialUiState) -> Unit,
    private val recovery: DraftRecovery<CommentDraft, CreatePassageCommentRequest>,
    private val refreshGifs: () -> Unit) {
    private val drafts = mutableMapOf<Int, PassageDraft>()

    private fun keep(anchors: ChapterAnchors?) {
        val draft = state.value
        val block = draft.threadBlock ?: return

        val slot = passageSlot(block, anchors.anchorOf(block)?.textHash)
        recovery.keep(slot, draft.toCommentDraft(mentions.pickedMentions))
    }

    private fun resume(anchors: ChapterAnchors?) {
        recovery.stopReading()

        val current = state.value
        val block = current.threadBlock ?: return

        val hasDraft = current.draft.isNotEmpty() || current.attachedGif != null

        if (current.isSending || current.moved != null || hasDraft) return

        recovery.resume(passageSlot(block, anchors.anchorOf(block)?.textHash)) { saved ->
            mentions.restore(saved.mentions)
            update { opened ->
                val target = saved.reply?.let { opened.thread.currentReplyTarget(it) }
                opened.copy(draft = saved.text, caret = saved.text.length, spoiler = saved.spoiler,
                    replyTo = target, attachedGif = saved.gif)
            }
        }
    }

    /** A passage gone from the text takes no comment: its thread shows no composer, and opens none. */
    fun edit(action: PassageSocialAction.Draft, anchors: ChapterAnchors?) {
        if (state.value.isSending || state.value.moved != null) return

        when (action) {
            is PassageSocialAction.PickMention -> {
                mentions.remember(action.user.id, action.user.pseudo)
                mentions.cancelSearch()
            }
            PassageSocialAction.DismissMentions ->
                mentions.dismiss(state.value.draft, state.value.caret)
            is PassageSocialAction.StartReply -> if (state.value.nothingTyped) rememberAuthor(action.comment)
            else -> Unit
        }

        update { it.afterDraft(action) }

        if (action.opensComposer && !state.value.gifAvailable) refreshGifs()

        if (action.changesContent) keep(anchors)

        if (action is PassageSocialAction.ChangeDraft || action == PassageSocialAction.InsertMentionTrigger) {
            mentions.suggest(state.value.draft, state.value.caret)
        }
    }

    private fun rememberAuthor(comment: PassageCommentResponse) {
        val author = state.value.mentionedBy(comment) ?: return
        val id = author.userId ?: return

        mentions.remember(id, author.pseudo.orEmpty())
    }

    fun open(blockIndex: Int, sending: Boolean, moved: MovedPassage?, anchors: ChapterAnchors?) {
        val previous = state.value
        val saved = drafts.remove(blockIndex)

        if (previous.draftBlock != blockIndex) {
            previous.draftBlock?.let { block ->
                if (previous.draft.isNotEmpty() || previous.attachedGif != null || previous.replyTo != null) {
                    drafts[block] = PassageDraft.capture(previous, mentions.pickedMentions)
                }
            }

            mentions.restore(saved?.mentions.orEmpty())
        }

        update {
            val opened = it.withThreadOpened(blockIndex, moved).copy(isSending = sending)
            saved?.restore(opened) ?: opened
        }

        resume(anchors)
    }

    fun close() {
        recovery.stopReading()
        mentions.cancelSearch()
        update { it.withThreadClosed() }
    }

    fun beginSend(block: Int, anchors: ChapterAnchors?): CreatePassageCommentRequest {
        recovery.stopReading()

        val current = state.value
        val users = mentions.mentionedUserIds(current.draft.trim())
        mentions.cancelSearch()
        update {
            it.copy(isSending = true, editing = false, error = null, highlightedCommentId = null,
                mentions = MentionSuggestionsUiState.Closed)
        }

        return current.commentRequest(block, users, anchors)
    }

    fun finishSend(result: ApiResult<PassageCommentResponse>, request: CreatePassageCommentRequest) {
        val block = request.blockIndex
        val current = state.value.draftBlock == block

        when (result) {
            is ApiResult.Success -> {
                drafts.remove(block)

                if (current) mentions.forget()
                update { it.afterPost(block, result.data, request.parentId) }
            }
            is ApiResult.Error -> {
                val message = result.toUiText()

                if (current) update { it.copy(isSending = false, editing = true, error = message) }
                else drafts[block]?.let { drafts[block] = it.copy(error = message) }
            }
        }
    }
}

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

internal fun passageSlot(block: Int, hash: String?) = "passage-$block-${hash.orEmpty()}"

internal fun PassageSocialUiState.toCommentDraft(mentions: Map<Long, String>) = CommentDraft(
    draft, mentions, attachedGif, spoiler, replyTo?.tombstone()?.copy(replies = emptyList()),
)

private val PassageSocialAction.Draft.opensComposer: Boolean
    get() = this is PassageSocialAction.StartReply || this == PassageSocialAction.SetEditing(true)

private val PassageSocialAction.Draft.changesContent: Boolean
    get() = when (this) {
        is PassageSocialAction.SetEditing, PassageSocialAction.DismissMentions,
        PassageSocialAction.OpenGifPicker, PassageSocialAction.CloseGifPicker -> false
        else -> true
    }
