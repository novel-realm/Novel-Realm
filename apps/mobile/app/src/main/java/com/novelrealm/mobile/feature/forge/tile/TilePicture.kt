package com.novelrealm.mobile.feature.forge.tile

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp

/** The picture of a tile [width] wide, the one before it staying until it is drawn. */
@Composable
internal fun TilePicture(card: TileCard, width: Dp, tiles: CardTiles, modifier: Modifier = Modifier) {
    val request = TileRequest(card, with(LocalDensity.current) { width.roundToPx() })
    val image by produceState(tiles.ready(request), request, tiles) { value = tiles.tile(request) ?: value }

    image?.let { Image(it, null, modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
}
