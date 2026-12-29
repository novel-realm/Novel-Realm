package com.novelrealm.mobile.feature.reader.quote.collection

import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.novelrealm.mobile.core.designsystem.spacing.NrReadingGeometry
import com.novelrealm.mobile.feature.reader.page.ReaderScreenState
import com.novelrealm.mobile.feature.reader.quote.card.showSentence
import com.novelrealm.mobile.feature.reader.quote.kept.KeptQuote
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

/**
 * Opens the card of the quote [asked] once the chapter holds it and the screen has settled, its sentence on screen. A
 * member who drags the page before that reads on, and keeps their place.
 */
@Composable
internal fun QuoteOpeningEffect(asked: Long?, screen: ReaderScreenState, onOpen: () -> Unit) {
    val opened by rememberUpdatedState(onOpen)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // As far down as the card keeps the top of its sentence, so that the page moves once.
    val topInset = with(LocalDensity.current) { NrReadingGeometry.quoteCeiling.roundToPx() }

    LaunchedEffect(asked, screen) {
        val found = screen.awaitQuote(asked ?: return@LaunchedEffect)

        lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }

        // The chapter can refresh while the reader waits for the transition or scroll to finish.
        if (found != null) screen.keptQuotes.byId(asked)?.let { current ->
            screen.page.showSentence(current.range, topInset)
            screen.keptQuotes.byId(asked)?.let { screen.quote.openCard(it) }
        }

        opened()
    }
}

/** The quote [id] once the chapter holds it, or null once the member drags the page instead. */
private suspend fun ReaderScreenState.awaitQuote(id: Long): KeptQuote? {
    val held = snapshotFlow { keptQuotes.byId(id) }.filterNotNull()
    val drags = page.state.interactionSource.interactions.filter { it is DragInteraction.Start }

    return merge(held, drags.map { null }).first()
}
