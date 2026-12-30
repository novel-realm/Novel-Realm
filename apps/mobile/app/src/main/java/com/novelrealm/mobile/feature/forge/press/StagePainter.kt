package com.novelrealm.mobile.feature.forge.press

import com.novelrealm.mobile.core.carddraw.press.CardFonts
import com.novelrealm.mobile.core.carddraw.press.CardMode
import com.novelrealm.mobile.core.carddraw.press.CardPress
import com.novelrealm.mobile.core.data.card.dressing.CardLimits
import com.novelrealm.mobile.core.data.card.dressing.shown
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import com.novelrealm.mobile.feature.forge.editor.ForgeStage
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import com.novelrealm.mobile.feature.forge.keep.ForgeHost
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapNotNull

private const val WIDTH = CardPress.WIDTH.toInt()
internal const val QUICK_WIDTH = WIDTH / 2

/** Draws the card of the state, the latest one only: at half its size under a finger, exact as soon as it rests. */
internal class StagePainter(private val host: ForgeHost, private val press: StagePress) {
    private data class Request(val draft: CardDraft, val mode: CardMode, val width: Int)

    private var prepared: String? = null

    suspend fun paint() {
        host.state.mapNotNull(::request).distinctUntilChanged().collect { draw(it) }
    }

    /** Puts the picture kept of a card where the card is about to be drawn. */
    suspend fun show(print: CardPrint) {
        val image = press.kept(print) ?: return

        host.change { it.copy(stage = it.stage.awaiting(image)) }
    }

    suspend fun retry() {
        host.change { it.copy(stage = ForgeStage()) }
        request(host.state.value)?.let { draw(it) }
    }

    private suspend fun draw(request: Request) {
        val card = press.press(request.draft, request.mode, request.width)

        host.change { it.copy(stage = it.stage.drawn(card)) }
        card?.let { offer(it.pictures.fonts) }
    }

    /** Tells the picker which voices have the letters of the sentence, once the card is there to be seen. */
    private suspend fun offer(fonts: CardFonts) {
        val state = host.state.value
        val words = state.work?.draft?.recipe?.words?.shown(state.passage.original) ?: state.passage.original

        if (prepared == words) return

        val limits = press.prepare { fonts.limits(words, state.passage.cover != null) }

        prepared = words
        host.change { it.copy(limits = limits) }
    }

    private fun request(state: ForgeUiState): Request? {
        val mode = if (state.view.shortening) CardMode.PHRASE else CardMode.FULL

        return state.draft?.let { Request(it, mode, if (state.preview == null) WIDTH else QUICK_WIDTH) }
    }
}

/** Open the fonts of the picker on the drawing worker before it hands the choices to the screen. */
internal fun CardFonts.limits(words: String, covered: Boolean): CardLimits {
    val voices = voices(words)

    voices.forEach(::sample)

    return CardLimits(covered, voices)
}
