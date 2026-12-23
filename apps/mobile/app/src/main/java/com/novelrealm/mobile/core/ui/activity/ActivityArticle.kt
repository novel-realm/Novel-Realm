package com.novelrealm.mobile.core.ui.activity

import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Indication
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.novelrealm.client.model.PostBookResponse
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.designsystem.theme.post
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.core.ui.avatar.UserAvatar
import com.novelrealm.mobile.core.ui.avatar.displayName
import com.novelrealm.mobile.core.ui.avatar.identity
import com.novelrealm.mobile.core.ui.avatar.profileLink
import com.novelrealm.mobile.core.ui.bookcard.BookCard
import com.novelrealm.mobile.core.ui.bookcard.BookCardContent
import com.novelrealm.mobile.core.ui.bookcard.BookCardSize
import com.novelrealm.mobile.core.ui.date.compactTimeLabel
import com.novelrealm.mobile.core.ui.date.rememberDatePatterns
import com.novelrealm.mobile.core.ui.novel.chapterLine
import com.novelrealm.mobile.core.ui.novel.veiledChapterLine

/**
 * A post of a timeline in X's skeleton: the avatar in its gutter, then one column of the name and the age, the words,
 * the media, the card of its book and the actions. The post itself has no card, no border and no divider: posts part
 * by the air under their actions. A tap opens the post at once, a long press anywhere opens its menu. A post beyond
 * the reader's progress, or marked as a spoiler by its author, keeps its author, its book and its actions, and shows
 * one line in place of the rest; the server is asked only for what it withheld.
 */
@Composable
fun ActivityArticle(post: SocialPostResponse, events: ArticleEvents, revealed: Boolean, modifier: Modifier = Modifier) {
    val press = remember { MutableInteractionSource() }
    val gestures = if (post.deleted) events.copy(menu = null) else events
    val words = Modifier.articleGestures(gestures, press, null)
    val veil = post.postVeil(revealed)

    Column(modifier.fillMaxWidth().articleGestures(gestures, press, LocalIndication.current)
        .padding(start = NrSpace.lg, end = NrSpace.lg, top = NrSpace.md, bottom = NrSpace.xs)) {
        Row(horizontalArrangement = Arrangement.spacedBy(NrSpace.md)) {
            if (!post.deleted) PostAvatar(post, AVATAR, events.author)
            Column(Modifier.weight(1f)) {
                NameLine(post, events.author, words)
                PostModerationLabel(post)
                TimelineBody(post, events, veil, words)

                PostBookCard(post, events.book, Modifier.padding(top = NrSpace.sm))

                Box(Modifier.padding(top = NrSpace.xs)) { PostActionRow(post, veil, events) }
            }
        }
    }
}

@Composable
private fun TimelineBody(post: SocialPostResponse, events: ArticleEvents, veil: NrVeilReason?,
    modifier: Modifier = Modifier) {
    val inset = Modifier.padding(top = NrSpace.hair)

    if (veil != null) {
        PostVeil(veil, events.reveal, inset)
    } else if (!post.deleted) {
        Column(inset.then(modifier)) { PostBody(post, events.attachments) }
    }
}

/**
 * What a post answers to: its author; its book, which opens the novel; its card or its images, which [media] opens in
 * the viewer at the one tapped, never in the reader; the veil; the heart; the post itself; [reply], which opens it
 * ready to answer; [send], which sends it in a message; [share], the system's sheet; and the long press that opens its
 * menu, absent where the post has none. [card] prints the card of a quote as La Forge draws it, so many pixels wide;
 * where it is absent or fails, its box says so.
 */
data class ArticleEvents(
    val author: () -> Unit,
    val book: () -> Unit,
    val media: (Int) -> Unit,
    val reveal: () -> Unit,
    val react: () -> Unit,
    val open: () -> Unit,
    val menu: (() -> Unit)? = null,
    val card: (suspend (Int) -> Bitmap?)? = null,
    val reply: () -> Unit = open,
    val share: (() -> Unit)? = null,
    val send: (() -> Unit)? = null,
) {
    val attachments get() = PostMediaActions(media, menu, card)
}

