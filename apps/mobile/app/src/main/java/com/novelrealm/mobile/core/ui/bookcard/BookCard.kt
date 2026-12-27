package com.novelrealm.mobile.core.ui.bookcard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.ui.novel.coverData

/** The frame of a book card: a rounded surface with a hairline. [onClick], when given, makes the card one target. */
@Composable
fun BookCardFrame(modifier: Modifier = Modifier, inset: Dp = NrSpace.md, onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val target = onClick?.let { Modifier.clickable(onClick = it) } ?: Modifier

    Box(modifier.clip(NrShape.large).then(target).background(colors.surface)
        .border(NrLayout.hairline, colors.outlineVariant, NrShape.large).padding(inset)) { content() }
}

@Composable
internal fun BookThumb(cover: String?, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme

    Box(modifier.width(NrSocialGeometry.smallCover).aspectRatio(NrLayout.coverRatio).clip(NrShape.small)
        .background(colors.surfaceVariant), contentAlignment = Alignment.Center) {
        NrIcon(NrIconSpec(Icons.AutoMirrored.Outlined.MenuBook, null), Modifier.size(NrSize.iconInline),
            tint = colors.onSurfaceVariant)
        cover?.let {
            AsyncImage(coverData(it), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        }
    }
}

enum class BookStarSize(val side: Dp) {
    Inline(NrSize.iconMeta), Attachment(NrSize.iconCompact), Heading(26.dp)
}

@Composable
fun BookStars(rating: Int, modifier: Modifier = Modifier, size: BookStarSize = BookStarSize.Inline) {
    val shown = rating.coerceIn(0, STARS)
    val colors = MaterialTheme.colorScheme

    val ratingLabel = pluralStringResource(R.plurals.ui_rating_stars_count, shown, shown, STARS)

    val gap = if (size == BookStarSize.Inline) NrSpace.none else NrSpace.hair
    val empty = if (size == BookStarSize.Inline) colors.outlineVariant else colors.outline

    Row(modifier.offset(x = -gap).semantics { contentDescription = ratingLabel },
        horizontalArrangement = Arrangement.spacedBy(gap)) {
        repeat(STARS) { index ->
            val filled = index < shown
            NrIcon(NrIconSpec(if (filled) Icons.Filled.Star else Icons.Outlined.StarOutline, null),
                Modifier.size(size.side), tint = if (filled) colors.primary else empty)
        }
    }
}

private const val STARS = 5
