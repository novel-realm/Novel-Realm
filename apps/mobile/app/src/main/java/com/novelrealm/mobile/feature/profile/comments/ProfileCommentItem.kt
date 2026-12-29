package com.novelrealm.mobile.feature.profile.comments

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import com.novelrealm.client.model.MemberCommentResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrDivider
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.veil.NrSpoilerLine
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.core.designsystem.veil.NrVeilUiState
import com.novelrealm.mobile.core.ui.bookcard.displayChapterNumber
import com.novelrealm.mobile.core.designsystem.count.compactCount
import com.novelrealm.mobile.core.ui.date.relativeTimeLabel
import com.novelrealm.mobile.core.ui.gif.CommentGif
import com.novelrealm.mobile.core.ui.gif.attachedGif
import com.novelrealm.mobile.core.ui.mention.MentionGestures
import com.novelrealm.mobile.core.ui.mention.MentionStyle
import com.novelrealm.mobile.core.ui.mention.MentionText
import com.novelrealm.mobile.core.ui.mention.MentionedText
import com.novelrealm.mobile.core.ui.novel.CoverFrame
import com.novelrealm.mobile.core.ui.novel.NovelCover
import com.novelrealm.mobile.core.ui.novel.chapterLine
import com.novelrealm.mobile.core.ui.novel.veiledChapterLine
import com.novelrealm.mobile.feature.profile.paging.ProfileRevealError
import com.novelrealm.mobile.feature.profile.paging.rememberProfileReveal

private val ContextCoverWidth = NrSocialGeometry.inlineCover
private val PassageBarWidth = NrSocialGeometry.quoteRule
private const val SEPARATOR_ALPHA = 0.5f
private const val PASSAGE_LINES = 3

/** The column the text of a comment starts at: right of the cover of its context row. */
private val TextInset = NrSpace.lg + ContextCoverWidth + NrSpace.md

/** What a comment of the list does: open it in its chapter, open the novel or a member it mentions, reveal it. */
internal data class CommentEvents(
    val onOpen: () -> Unit,
    val onNovel: () -> Unit,
    val onMember: (Long) -> Unit,
    val onReveal: () -> Unit,
)

/** A comment of a profile: the chapter it was written in, the passage it answers, its text and how it was received. */
@Composable
internal fun ProfileCommentItem(row: CommentRow, mine: Boolean, events: CommentEvents,
    modifier: Modifier = Modifier) {
    val comment = row.comment
    var unveiled by rememberProfileReveal(comment.rowId, comment.spoiler, comment.words)
    val veil = NrVeilUiState(comment.spoilerHidden, comment.spoiler, mine, unveiled || row.opened).reason

    Column(modifier.fillMaxWidth()) {
        CommentSeparator(row)

        if (row.context) CommentContext(comment, veil != null, events.onNovel)

        CommentText(row, veil, events) {
            unveiled = true

            if (veil == NrVeilReason.Beyond) events.onReveal()
        }
    }
}

/** The text column of a comment: its time under the same chapter, then its veil or its passage, text and counters. */
@Composable
private fun CommentText(row: CommentRow, veil: NrVeilReason?, events: CommentEvents, onUnveil: () -> Unit) {
    val comment = row.comment
    val top = if (row.context) NrSpace.sm else NrSpace.none

    Column(Modifier.padding(start = TextInset, end = NrSpace.lg, top = top, bottom = NrSpace.md),
        verticalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
        // Under the same chapter, a comment has no header of its own: its time tells it from the one above.
        if (!row.context) Muted { NrText(NrTextRole.Meta, relativeTimeLabel(comment.createdAt).resolve()) }

        if (veil != null) {
            NrSpoilerLine(veil, onUnveil)
            ProfileRevealError(row.revealError)
        } else {
            CommentQuote(comment)
            MemberCommentBody(comment, events.onMember)
            CommentFooter(comment)
        }
    }
}

/**
 * A hairline above each comment: under the text column between two comments of a chapter, across the list before the
 * next chapter. The first row of the list has none.
 */
@Composable
private fun CommentSeparator(row: CommentRow) {
    val start = if (row.context) NrSpace.lg else TextInset

    if (row.first) {
        Spacer(Modifier.height(NrSpace.md))
    } else {
        NrDivider(Modifier.padding(start = start, end = NrSpace.lg, bottom = NrSpace.md).alpha(SEPARATOR_ALPHA))
    }
}

