package com.novelrealm.mobile.feature.reader.comment.discussion

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.client.model.ChapterCommentResponse
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonKind
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyScreen
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeleton
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeletonPattern
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.comment.thread.CommentThread
import com.novelrealm.mobile.core.ui.comment.thread.CommentThreadActions
import com.novelrealm.mobile.core.ui.comment.thread.CommentThreadStyle
import com.novelrealm.mobile.core.ui.comment.thread.ThreadComment
import com.novelrealm.mobile.core.ui.comment.thread.containsComment
import com.novelrealm.mobile.core.ui.comment.thread.toThreadComment
import com.novelrealm.mobile.core.ui.composer.ComposerPrompt
import com.novelrealm.mobile.core.ui.discussion.DiscussionError
import com.novelrealm.mobile.core.ui.discussion.DiscussionPaperTheme
import com.novelrealm.mobile.core.ui.discussion.MissingCommentNotice
import com.novelrealm.mobile.core.ui.discussion.PendingComment
import com.novelrealm.mobile.core.ui.discussion.pendingComment
import com.novelrealm.mobile.core.ui.discussion.rememberHighlighted
import com.novelrealm.mobile.core.ui.discussion.rememberThreads
import com.novelrealm.mobile.core.ui.discussion.visibleDiscussion
import com.novelrealm.mobile.core.ui.gif.GifFavoriteHearts
import com.novelrealm.mobile.core.ui.gif.GifFavoriteSet
import com.novelrealm.mobile.feature.reader.chapter.NO_COMMENT
import com.novelrealm.mobile.feature.reader.comment.composer.displayTitle
import com.novelrealm.mobile.feature.reader.reaction.ReactionPalettePanel
import com.novelrealm.mobile.feature.reader.reactors.ReactorsPanel
import com.novelrealm.mobile.feature.reader.style.ReaderStyle

/** How much of the end of its thread a new reply shows, in reveal margins. */
private const val REPLY_SPAN_IN_MARGINS = 3