data class PostMediaActions(val media: (Int) -> Unit, val menu: (() -> Unit)? = null,
    val card: (suspend (Int) -> Bitmap?)? = null)

/**
 * A tap opens the post, a long press its menu. The name line and the words answer too, with the ripple of the whole
 * row through [press]: Android widens a small target such as the pseudo to 48 dp, and without a target of their own
 * the first line of the words opened the profile.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
@ReadOnlyComposable
private fun Modifier.articleGestures(events: ArticleEvents, press: MutableInteractionSource,
    indication: Indication?): Modifier = combinedClickable(
    interactionSource = press,
    indication = indication,
    onClickLabel = stringResource(R.string.ui_post_open_description),
    onLongClickLabel = events.menu?.let { stringResource(R.string.ui_post_actions_description) },
    onLongClick = events.menu,
    onClick = events.open,
)

/** The author's face, which opens their profile. */
@Composable
fun PostAvatar(post: SocialPostResponse, size: Dp, open: () -> Unit, modifier: Modifier = Modifier) {
    val author = post.author.identity

    UserAvatar(author, size, modifier.clip(NrShape.circle).profileLink(author, open))
}

/** « LinaMoreau · 12 min » on one line: the pseudo, which opens the profile, cut before the age is. */
@Composable
private fun NameLine(post: SocialPostResponse, open: () -> Unit, modifier: Modifier = Modifier) {
    if (post.deleted) return PostDeletionLabel(post)

    val colors = materialAppearance().colors
    val author = post.author.identity

    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        NrText(NrTextRole.PostName, author.displayName(),
            Modifier.weight(1f, fill = false).clip(NrShape.small).profileLink(author, open),
            NrTextOptions(color = colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis))
        NrText(NrTextRole.Post, " · " + compactTimeLabel(post.publishedAt, rememberDatePatterns()).resolve(),
            options = NrTextOptions(color = colors.inkMuted, maxLines = 1))
    }
}

/** The book a post shows as a card: none for a quote, whose own card already names its novel and chapter. */
fun SocialPostResponse.bookCard(): PostBookResponse? =
    book.takeUnless { deleted || (kind == SocialPostKind.QUOTE && !attachmentDeleted) }

/**
 * The book of a post as a card under its words and media, as a message shares a novel: the cover, the title, then
 * « Chapitre 12 · L'éveil » for a chapter or the author for the whole novel, with the stars of a review. A veiled post
 * keeps it: the title and the chapter's number spoil nothing. A tap opens the novel, never the chapter. A post without
 * a book to show has no card.
 */
@Composable
fun PostBookCard(post: SocialPostResponse, open: () -> Unit, modifier: Modifier = Modifier) {
    val book = post.bookCard() ?: return
    val line = bookCardLine(book, post.spoilerHidden).resolve()

    BookCard(BookCardContent(book.coverImageUrl, book.title, line, post.content?.rating), modifier.fillMaxWidth(),
        BookCardSize.Inline, open)
}

/**
 * « Chapitre 12 · L'éveil » for a chapter, « Chapitre 12 » while [veiled], else the novel's author, else « Roman ». The
 * number the server gives a chapter its site does not number is never shown.
 */
internal fun bookCardLine(book: PostBookResponse, veiled: Boolean = false): UiText {
    val number = book.chapterNumber?.takeUnless { book.chapterUnnumbered }
    val author = book.author

    return when {
        book.chapterNumber == null && author != null -> UiText.Raw(author)
        book.chapterNumber == null -> UiText.Resource(R.string.common_novel_label)
        veiled -> veiledChapterLine(number)
        else -> chapterLine(book.chapterTitle.orEmpty(), number)
    }
}

/** The avatar of a post in a timeline, on its page and in the composer. */
internal val AVATAR = NrSocialGeometry.avatar
