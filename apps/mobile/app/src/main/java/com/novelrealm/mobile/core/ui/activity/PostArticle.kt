package com.novelrealm.mobile.core.ui.activity

import android.graphics.Bitmap
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.appbar.appBarInsets
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.social.likeAction
import com.novelrealm.mobile.core.designsystem.social.likeGestures
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrDivider
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.core.ui.avatar.UserAvatar
import com.novelrealm.mobile.core.ui.avatar.displayName
import com.novelrealm.mobile.core.ui.avatar.identity
import com.novelrealm.mobile.core.ui.avatar.profileLink
import com.novelrealm.mobile.core.ui.bookcard.BookBackdrop
import com.novelrealm.mobile.core.ui.bookcard.BookHeading
import com.novelrealm.mobile.core.ui.bookcard.BookPlacement
import com.novelrealm.mobile.core.ui.bookcard.BookSurface
import com.novelrealm.mobile.core.ui.bookcard.cacheBookRow
import com.novelrealm.mobile.core.ui.date.rememberCompactTimeLabel
import com.novelrealm.mobile.core.ui.date.fullTimeLabel
import com.novelrealm.mobile.core.ui.date.rememberDatePatterns
import com.novelrealm.mobile.core.ui.favorite.BookLibraryAction
import com.novelrealm.mobile.core.ui.postcaption.PostVeil
import com.novelrealm.mobile.core.ui.postcaption.postVeil

@Immutable
data class ArticleEvents(
    val author: () -> Unit,
    val book: () -> Unit,
    val media: (Int) -> Unit,
    val reveal: () -> Unit,
    val react: () -> Unit,
    val onShowLikes: ((postId: Long, count: Long) -> Unit)? = null,
    val open: (() -> Unit)? = null,
    val menu: (() -> Unit)? = null,
    val card: (suspend (Int) -> Bitmap?)? = null,
    val reply: () -> Unit = {},
    val share: (() -> Unit)? = null,
    val send: (() -> Unit)? = null,
    val library: BookLibraryAction? = null,
    val member: (Long) -> Unit = {},
) {
    val attachments = PostMediaActions(media, menu, card, member)
    internal val format = if (open == null) PostFormat.Opened else PostFormat.Feed
}

@Immutable
data class PostMediaActions(val media: ((Int) -> Unit)?, val menu: (() -> Unit)? = null,
    val card: (suspend (Int) -> Bitmap?)? = null, val member: (Long) -> Unit = {})

internal enum class PostFormat { Activity, Feed, Opened, Message }

@Composable
fun PostArticle(post: SocialPostResponse, events: ArticleEvents, modifier: Modifier = Modifier,
    veil: NrVeilReason? = post.postVeil(revealed = false)) {
    val opened = events.format == PostFormat.Opened
    val like = events.rememberPostLike(post, veil)
    val cover = post.articleBook(veil)?.coverImageUrl
    val frame = if (cover != null && events.format == PostFormat.Feed) modifier.cacheBookRow() else modifier

    val underBars = if (!opened) Modifier else Modifier
        .windowInsetsPadding(appBarInsets().only(WindowInsetsSides.Top))
        .padding(top = NrSize.bar)

    BookBackdrop(cover, BookSurface.Post, frame.fillMaxWidth()) {
        val doubleTap = like?.doubleTap(post.reacted, events.react)
        val gestures = Modifier.articleGestures(post, events, doubleTap)

        Column(gestures.then(underBars).padding(top = NrLayout.resultPadding)) {
            val inset = Modifier.fillMaxWidth().padding(horizontal = NrSpace.lg)

            Column(inset) {
                if (post.deleted) PostDeletionLabel(post)
                else {
                    PostHeader(post, events)
                    PostModerationLabel(post, Modifier.padding(top = NrSpace.sm))
                }

                ArticleBody(post, events, veil, likeAction(post.reacted, doubleTap))
                PostActionRow(post, veil, events, like?.bursts ?: 0)
            }

            NrDivider()
        }
    }
}

@Composable
private fun Modifier.articleGestures(post: SocialPostResponse, events: ArticleEvents,
    onDoubleTap: (() -> Unit)? = null): Modifier {
    val menu = events.menu.takeUnless { post.deleted }
    val open = events.open ?: return likeGestures(onDoubleTap, menu.takeIf { post.mine })

    return combinedClickable(
        onClickLabel = stringResource(R.string.ui_post_open_description),
        onLongClickLabel = menu?.let { stringResource(R.string.ui_post_actions_description) },
        onLongClick = menu,
        onClick = open,
    )
}