@Composable
internal fun ChapterCommentsPanel(
    discussion: ChapterDiscussion,
    style: ReaderStyle,
    onOpenUser: (Long) -> Unit,
    viewModel: ChapterCommentsViewModel = viewModel(
        key = commentsKey(discussion.chapterId),
        factory = ChapterCommentsViewModel.factory(discussion.chapterId),
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val revealedId = discussion.revealedId

    SideEffect(revealedId) {
        if (revealedId != NO_COMMENT) viewModel.onAction(ChapterCommentsAction.Reveal(revealedId))
    }

    DiscussionPaperTheme(style.foreground, style.appearance) {
        this.ChapterCommentsContent(
            uiState = uiState.withPendingRemovals(),
            foreground = style.foreground,
            onAction = { action ->
                if (action is ChapterCommentsAction.OpenUser) onOpenUser(action.userId) else viewModel.onAction(action)
            },
        )
    }
}

/** The key of the discussion of a chapter: its section in the page and its composer share one ViewModel. */
internal fun commentsKey(chapterId: Long): String = "comments-$chapterId"

/** The discussion of a chapter, with [revealedId] a message the reader was opened for, to load and highlight. */
internal data class ChapterDiscussion(val chapterId: Long, val revealedId: Long = NO_COMMENT)

@Composable
internal fun NrAppearance.ChapterCommentsContent(uiState: ChapterCommentsUiState, foreground: Color,
    onAction: (ChapterCommentsAction) -> Unit, modifier: Modifier = Modifier) {
    val appearance = this

    val roots = rememberThreads(uiState.threads) { it.toThreadComment() }
    val post = uiState.pendingPost()
    val gifDescription = stringResource(R.string.reader_comment_gif_attachment_description)
    // The draft shares this state: each key typed would otherwise give every thread a new instance, and recompose it.
    val shown = remember(roots, uiState.arrivals, post) {
        visibleDiscussion(roots, uiState.arrivals, post, newestFirst = true)
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
        NrText(NrTextRole.Section, commentsTitle(uiState.total).resolve())

        if (!uiState.isSending) {
            val kept = uiState.draft.ifBlank {
                uiState.attachedGif?.let { gifDescription }.orEmpty()
            }

            val answered = if (uiState.target is ComposerTarget.Reply) uiState.displayTitle.resolve() else null

            ComposerPrompt(kept.takeUnless { uiState.nothingTyped || uiState.target is ComposerTarget.Edit },
                onOpen = { onAction(uiState.reopening()) }, answered = answered)
        }

        if (uiState.commentMissing) MissingCommentNotice()

        appearance.ChapterRows(uiState, shown, CommentThreadStyle(foreground, NrSpace.none), onAction)

        appearance.ChapterPagination(uiState, onAction, Modifier.align(Alignment.CenterHorizontally))
    }
}

@Composable
private fun NrAppearance.ChapterPagination(uiState: ChapterCommentsUiState, onAction: (ChapterCommentsAction) -> Unit,
    modifier: Modifier = Modifier) {
    if (uiState.threads.isEmpty() || uiState.endReached) return

    val status = if (uiState.isLoadingMore) NrButtonStatus.Loading else NrButtonStatus.Ready
    NrButton(NrButtonSpec(stringResource(R.string.reader_comment_more_label), NrButtonKind.Text, status),
        { onAction(ChapterCommentsAction.LoadMore) }, modifier, owner = this@ChapterPagination)
}

@Composable
private fun NrAppearance.ChapterRows(uiState: ChapterCommentsUiState, shown: List<ThreadComment>,
    style: CommentThreadStyle,
    onAction: (ChapterCommentsAction) -> Unit) {
    val appearance = this

    val byId = remember(uiState.threads) {
        uiState.threads.flatMap { listOf(it) + it.replies }.associateBy { it.id }
    }

    when {
        uiState.isLoading && shown.isEmpty() -> NrSkeleton(NrSkeletonPattern.Row, owner = appearance)
        uiState.error != null -> appearance.DiscussionError(uiState.error.resolve(), onRetry =
            { onAction(ChapterCommentsAction.Retry) })
        shown.isEmpty() && uiState.arrivals.isEmpty() -> EmptyScreen(stringResource(R.string.reader_comment_empty),
            Modifier.fillMaxWidth().height(NrSize.expandedBar * 2))
        else -> ReactionPalettePanel(content = { palette ->
            val favorites = uiState.gifFavorites
            val bound = remember(byId, favorites, onAction) { threadActions(byId, favorites, onAction) }

            ReactorsPanel(passage = false, onOpenUser = bound.onOpenUser, content = { showReactions ->
                val actions = remember(bound, palette, showReactions) {
                    bound.copy(palette = palette, onShowReactions = showReactions)
                }

                appearance.ChapterThreads(shown, uiState.highlightedCommentId, actions, style)
            })
        })
    }
}

@Composable
private fun NrAppearance.ChapterThreads(shown: List<ThreadComment>, highlightedId: Long?,
    actions: CommentThreadActions, style: CommentThreadStyle) {
    shown.forEach { root ->
        key(root.id) {
            this@ChapterThreads.CommentThread(rememberHighlighted(root, highlightedId), actions,
                Modifier.threadReveal(root, highlightedId), style)
        }
    }
}

/**
 * Brings the thread of a message just published or edited into view, as the sheet that wrote it no longer covers the
 * page. A reply ends its thread, so the end of the thread is shown. Both clear the reader's bars.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.threadReveal(root: ThreadComment, revealedId: Long?): Modifier {
    val requester = remember { BringIntoViewRequester() }
    val size = remember { mutableStateOf(IntSize.Zero) }
    val margin = with(LocalDensity.current) { NrSize.expandedBar.toPx() }
    val target = revealedId?.takeIf { root.containsComment(it) }

    LaunchedEffect(target) {
        if (target == null) return@LaunchedEffect

        // The new message, or the replies it unfolds, is measured on the next frame.
        withFrameNanos { }

        val end = size.value.height.toFloat()
        val start = if (target == root.id) 0f else end - margin * REPLY_SPAN_IN_MARGINS
        requester.bringIntoView(Rect(0f, start - margin, size.value.width.toFloat(), end + margin))
    }

    return bringIntoViewRequester(requester).onSizeChanged { size.value = it }
}

private fun ChapterCommentsUiState.pendingPost(): PendingComment? {
    if (!isSending) return null

    val message = pendingComment(draft, AvatarIdentity(myUserId, myPseudo, myAvatarUrl), attachedGif)

    return when (val at = target) {
        ComposerTarget.NewThread -> PendingComment(null, message)
        is ComposerTarget.Reply -> PendingComment(at.rootId, message)
        is ComposerTarget.Edit -> PendingComment(at.rootId,
            at.comment.toThreadComment().copy(body = draft, sending = true))
    }
}

private fun threadActions(
    commentsById: Map<Long, ChapterCommentResponse>,
    gifFavorites: GifFavoriteSet,
    onAction: (ChapterCommentsAction) -> Unit,
): CommentThreadActions {
    // The root a reply hangs from, or null for the root itself.
    val rootOfReply = { comment: ThreadComment, root: ThreadComment -> root.id.takeIf { comment.id != root.id } }

    return CommentThreadActions(
        onReply = { target, root ->
            val author = target.author
            val mention = target.mentionedOnReply(root = target.id == root.id) != null
            onAction(ChapterCommentsAction.StartReply(root.id, author.userId, author.pseudo, mention, target.id))
        },
        onDelete = { comment, root ->
            commentsById[comment.id]?.let { onAction(ChapterCommentsAction.Delete(it, rootOfReply(comment, root))) }
        },
        onOpenUser = { userId -> onAction(ChapterCommentsAction.OpenUser(userId)) },
        onSeen = { id -> onAction(ChapterCommentsAction.Seen(id)) },
        onEdit = { comment, root ->
            commentsById[comment.id]?.let { onAction(ChapterCommentsAction.StartEdit(it, rootOfReply(comment, root))) }
        },
        onToggleReaction = { comment, _, emoji -> onAction(ChapterCommentsAction.React(comment.id, emoji)) },
        onVote = { comment, _, value -> onAction(ChapterCommentsAction.Vote(comment.id, value)) },
        onHighlightShown = { onAction(ChapterCommentsAction.HighlightShown) },
        gifFavorites = GifFavoriteHearts(gifFavorites) { onAction(ChapterCommentsAction.ToggleGifFavorite(it)) },
    )
}

/** What a tap on the field at rest opens: the comment it shows, whoever it answers. */
private fun ChapterCommentsUiState.reopening(): ChapterCommentsAction = when (val shown = target) {
    is ComposerTarget.Reply ->
        ChapterCommentsAction.StartReply(shown.rootId, null, shown.toPseudo, mention = false, shown.toCommentId)
    else -> ChapterCommentsAction.StartNewThread
}
