package com.novelrealm.mobile.core.ui.bookcard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.network.resolveImageUrl

/** The two sizes of a book card: [Message] in a conversation, [Inline] under the words of a post. */
enum class BookCardSize(val cover: Dp, val glyph: Dp, val inset: Dp, val titleLines: Int) {
    Message(NrSize.touch, NrSize.iconAction, NrSpace.md, 2),
    Inline(NrSocialGeometry.smallCover, NrSize.iconInline, NrSpace.sm, 1),
}

/** What a book card shows: the cover, the title, the grey line under it, and the stars of a review. */
data class BookCardContent(val cover: String?, val title: String, val line: String, val rating: Int? = null)

/** The frame of a book card: a rounded surface with a hairline. [onClick], when given, makes the card one target. */
@Composable
fun BookCardFrame(modifier: Modifier = Modifier, inset: Dp = NrSpace.md, onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val target = onClick?.let { Modifier.clickable(onClick = it) } ?: Modifier

    Box(modifier.clip(NrShape.large).then(target).background(colors.surface)
        .border(NrLayout.hairline, colors.outlineVariant, NrShape.large).padding(inset)) { content() }
}

/** A novel or one of its chapters as a card: the cover, the title, then a grey line such as « Roman ». */
@Composable
fun BookCard(content: BookCardContent, modifier: Modifier = Modifier, size: BookCardSize = BookCardSize.Message,
    onClick: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme

    BookCardFrame(modifier, size.inset, onClick) {
        Row(horizontalArrangement = Arrangement.spacedBy(NrSpace.md), verticalAlignment = Alignment.CenterVertically) {
            BookThumb(content.cover, size)
            Column(Modifier.weight(1f)) {
                NrText(NrTextRole.Item, content.title,
                    options = NrTextOptions(color = colors.onSurface, maxLines = size.titleLines,
                        overflow = TextOverflow.Ellipsis))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NrText(NrTextRole.Secondary, content.line, Modifier.weight(1f, fill = false),
                        NrTextOptions(color = colors.onSurfaceVariant, maxLines = 1,
                            overflow = TextOverflow.Ellipsis))
                    content.rating?.let { BookStars(it, Modifier.padding(start = NrSpace.xs)) }
                }
            }
        }
    }
}

@Composable
private fun BookThumb(cover: String?, size: BookCardSize) {
    val colors = MaterialTheme.colorScheme

    Box(Modifier.width(size.cover).aspectRatio(NrLayout.coverRatio).clip(NrShape.small)
        .background(colors.surfaceVariant), contentAlignment = Alignment.Center) {
        NrIcon(NrIconSpec(Icons.AutoMirrored.Outlined.MenuBook, null), Modifier.size(size.glyph),
            tint = colors.onSurfaceVariant)
        cover?.let {
            AsyncImage(resolveImageUrl(it), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        }
    }
}

/** The stars of a review, in the accent of the screen. */
@Composable
fun BookStars(rating: Int, modifier: Modifier = Modifier) {
    val shown = rating.coerceIn(0, STARS)
    val colors = MaterialTheme.colorScheme

    val ratingLabel = pluralStringResource(R.plurals.ui_rating_stars_count, shown, shown, STARS)

    Row(modifier.semantics { contentDescription = ratingLabel }) {
        repeat(STARS) { index ->
            val filled = index < shown
            NrIcon(NrIconSpec(if (filled) Icons.Filled.Star else Icons.Outlined.StarOutline, null),
                Modifier.size(NrSize.iconMeta), tint = if (filled) colors.primary else colors.outlineVariant)
        }
    }
}

private const val STARS = 5