@Composable
private fun PostHeader(post: SocialPostResponse, events: ArticleEvents) {
    val author = post.author.identity
    val colors = materialAppearance().colors

    Row(horizontalArrangement = Arrangement.spacedBy(NrSpace.md), verticalAlignment = Alignment.CenterVertically) {
        // The adjacent name is the profile link for keyboard and screen reader users.
        UserAvatar(author, NrSocialGeometry.avatar, Modifier.clip(NrShape.circle).clearAndSetSemantics {}
            .focusProperties { canFocus = false }.profileLink(author, events.author))
        Column(Modifier.weight(1f, fill = false)) {
            NrText(NrTextRole.PostName, author.displayName(),
                Modifier.clip(NrShape.small).profileLink(author, events.author), NrTextOptions(color = colors.ink,
                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis))
            PostTime(post, events)
        }
    }
}

@Composable
internal fun PostTime(post: SocialPostResponse, events: ArticleEvents?) {
    val patterns = rememberDatePatterns()
    val age = rememberCompactTimeLabel(post.publishedAt, patterns).resolve()
    val suffix = post.editLabel()
    val semantics = if (events?.format == PostFormat.Opened) {
        val stamp = fullTimeLabel(post.publishedAt, patterns).resolve()

        Modifier.semantics { contentDescription = stamp + suffix }
    } else if (events != null) Modifier.articleGestures(post, events) else Modifier

    NrText(NrTextRole.PostMeta, age + suffix, semantics, NrTextOptions(color = materialAppearance().colors.inkMuted))
}

@Composable
@ReadOnlyComposable
fun SocialPostResponse.editLabel() = if (edited) " · " + stringResource(R.string.ui_comment_edited_label) else ""

@Composable
private fun ArticleBody(post: SocialPostResponse, events: ArticleEvents, veil: NrVeilReason?,
    like: CustomAccessibilityAction?) {
    val motion = materialAppearance().motion
    val covered = remember(post.id) { veil != null }
    val resize = if (covered) Modifier.animateContentSize(motion.effect()) else Modifier
    val ink = if (covered) Modifier.revealInk(veil) else Modifier

    Column {
        Column(resize.fillMaxWidth()) {
            PostCaption(post, events, veil, if (veil == null) ink.offering(like) else Modifier)
        }

        Column(resize.fillMaxWidth()) {
            ArticleHeading(post, events, veil)
        }

        Column(resize.fillMaxWidth()) {
            if (veil == null && !post.deleted) PostAttachment(post, events.attachments, events.format, ink)
        }
    }
}

/** The words read aloud as one, with [action] among what a screen reader can do on them. */
private fun Modifier.offering(action: CustomAccessibilityAction?): Modifier =
    if (action == null) this else semantics(mergeDescendants = true) { customActions = listOf(action) }

@Composable
private fun Modifier.revealInk(veil: NrVeilReason?): Modifier {
    val target = if (veil == null) 1f else 0f
    val fade = animateFloatAsState(target, materialAppearance().motion.effect(), label = "post")

    return graphicsLayer { alpha = fade.value }
}

@Composable
private fun PostCaption(post: SocialPostResponse, events: ArticleEvents, veil: NrVeilReason?,
    modifier: Modifier = Modifier) {
    if (veil != null) {
        PostVeil(veil, events.reveal, modifier.padding(top = NrSpace.sm))
    } else if (!post.deleted) {
        PostWords(post, events.attachments, events.format, modifier.padding(top = NrSpace.sm + NrSpace.hair))
    }
}

@Composable
private fun ArticleHeading(post: SocialPostResponse, events: ArticleEvents, veil: NrVeilReason?) {
    val heading = post.rememberArticleHeading(veil) ?: return

    BookHeading(heading, BookPlacement.Post(events.library),
        Modifier.padding(top = NrLayout.resultPadding, bottom = NrSpace.hair)
            .combinedClickable(onLongClick = events.menu, onClick = events.book))
}

internal fun SocialPostResponse.articleBook(veil: NrVeilReason?) =
    book.takeUnless { deleted || (veil == null && kind == SocialPostKind.QUOTE && !attachmentDeleted) }
