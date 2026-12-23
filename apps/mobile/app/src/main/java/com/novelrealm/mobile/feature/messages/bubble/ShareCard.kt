package com.novelrealm.mobile.feature.messages.bubble

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.AsyncImage
import com.novelrealm.client.model.MessagePostResponse
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.veil.NrSpoilerLine
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.core.network.resolveImageUrl
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.avatar.UserAvatar
import com.novelrealm.mobile.core.ui.avatar.displayName
import com.novelrealm.mobile.feature.messages.preview.avatar
import com.novelrealm.mobile.core.ui.bookcard.BookCard
import com.novelrealm.mobile.core.ui.bookcard.BookCardContent
import com.novelrealm.mobile.core.ui.bookcard.BookCardFrame

/** A shared novel or chapter: its cover, its title, and « Roman » or « Chapitre 12 ». No bubble, on both sides. */
@Composable
internal fun ShareCard(share: MessageShareResponse, modifier: Modifier = Modifier) {
    val line = if (share.chapterNumber != null) stringResource(R.string.messages_share_chapter_number_label,
        share.chapterNumber) else stringResource(R.string.messages_share_novel_label)

    BookCard(BookCardContent(share.coverUrl, share.novelTitle, line), modifier.width(ShareWidth))
}

/**
 * A veiled share: the title, then the one line of the veil, « Au-delà de votre lecture · Afficher » or
 * « Spoiler · Afficher ».
 */
@Composable
internal fun HiddenShareCard(share: MessageShareResponse, reason: NrVeilReason, onReveal: () -> Unit,
    modifier: Modifier = Modifier) {
    BookCardFrame(modifier.width(ShareWidth)) {
        Column {
            NrText(NrTextRole.Item, share.novelTitle,
                options = NrTextOptions(maxLines = 2, overflow = TextOverflow.Ellipsis))
            NrSpoilerLine(reason, onReveal)
        }
    }
}

/**
 * A shared post in the frame of a book card: its author's face and pseudo, three lines of its words beside its image,
 * then its book. Under a [veil], the words give way to the kit's line, « Au-delà de votre lecture · Afficher » or
 * « Spoiler · Afficher », which [onReveal] answers; once the post is gone or out of reach, the card only says so.
 */
@Composable
internal fun PostShareCard(post: MessagePostResponse, modifier: Modifier = Modifier, veil: NrVeilReason? = null,
    onReveal: () -> Unit = {}) {
    val colors = MaterialTheme.colorScheme
    val author = post.author

    BookCardFrame(modifier) {
        if (!post.available || author == null) {
            NrText(NrTextRole.Secondary, stringResource(R.string.messages_share_post_unavailable_message),
                options = NrTextOptions(color = colors.onSurfaceVariant, fontStyle = FontStyle.Italic))

            return@BookCardFrame
        }

        Column(verticalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
            PostAuthor(author.avatar())

            if (veil != null) NrSpoilerLine(veil, onReveal) else PostWords(post)

            post.bookTitle?.let { PostBook(it) }
        }
    }
}

@Composable
private fun PostAuthor(author: AvatarIdentity) {
    Row(horizontalArrangement = Arrangement.spacedBy(NrSpace.sm), verticalAlignment = Alignment.CenterVertically) {
        UserAvatar(author, NrSize.iconInline)
        NrText(NrTextRole.Item, author.displayName(),
            options = NrTextOptions(color = MaterialTheme.colorScheme.onSurface, maxLines = 1,
                overflow = TextOverflow.Ellipsis))
    }
}

/** What a shared post says, a quote between the marks of the language, not the guillemets the server puts around it. */
internal fun MessagePostResponse.words(): UiText? = excerpt?.let { words ->
    if (quoted) UiText.Resource(R.string.messages_send_quote_preview,
        listOf(words.removePrefix("« ").removeSuffix(" »"))) else UiText.Raw(words)
}

@Composable
private fun PostWords(post: MessagePostResponse) {
    val excerpt = post.words()?.resolve()
    val thumbnail = post.thumbnailUrl

    if (excerpt == null && thumbnail == null) return

    Row(horizontalArrangement = Arrangement.spacedBy(NrSpace.md)) {
        excerpt?.let {
            NrText(NrTextRole.Secondary, it, Modifier.weight(1f),
                NrTextOptions(color = MaterialTheme.colorScheme.onSurface, maxLines = EXCERPT_LINES,
                    overflow = TextOverflow.Ellipsis))
        }

        thumbnail?.let {
            AsyncImage(resolveImageUrl(it), null, Modifier.size(Thumbnail).clip(NrShape.small)
                .background(MaterialTheme.colorScheme.surfaceVariant), contentScale = ContentScale.Crop)
        }
    }
}

@Composable
private fun PostBook(title: String) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Row(horizontalArrangement = Arrangement.spacedBy(NrSpace.xs), verticalAlignment = Alignment.CenterVertically) {
        NrIcon(NrIconSpec(Icons.AutoMirrored.Outlined.MenuBook, null), Modifier.size(NrSize.iconMeta), tint = muted)
        NrText(NrTextRole.Detail, title,
            options = NrTextOptions(color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis))
    }
}

internal val ShareWidth = NrSize.gridMin * 2
private val Thumbnail = NrSize.row
private const val EXCERPT_LINES = 3
