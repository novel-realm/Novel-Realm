package com.novelrealm.mobile.feature.socialfeed.composertools

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.AsyncImage
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.composer.DraftReview
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.network.resolveImageUrl
import com.novelrealm.mobile.core.ui.bookcard.BookCardFrame
import com.novelrealm.mobile.core.ui.bookcard.BookCardSize
import com.novelrealm.mobile.core.ui.bookcard.BookStars

/** The novel a post names, as its card shows it: the title, the cover, and « Ch. 9 · Le phare » or « Roman entier ». */
data class BookCardLine(val title: String, val cover: String?, val line: UiText)

/** What the card does: a tap on it changes the chapter, its cross removes the novel. */
data class BookCardEvents(val changeChapter: () -> Unit, val remove: () -> Unit)

/** Who will see the post, said quietly under it; in the accent when the member [declared] it a spoiler. */
data class AudienceLine(val text: UiText, val declared: Boolean = false)

/**
 * The novel under the words of the post, in the frame of the book cards of posts and messages: the cover, the title,
 * the chapter with a chevron that says a tap changes it, and a cross.
 */
@Composable
fun ComposerBookCard(card: BookCardLine, events: BookCardEvents, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme

    BookCardFrame(modifier.fillMaxWidth(), BookCardSize.Inline.inset, events.changeChapter) {
        CardRow(card.title, card.cover, CardRemoval(R.string.feed_remove_novel_description, events.remove)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NrText(NrTextRole.Secondary, card.line.resolve(), Modifier.weight(1f, fill = false),
                    NrTextOptions(color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis))
                NrIcon(NrIconSpec(Icons.Outlined.ExpandMore, null), Modifier.size(NrSize.iconMeta),
                    tint = colors.onSurfaceVariant)
            }
        }
    }
}

/** The review a post shares, in the same frame: its novel, its stars, a cross, then how its words begin. */
@Composable
fun ComposerReviewCard(review: DraftReview, remove: () -> Unit, modifier: Modifier = Modifier) {
    val title = review.title ?: stringResource(R.string.common_novel_label)

    BookCardFrame(modifier.fillMaxWidth(), BookCardSize.Inline.inset) {
        Column(verticalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
            CardRow(title, review.cover, CardRemoval(R.string.feed_remove_review_description, remove)) {
                BookStars(review.rating)
            }

            review.body?.takeIf(String::isNotBlank)?.let {
                NrText(NrTextRole.Secondary, it, options = NrTextOptions(maxLines = REVIEW_LINES,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, overflow = TextOverflow.Ellipsis))
            }
        }
    }
}

private data class CardRemoval(@StringRes val label: Int, val remove: () -> Unit)

/** The cover of a novel, its title over [line], and the cross that takes the card off the post. */
@Composable
private fun CardRow(title: String, cover: String?, removal: CardRemoval, line: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(NrSpace.md), verticalAlignment = Alignment.CenterVertically) {
        BookThumb(cover)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(NrSpace.hair)) {
            NrText(NrTextRole.Item, title, options = NrTextOptions(color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1, overflow = TextOverflow.Ellipsis))
            line()
        }

        NrIconButton(NrIconButtonSpec(stringResource(removal.label), Icons.Outlined.Close), removal.remove)
    }
}

private const val REVIEW_LINES = 4

/** A cover the size of a book in a list row, the book glyph while it loads or when the novel has none. */
@Composable
internal fun BookThumb(cover: String?, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme

    Box(modifier.width(BookCardSize.Inline.cover).aspectRatio(NrLayout.coverRatio).clip(NrShape.small)
        .background(colors.surfaceVariant), contentAlignment = Alignment.Center) {
        NrIcon(NrIconSpec(Icons.AutoMirrored.Outlined.MenuBook, null), Modifier.size(NrSize.iconInline),
            tint = colors.onSurfaceVariant)
        cover?.let {
            AsyncImage(resolveImageUrl(it), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        }
    }
}

/** The line under the post: the crossed eye and the accent while declared a spoiler, the muted words otherwise. */
@Composable
fun ComposerAudience(line: AudienceLine, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val tint = if (line.declared) colors.primary else colors.onSurfaceVariant

    Row(modifier, Arrangement.spacedBy(NrSpace.xs), Alignment.CenterVertically) {
        NrIcon(NrIconSpec(Icons.Outlined.VisibilityOff, null), Modifier.size(NrSize.iconMeta), tint = tint)
        NrText(NrTextRole.Detail, line.text.resolve(), options = NrTextOptions(color = tint))
    }
}
