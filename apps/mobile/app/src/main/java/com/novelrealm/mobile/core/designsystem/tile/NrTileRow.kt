package com.novelrealm.mobile.core.designsystem.tile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.core.designsystem.reveal.rememberChosenInView
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace

/**
 * How a row lays its tiles: [gap] apart from the start, or in the middle of the room when [centred], with their names
 * on one line whatever the height of each picture.
 */
@Immutable
data class NrTileRowLayout(val gap: Dp = NrSpace.md, val padding: PaddingValues = PaddingValues(NrSpace.lg, NrSpace.xs),
    val centred: Boolean = false) {
    companion object {
        /** The styles of a card, side by side. */
        val Styles = NrTileRowLayout(10.dp)

        /** The shapes of a card, each at its own height. */
        val Shapes = NrTileRowLayout(22.dp, PaddingValues(NrSpace.xxl, 22.dp, NrSpace.xxl, NrSpace.xs), centred = true)
    }
}

/**
 * The choices of a row: [items], the [key] of each, a name or a number, how they are laid, and the place of the
 * [chosen] one, which the row brings into view, null while it is not known.
 */
@Immutable
data class NrTileRowSpec<T>(val items: List<T>, val key: (T) -> Any, val layout: NrTileRowLayout = NrTileRowLayout(),
    val chosen: Int? = 0)

/**
 * A row of choices that scrolls under the thumb and composes only what shows. Each [item] puts the modifier it is given
 * on what it draws, which tells a screen reader its place among the others.
 */
@Composable
fun <T> NrTileRow(spec: NrTileRowSpec<T>, modifier: Modifier = Modifier,
    item: @Composable (T, Modifier) -> Unit) {
    val layout = spec.layout
    val count = spec.items.size

    LazyRow(modifier.fillMaxWidth().semantics { collectionInfo = CollectionInfo(1, count) },
        rememberChosenInView(spec.chosen), layout.padding,
        horizontalArrangement = Arrangement.spacedBy(layout.gap,
            if (layout.centred) Alignment.CenterHorizontally else Alignment.Start),
        verticalAlignment = if (layout.centred) Alignment.Bottom else Alignment.Top) {
        itemsIndexed(spec.items, { _, entry -> spec.key(entry) }) { index, entry ->
            item(entry, Modifier.semantics { collectionItemInfo = CollectionItemInfo(0, 1, index, 1) })
        }
    }
}
