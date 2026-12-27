package com.novelrealm.mobile.core.ui.attachment.line

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrMediaButton
import com.novelrealm.mobile.core.designsystem.button.NrMediaPlacement
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeletonBlock
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace

data class PhotoAttachment(val path: String, val alt: String = "")

private val tileRadius = 10.dp

/** A null entry holds a thumbnail's place while the gallery selection is being encoded. */
@Composable
fun AttachmentLine(images: List<PhotoAttachment?>, onRemove: ((Int) -> Unit)?, modifier: Modifier = Modifier,
    add: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(tileRadius)
    val tile = Modifier.size(68.dp).clip(shape)

    LazyRow(modifier, horizontalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
        itemsIndexed(images) { index, image ->
            if (image == null) NrSkeletonBlock(tile)
            else Box(tile) { AttachedPhoto(image, index, onRemove, NrMediaPlacement.Thumbnail) }
        }

        if (add != null) item {
            val label = stringResource(R.string.feed_tool_photo_label)

            Box(tile.addOutline(MaterialTheme.colorScheme.outline)
                .clickable(role = Role.Button, onClick = add), Alignment.Center) {
                NrIcon(NrIconSpec(Icons.Outlined.Add, label))
            }
        }
    }
}

private fun Modifier.addOutline(color: Color) = drawWithCache {
    val width = NrLayout.hairline.toPx()
    val dash = 3.dp.toPx()
    val radius = CornerRadius(tileRadius.toPx() - width / 2)
    val stroke = Stroke(width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash)))

    onDrawBehind {
        inset(width / 2) { drawRoundRect(color, cornerRadius = radius, style = stroke) }
    }
}

@Composable
internal fun BoxScope.AttachedPhoto(image: PhotoAttachment, index: Int, onRemove: ((Int) -> Unit)?,
    placement: NrMediaPlacement = NrMediaPlacement.Grid) {
    AsyncImage(image.path, image.alt.ifBlank { null }, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)

    if (onRemove != null) {
        RemoveBadge(stringResource(R.string.feed_remove_image_description, index + 1), { onRemove(index) }, placement)
    }
}

@Composable
internal fun BoxScope.RemoveBadge(label: String, onClick: () -> Unit,
    placement: NrMediaPlacement = NrMediaPlacement.Card) {
    val icon = NrIconSpec(Icons.Outlined.Close, label, placement.glyph)

    NrMediaButton(icon, onClick, placement, Modifier.align(Alignment.TopEnd))
}