/** The cover, the novel and the chapter of a comment, and when it was written. */
@Composable
private fun CommentContext(comment: MemberCommentResponse, veiled: Boolean, onNovel: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = NrSpace.lg), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NrSpace.md)) {
        NovelCover(comment.novelCoverUrl, comment.novelTitle,
            Modifier.width(ContextCoverWidth).clickable(onClick = onNovel),
            CoverFrame(shape = NrShape.tiny, fallbackTitle = comment.novelTitle))
        Column(Modifier.weight(1f)) {
            NrText(NrTextRole.Item, comment.novelTitle,
                options = NrTextOptions(maxLines = 1, overflow = TextOverflow.Ellipsis))
            Muted { NrText(NrTextRole.Meta, comment.chapterLine(veiled).resolve(),
                options = NrTextOptions(maxLines = 1, overflow = TextOverflow.Ellipsis)) }
        }

        Muted { NrText(NrTextRole.Meta, relativeTimeLabel(comment.createdAt).resolve()) }
    }
}

/** The chapter of a comment, whose title stays behind the veil with its words. */
internal fun MemberCommentResponse.chapterLine(veiled: Boolean): UiText {
    val number = displayChapterNumber(chapterRef, chapterNumber)

    return if (veiled) veiledChapterLine(number, short = true)
        else chapterLine(chapterTitle, number, short = true)
}

/** The passage a passage comment answers, or the comment it replies to. */
@Composable
private fun CommentQuote(comment: MemberCommentResponse) {
    val excerpt = comment.passageExcerpt

    when {
        excerpt != null -> {
            val bar = MaterialTheme.colorScheme.primary

            Muted { NrText(NrTextRole.Secondary, excerpt, Modifier.passageBar(bar),
                NrTextOptions(fontStyle = FontStyle.Italic, maxLines = PASSAGE_LINES,
                    overflow = TextOverflow.Ellipsis)) }
        }
        comment.reply -> Muted {
            Row(horizontalArrangement = Arrangement.spacedBy(NrSpace.xs),
                verticalAlignment = Alignment.CenterVertically) {
                NrIcon(NrIconSpec(Icons.AutoMirrored.Outlined.Reply, null), Modifier.size(NrSize.iconMeta))
                NrText(NrTextRole.Meta, stringResource(R.string.profile_comment_replying_to_label))
            }
        }
    }
}

/**
 * The bar beside a quoted passage, drawn behind the text rather than as a box of its height: a row of intrinsic
 * height measured each excerpt twice.
 */
private fun Modifier.passageBar(color: Color): Modifier = drawBehind {
    val width = PassageBarWidth.toPx()
    val start = if (layoutDirection == LayoutDirection.Ltr) 0f else size.width - width

    drawRoundRect(color, Offset(start, 0f), Size(width, size.height), CornerRadius(width / 2))
}.padding(start = PassageBarWidth + NrSpace.sm)

/**
 * The text of a comment with its mentions and its GIF. It stays behind this one call so that the comment component of
 * the discussions can take its place.
 */
@Composable
internal fun MemberCommentBody(comment: MemberCommentResponse, onMember: (Long) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
        comment.body?.takeIf { it.isNotBlank() }?.let { body ->
            MentionText(MentionedText(body, comment.mentions), MentionStyle(MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onBackground)), gestures = MentionGestures(onMember))
        }

        comment.attachedGif()?.let { CommentGif(it) }
    }
}

/** The likes and the replies a comment received; nothing when it received none. */
@Composable
private fun CommentFooter(comment: MemberCommentResponse) {
    if (comment.likes == 0L && comment.replyCount == 0L) return

    Muted {
        Row(Modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NrSpace.md)) {
            if (comment.likes > 0) Counter(Icons.Outlined.FavoriteBorder, comment.likes, R.plurals.profile_like_count)

            if (comment.replyCount > 0) Counter(Icons.Outlined.ChatBubbleOutline, comment.replyCount,
                R.plurals.profile_reply_count)
        }
    }
}

@Composable
private fun Counter(icon: androidx.compose.ui.graphics.vector.ImageVector, count: Long,
    @androidx.annotation.PluralsRes label: Int) {
    val description = pluralStringResource(label, count.toInt(), count.toInt())
    Row(Modifier.semantics(mergeDescendants = true) { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(NrSpace.xs)) {
        NrIcon(NrIconSpec(icon, description), Modifier.size(NrSize.iconMeta))
        NrText(NrTextRole.Meta, compactCount(count))
    }
}

@Composable
private fun Muted(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant, content = content)
