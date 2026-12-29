package com.novelrealm.mobile.core.data.comments.discussion

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.comments.draft.CommentField
import com.novelrealm.mobile.core.data.comments.draft.DiscussionComposer
import com.novelrealm.mobile.core.data.comments.draft.commentDrafts
import com.novelrealm.mobile.core.data.comments.draft.toCommentDraft
import com.novelrealm.mobile.core.data.composer.DraftFolder
import com.novelrealm.mobile.core.data.discussion.DiscussionComposerStore
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.core.ui.comment.discussion.CommentOrder
import com.novelrealm.mobile.core.ui.comment.discussion.ComposerTarget
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.core.ui.comment.discussion.seen
import com.novelrealm.mobile.core.ui.comment.discussion.withEdited
import com.novelrealm.mobile.core.ui.comment.discussion.withPublished
import com.novelrealm.mobile.core.ui.comment.thread.ThreadComment
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.gif.GifFavoriteSet
import com.novelrealm.mobile.core.ui.mentionpicker.MentionAutocomplete
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One screen lifetime. A change of field keeps the other fields' drafts and any send still awaiting its answer. */
internal class Discussion<R : Any>(
    private val source: DiscussionSource<R>,
    private val host: DiscussionHost,
    private val tools: DiscussionComposerStore,
    folder: DraftFolder? = null,
) {
    private val scope = host.scope
    private val current = host.current
    private val update = host.update
    private val feedback = DiscussionFeedback(source, host) { field }
    private val pages = DiscussionPages(source, host)
    private val picker by lazy { tools.gifPicker(scope) { next -> update { it.copy(picker = next) } } }
    private val recovery = commentDrafts(folder.takeIf { source.origin.keepsDrafts },
        source.origin.draftPlace, scope, source.requestSerializer)
    private var field: CommentField? = null
    private val mentions = MentionAutocomplete(
        suggestions = { target: ComposerTarget, query ->
            source.suggest((target as? ComposerTarget.Reply)?.toCommentId, query)
        },
        scope = scope,
        place = { field?.let { current().target } },
    ) { next -> update { it.copy(mentions = next) } }

    private val composer = DiscussionComposer(host, mentions, recovery, ::refreshGifs)
    private val sending = mutableSetOf<String>()
    private var deferredRefresh = false
    private var changed: (Set<Int?>) -> Boolean = { true }

    init {
        update {
            it.copy(kind = source.origin.kind, orders = source.orders, order = source.orders.first(),
                isLoading = false)
        }

        scope.onReturn(host.watchers) { if (field != null) composer.catchUp() }
        scope.launch { recovery.clearsElsewhere.collect { if (field != null) composer.catchUp() } }
        scope.launch {
            tools.gifFavorites().collect { favorites ->
                update { it.copy(gifFavorites = GifFavoriteSet(favorites)) }
            }
        }

        scope.launch {
            tools.currentUser().dataOrNull()?.let { me ->
                update { it.copy(myUserId = me.id, myAvatarUrl = me.avatarUrl, myPseudo = me.pseudo) }
            }
        }
    }

    fun follow(onChange: (Set<Int?>) -> Boolean = { true }) {
        changed = onChange
        scope.followDiscussion(source.changes, host.watchers, ::refresh)
    }

    fun open(next: CommentField = CommentField(), highlight: Long? = null) {
        field = next
        feedback.reactors(null)
        pages.reset(highlight)
        composer.open(next, next.name in sending)
        pages.load()
        highlight?.let(pages::reveal)
    }

    fun close() {
        field = null
        composer.close()
        pages.reset()
        feedback.reactors(null)
    }

    fun refresh(blocks: Set<Int?> = setOf(ANY_BLOCK)) {
        if (sending.isNotEmpty()) deferredRefresh = true
        else if (changed(blocks) && field != null) pages.refresh()
    }

    fun reload() = pages.refresh()

    fun refreshGifs() {
        scope.launch {
            val available = tools.gifsAvailable()
            update { it.copy(gifAvailable = available) }
        }
    }

    fun onAction(action: DiscussionAction) {
        when (action) {
            DiscussionAction.Retry -> pages.load()
            DiscussionAction.LoadMore -> pages.loadMore()
            DiscussionAction.LoadPrevious -> pages.loadMore(previous = true)
            is DiscussionAction.Order -> reorder(action.order)
            is DiscussionAction.Reveal -> pages.reveal(action.commentId)
            DiscussionAction.Send -> field?.let(::send)
            is DiscussionAction.Feedback -> feedback.onAction(action)
            is DiscussionAction.Composer -> composer.edit(action)
            is DiscussionAction.Picker -> picker.onAction(action.action)
            is DiscussionAction.ToggleGifFavorite -> tools.toggleGifFavorite(action.gif) { refusal ->
                update { it.copy(actionError = refusal.toUiText()) }
            }
            is DiscussionAction.OpenUser -> Unit
            is DiscussionAction.Notice -> update { it.seen(action) }
        }
    }

    private fun reorder(order: CommentOrder) {
        if (order == current().order || order !in source.orders || current().isSending) return

        pages.reset()
        update { it.copy(order = order) }
        pages.load()
    }

    private fun send(at: CommentField) {
        val before = current()
        val target = before.target

        if (!before.canSend || !sending.add(at.name)) return

        val slot = at.slot(target)
        val message = composer.prepareSend()
        val draft = before.toCommentDraft(mentions.pickedMentions)
        val reply = target as? ComposerTarget.Reply
        val request = if (target is ComposerTarget.Edit) null else source.request(message, reply?.toCommentId)

        if (before.reading) deferredRefresh = true
        pages.invalidate()

        scope.launch {
            val retry = request != null && recovery.isRetry(slot, request)
            val result = if (target is ComposerTarget.Edit) {
                withContext(NonCancellable) { source.edit(target.comment.id, message) }
            } else {
                recovery.send(slot, checkNotNull(request), draft) { key -> source.send(request, key) }
            }

            sending.remove(at.name)
            finish(at, target, result)

            afterSend(at, retry && result is ApiResult.Success)
        }
    }

    private fun afterSend(at: CommentField, retried: Boolean) {
        if (deferredRefresh) {
            deferredRefresh = false
            refresh()
        } else if (retried) at.recount?.invoke()
    }

    private fun finish(at: CommentField, target: ComposerTarget, result: ApiResult<ThreadComment>?) {
        val visible = field?.name == at.name
        val slot = at.slot(target)

        if (result !is ApiResult.Success) {
            val error = (result as? ApiResult.Error)?.toUiText()
                ?: UiText.Resource(R.string.ui_comment_save_failed_message)

            return composer.failed(at, slot, error)
        }

        val comment = result.data
        composer.posted(at, slot, visible)

        if (target is ComposerTarget.Edit) recovery.clear(slot)
        else if (!visible || !current().holds(comment.id)) at.countChanged(1)

        if (!visible) return

        update {
            if (target is ComposerTarget.Edit) it.withEdited(comment, target.rootId)
            else it.withPublished(comment, (target as? ComposerTarget.Reply)?.rootId)
        }

        composer.published()

        if (target == ComposerTarget.NewThread && current().firstPage > 0) pages.load()

        if (!current().holds(comment.id) || current().reading) pages.reveal(comment.id)
    }
}
