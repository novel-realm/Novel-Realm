package com.novelrealm.mobile.core.designsystem.tile

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp

/** The sizes of the pictures of an editor's tiles, by what they show. */
object NrTileSize {
    val style = DpSize(112.dp, 140.dp)
    val styleAction = DpSize(72.dp, 140.dp)
    val styleInMenu = DpSize(150.dp, 187.5.dp)
    val styleInDialog = DpSize(96.dp, 120.dp)
    val styleInList = DpSize(116.dp, 145.dp)
    val picture = DpSize(86.dp, 108.dp)
    val choice = DpSize(80.dp, 100.dp)
    val matter = DpSize(84.dp, 105.dp)
    val pen = DpSize(92.dp, 62.dp)
    val signature = DpSize(72.dp, 90.dp)
    val action = DpSize(108.dp, 118.dp)
    val portrait = DpSize(108.dp, 135.dp)
    val square = DpSize(126.dp, 126.dp)
    val story = DpSize(88.dp, 156.dp)
}

/** A sign over the picture of a tile: another touch changes it, it opens every new card, or a touch adds it. */
enum class NrTileMark { Edit, First, Add }

/** The icon of a tile without a picture; a [highlighted] one invites in the accent colour. */
@Immutable
data class NrTileIcon(val image: ImageVector, val highlighted: Boolean = false)

/**
 * A tile: its name, the size of its picture, and whether it is [chosen], null for a tile that acts instead of being
 * chosen. A tile not [enabled] is faint and takes no touch. [state] is what a screen reader adds to the name.
 */
@Immutable
data class NrTileSpec(
    val label: String,
    val size: DpSize,
    val chosen: Boolean? = null,
    val icon: NrTileIcon? = null,
    val mark: NrTileMark? = null,
    val enabled: Boolean = true,
    val state: String? = null,
)

/** What a tile does: a touch, and a long press, which a screen reader names [longClickLabel]. */
@Immutable
data class NrTileEvents(val onClick: () -> Unit, val onLongClick: (() -> Unit)? = null,
    val longClickLabel: String? = null)
