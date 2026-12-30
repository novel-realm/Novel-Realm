package com.novelrealm.mobile.feature.forge.ground

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.carddraw.picture.art.Painting
import com.novelrealm.mobile.core.carddraw.press.CardMode
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardPicture
import com.novelrealm.mobile.core.data.card.recipe.PictureSource
import com.novelrealm.mobile.core.designsystem.color.NrPigment
import com.novelrealm.mobile.core.designsystem.tile.NrTile
import com.novelrealm.mobile.core.designsystem.tile.NrTileEvents
import com.novelrealm.mobile.core.designsystem.tile.NrTileIcon
import com.novelrealm.mobile.core.designsystem.tile.NrTileMark
import com.novelrealm.mobile.core.designsystem.tile.NrTileRow
import com.novelrealm.mobile.core.designsystem.tile.NrTileRowSpec
import com.novelrealm.mobile.core.designsystem.tile.NrTileSize
import com.novelrealm.mobile.core.designsystem.tile.NrTileSpec
import com.novelrealm.mobile.feature.forge.edit.SceneEdit
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import com.novelrealm.mobile.feature.forge.tile.TileCard
import com.novelrealm.mobile.feature.forge.tile.TilePicture
import com.novelrealm.mobile.feature.forge.tile.sample
import com.novelrealm.mobile.feature.forge.view.ForgeLayer

/** Where the picture comes from; null is no picture. */
private typealias Origin = PictureSource?

private val PHOTOS = PickVisualMediaRequest(PickVisualMedia.ImageOnly)

/** Which picture the card stands on: the cover, a photo of the member, a painting, or none. */
@Composable
internal fun PicturePage(state: ForgeUiState, onAction: (ForgeAction) -> Unit, modifier: Modifier = Modifier) {
    val photo = state.work?.draft?.photo
    val photos = rememberLauncherForActivityResult(PickVisualMedia()) { onAction(ForgeAction.Photo(it)) }
    val origins = listOf<Origin>(PictureSource.COVER, PictureSource.PHOTO, PictureSource.PAINTING, null)
        .filter { state.limits.covered || it != PictureSource.COVER }

    val row = NrTileRowSpec(origins, { it?.name ?: "none" }, chosen = origins.indexOf(state.origin))

    NrTileRow(row, modifier) { origin, place ->
        val empty = origin == PictureSource.PHOTO && photo == null
        val again = origin == state.origin && (origin == PictureSource.PHOTO || origin == PictureSource.PAINTING)
        val spec = NrTileSpec(origin.label(), NrTileSize.picture, origin == state.origin,
            icon = NrTileIcon(Icons.Filled.AddPhotoAlternate, highlighted = true).takeIf { empty },
            mark = NrTileMark.Edit.takeIf { again })

        NrTile(spec, NrTileEvents({ state.choosing(origin)?.let(onAction) ?: photos.launch(PHOTOS) }), place) {
            when {
                empty -> Unit
                origin == null -> Plain(state)
                else -> Sample(origin, spec.size.width, state)
            }
        }
    }
}

/** Where the picture of the card comes from. */
private val ForgeUiState.origin: Origin
    get() = picture?.source?.takeIf { recipe?.look?.ground?.pictured == true }

/** What a touch on [origin] asks for; null opens the photos of the phone. */
private fun ForgeUiState.choosing(origin: Origin): ForgeAction? = when (origin) {
    null -> ForgeAction.Edit(SceneEdit.Ground(CardGround.PLAIN))
    PictureSource.COVER -> ForgeAction.Edit(SceneEdit.Picture(CardPicture()))
    PictureSource.PAINTING -> ForgeAction.Show(view.copy(layer = ForgeLayer.Paintings))
    PictureSource.PHOTO -> ForgeAction.Edit(SceneEdit.Picture(CardPicture(PictureSource.PHOTO)))
        .takeIf { work?.draft?.photo != null && this.origin != PictureSource.PHOTO }
}

/** The picture from [origin] alone; the paintings show the one on the card, or one of them. */
@Composable
private fun Sample(origin: PictureSource, width: Dp, state: ForgeUiState) {
    val draft = state.work?.draft ?: return
    val painting = state.picture?.painting ?: Painting.ISLAND_OF_THE_DEAD.id
    val picture = CardPicture(origin, painting.takeIf { origin == PictureSource.PAINTING })

    TilePicture(TileCard(draft.sample(picture), CardMode.GROUND), width, state.tiles)
}

/** The colour the card stands on without a picture. */
@Composable
private fun Plain(state: ForgeUiState) {
    val card = state.stage.card ?: return
    val color = if (card.recipe.look.ground.pictured) card.pictures.palette.mid else card.sheet.colors.ground

    Box(Modifier.fillMaxSize().background(NrPigment.argb(color)))
}

@Composable
@ReadOnlyComposable
private fun Origin.label(): String = stringResource(
    when (this) {
        PictureSource.COVER -> R.string.forge_picture_cover_label
        PictureSource.PHOTO -> R.string.forge_picture_photo_label
        PictureSource.PAINTING -> R.string.forge_picture_paintings_label
        null -> R.string.forge_picture_none_label
    },
)
