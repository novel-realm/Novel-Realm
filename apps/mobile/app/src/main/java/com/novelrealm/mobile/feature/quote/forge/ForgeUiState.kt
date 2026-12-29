package com.novelrealm.mobile.feature.quote.forge

import android.content.Intent
import android.graphics.Bitmap
import com.novelrealm.mobile.core.data.cardprint.drafting.SceneSet
import com.novelrealm.mobile.core.data.cardprint.drafting.StageRequest
import com.novelrealm.mobile.core.data.cardprint.drafting.StageScenes
import com.novelrealm.mobile.core.data.cardprint.printing.CardFit
import com.novelrealm.mobile.core.data.cardprint.printing.ScenePictures
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.data.quotecard.CardLook
import com.novelrealm.mobile.core.data.quotecard.QuoteCard
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.feature.quote.thumbnail.LaneThumb

/** The quote behind the card: kept, and published when its `postId` is set, or unknown. */
internal sealed interface QuoteLink {
    data class Saved(val id: Long, val postId: Long?) : QuoteLink
    data object Missing : QuoteLink

    companion object {
        fun of(route: ForgeRoute): QuoteLink = route.quoteId?.let { Saved(it, route.postId) } ?: Missing
    }
}

internal enum class CoverStatus { Loading, Ready, Failed, None }

internal enum class ForgeTool { MODELE, TEXTE, FOND, SIGNATURE, DISPOSITION, PARTAGE }

internal enum class SendTarget { STORY, GALLERY, COPY, PUBLISH, MORE }

internal enum class ForgeEvent { LAUNCH, HINT, COMPOSE, CLOSE }

/** Whether the card on screen is the one saved: not yet, being written, or saved. */
internal enum class SaveStatus { UNSAVED, SAVING, SAVED }

/** An activity the screen starts once, then reports with [ForgeAction.Consumed]. */
internal data class ForgeLaunch(val intent: Intent)


/** The pictures the background tool shows in its swatches, and the colours of the cover. */
internal data class Swatches(val cover: Bitmap? = null, val photo: Bitmap? = null, val palette: List<Int> = emptyList())

internal data class ForgeUiState(
    val passage: CardPassage,
    val quote: QuoteLink = QuoteLink.Missing,
    val card: QuoteCard? = null,
    val kept: QuoteCard? = null,
    val saving: Boolean = false,
    val scenes: StageScenes = StageScenes(),
    val looks: List<CardLook> = emptyList(),
    val strip: List<LaneThumb> = emptyList(),
    val swatches: Swatches = Swatches(),
    val cover: CoverStatus = CoverStatus.Loading,
    val tool: ForgeTool? = null,
    val rewriting: Boolean = false,
    val trimming: Boolean = false,
    val page: Int = 0,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val sending: SendTarget? = null,
    val instagram: Bitmap? = null,
    val notices: List<NrNotice> = emptyList(),
    val launch: ForgeLaunch? = null,
    val hint: Boolean = false,
    val composing: Boolean = false,
    val closing: Boolean = false,
) {
    val fit: CardFit? get() = scenes.current?.scene?.fit

    val pages: Int get() = scenes.current?.scene?.pages ?: 1

    /** The pager's looks: the five templates on the current tint, then the saved looks. */
    val pagerLooks: List<CardLook> get() = card?.let { SceneSet.looks(it.look, looks) }.orEmpty()

    val pagerIndex: Int get() = card?.let { SceneSet.indexOf(it.look, looks) } ?: 0

    /** Sharing waits for a text that fits, and for a card that is not empty. */
    val canShare: Boolean get() = card != null && fit !is CardFit.Overflow && card.rewrite?.isBlank() != true

    val canPublish: Boolean get() = quote is QuoteLink.Saved && canShare

    /** The card saved is [kept]; any other card on screen has changes not saved yet. */
    val save: SaveStatus get() = when {
        saving -> SaveStatus.SAVING
        card != null && card == kept -> SaveStatus.SAVED
        else -> SaveStatus.UNSAVED
    }

    val savedQuote: Long? get() = (quote as? QuoteLink.Saved)?.id
}

/** The tools, the pages and the one-shots, which change the state and nothing else. */
internal fun ForgeUiState.reduce(action: ForgeAction): ForgeUiState = when (action) {
    is ForgeAction.Tool -> copy(tool = action.tool.takeIf { it != tool }, page = 0, trimming = false)
    is ForgeAction.Excerpt -> copy(trimming = action.open && tool == ForgeTool.TEXTE)
    is ForgeAction.Page -> copy(page = (page + action.delta).coerceIn(0, pages - 1))
    is ForgeAction.Consumed -> when (action.event) {
        ForgeEvent.LAUNCH -> copy(launch = null)
        ForgeEvent.HINT -> copy(hint = false)
        ForgeEvent.COMPOSE -> copy(composing = false)
        ForgeEvent.CLOSE -> copy(closing = false)
    }
    else -> this
}

/**
 * The forge once [card] is written, [done] or not: “Publish” goes on to the composer, and “Save” closes the
 * forge, unless the card could not be written, when the forge stays open on its error.
 */
internal fun ForgeUiState.saved(card: QuoteCard, done: Boolean, compose: Boolean): ForgeUiState =
    copy(saving = false, kept = if (done) card else kept, composing = compose, closing = done && !compose)

/**
 * What the worker must build for the stage: the whole passage while the excerpt of the text tool is open, nothing is
 * rewritten and the keyboard is down.
 */
internal fun ForgeUiState.stageRequest(card: QuoteCard): StageRequest {
    val whole = tool == ForgeTool.TEXTE && trimming && card.rewrite == null && !rewriting

    return StageRequest(card, pagerLooks, pagerIndex, whole, page.coerceAtMost(pages - 1))
}

/** The scenes the worker built, kept only when they are still those of the card. */
internal fun ForgeUiState.staged(built: StageScenes): ForgeUiState {
    val scene = built.current

    if (scene == null || card == null || scene.look != card.look) return this

    return copy(scenes = built, page = page.coerceAtMost(scene.scene.pages - 1))
}

internal fun ForgeUiState.dismissed(id: String): ForgeUiState = copy(notices = notices.filterNot { it.id == id })

/** The novel's title, author and cover, read from the catalogue when the passage came without them. */
internal fun ForgeUiState.withBook(title: String, author: String?, cover: String?): ForgeUiState = copy(
    passage = passage.copy(novel = passage.novel.ifBlank { title }, author = author ?: passage.author,
        cover = passage.cover ?: cover),
)

/** The pictures once loaded; [expected] says whether the passage has a cover to wait for. */
internal fun ForgeUiState.pictured(expected: Boolean, pictures: ScenePictures): ForgeUiState = copy(
    cover = when {
        !expected -> CoverStatus.None
        pictures.cover == null -> CoverStatus.Failed
        else -> CoverStatus.Ready
    },
    swatches = Swatches(pictures.cover, pictures.photo, pictures.palette.colors),
)
