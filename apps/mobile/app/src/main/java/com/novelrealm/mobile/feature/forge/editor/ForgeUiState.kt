package com.novelrealm.mobile.feature.forge.editor

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import com.novelrealm.mobile.core.carddraw.picture.art.Painting
import com.novelrealm.mobile.core.data.card.dressing.CardLimits
import com.novelrealm.mobile.core.data.card.dressing.CardOffer
import com.novelrealm.mobile.core.data.card.dressing.shown
import com.novelrealm.mobile.core.data.card.prints.styles.SavedStyle
import com.novelrealm.mobile.core.data.card.prints.styles.matchingStyle
import com.novelrealm.mobile.core.data.card.recipe.CardColor
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardPicture
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.core.data.card.recipe.PictureSource
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.feature.forge.edit.CardBase
import com.novelrealm.mobile.feature.forge.edit.CardEdit
import com.novelrealm.mobile.feature.forge.edit.CardWork
import com.novelrealm.mobile.feature.forge.edit.LookEdit
import com.novelrealm.mobile.feature.forge.edit.SceneEdit
import com.novelrealm.mobile.feature.forge.edit.edited
import com.novelrealm.mobile.feature.forge.press.PressedCard
import com.novelrealm.mobile.feature.forge.tile.CardTiles
import com.novelrealm.mobile.feature.forge.view.ForgeView
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged

/** What the member keeps from one card to the next. [marked] is true once they marked a word, on any card. */
@Immutable
internal data class ForgeShelf(
    val styles: List<SavedStyle> = emptyList(),
    val recent: List<CardColor> = emptyList(),
    val marked: Boolean = true,
) {
    fun look(style: String): CardLook =
        styles.find { it.id == style }?.look ?: CardStyle.of(style)?.look ?: CardLook()
}

internal enum class ForgeTask { SAVE, SHARE, DOWNLOAD }

/** A null [shared] closes the editor without handing the current print to the share sheet. */
@Immutable
internal data class ForgeExit(val shared: CardSource? = null)

/**
 * A card on the stage. The picture kept of a saved card, its [print], stands there until the card itself is drawn.
 * [failed] says that its picture could not be read.
 */
@Immutable
internal data class ForgeStage(val card: PressedCard? = null, val print: ImageBitmap? = null,
    val failed: Boolean = false) {
    val image: ImageBitmap? get() = card?.image ?: print

    fun awaiting(print: ImageBitmap): ForgeStage = if (card == null && !failed) copy(print = print) else this

    /** With the [card] just drawn, null when it could not be: the one before stays, but no print passes for it. */
    fun drawn(card: PressedCard?): ForgeStage = card?.let(::ForgeStage) ?: copy(print = null, failed = true)
}

/**
 * [work] and [shelf] come together, [work] being null until then, and [kept] is null until the card is saved. Only the
 * card and the sliders read [live] during a gesture.
 */
@Immutable
internal data class ForgeUiState(
    val passage: CardPassage,
    val tiles: CardTiles,
    val view: ForgeView = ForgeView(),
    val work: CardWork? = null,
    val preview: CardEdit? = null,
    val kept: CardDraft? = null,
    val justKept: String? = null,
    val shelf: ForgeShelf = ForgeShelf(),
    val limits: CardLimits = CardLimits(passage.cover != null),
    val stage: ForgeStage = ForgeStage(),
    val task: ForgeTask? = null,
    val exit: ForgeExit? = null,
    val notices: List<NrNotice> = emptyList(),
    val live: (() -> ForgeUiState)? = null,
) {
    /** The card the member sees, the edit under their finger included. */
    val draft: CardDraft? = work?.draft?.let { draft -> preview?.let { draft.edited(it) } ?: draft }

    val recipe: CardRecipe? get() = draft?.recipe

    val sentence: String get() = recipe?.words?.shown(passage.original) ?: passage.original

    /** Where the picture comes from: a novel without a cover has a painting in its place. */
    val picture: CardPicture? get() = recipe?.picture?.let { picture ->
        if (limits.covered || picture.source != PictureSource.COVER) return@let picture

        picture.copy(source = PictureSource.PAINTING, painting = Painting.resolve(null, passage.novelId).id)
    }

    val offer: CardOffer? = recipe?.let { CardOffer(it.look, sentence, limits) }

    val fresh: Boolean get() = work != null && work.draft.differsFrom(kept)

    fun opened(draft: CardDraft, saved: CardDraft?, shelf: ForgeShelf): ForgeUiState {
        val previous = saved?.takeIf { draft.differsFrom(it) }

        return copy(work = CardWork(draft, past = listOfNotNull(previous)), kept = saved, shelf = shelf)
    }

    /** An equivalent look disables keeping a second copy, regardless of the selected tile. */
    val matchingStyle: SavedStyle? by lazy {
        work?.draft?.recipe?.matchingStyle(shelf.styles)
    }

    /** A style chosen in the send menu belongs only to this print. */
    fun forPrint(style: SceneEdit.Dress?): CardDraft? = work?.draft?.let { current ->
        (if (style == null) current else current.edited(style)).sent()
    }

    fun CardDraft.edited(edit: CardEdit): CardDraft = edited(edit, base(recipe.look.style))

    private fun base(style: String): CardBase =
        CardBase(passage.original, shelf.look(style), work?.ground ?: CardGround.COVER, limits)
}

private fun CardDraft.differsFrom(saved: CardDraft?): Boolean = sent() != saved?.sent()

/** Only what renders the print counts toward a save. */
internal fun CardDraft.sent(): CardDraft =
    CardDraft(recipe, photo.takeIf { recipe.picture.source == PictureSource.PHOTO })

/** The stage and slider read the live preview directly. Other changes still reach the tools mid-gesture. */
internal fun Flow<ForgeUiState>.controls(): Flow<ForgeUiState> = distinctUntilChanged { before, next ->
    val moving = next.preview is LookEdit.Level || next.preview is SceneEdit.Aim

    moving && next.copy(preview = before.preview, stage = before.stage) == before
}
