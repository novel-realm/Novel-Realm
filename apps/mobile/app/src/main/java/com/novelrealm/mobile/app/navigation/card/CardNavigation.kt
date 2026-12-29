package com.novelrealm.mobile.app.navigation.card

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.app.sendto.Sending
import com.novelrealm.mobile.core.ui.backstack.RouteStack
import com.novelrealm.mobile.feature.quote.forge.ForgeRoute
import com.novelrealm.mobile.feature.quote.gallery.viewer.GalleryRoute

/** Where the entry of a gallery keeps the page it shows. */
internal const val GALLERY_PAGE = "galleryPage"

/** The [quotes] deleted on the server whose cards may still be in the back stack or in the sheet that sends one. */
internal data class DeletedCardsUiState(val quotes: Set<Long> = emptySet())

internal sealed interface DeletedCardsAction {
    data class Closed(val quotes: Set<Long>) : DeletedCardsAction
}

/** Closes the cards of the quotes deleted from any screen: the one being sent, and those Back would show again. */
@Composable
internal fun RouteStack.DeletedCardsPanel(
    sending: Sending,
    viewModel: DeletedCardsViewModel = viewModel(factory = DeletedCardsViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    SideEffect(state.quotes) {
        if (state.quotes.isNotEmpty()) {
            if (sending.quoteId in state.quotes) sending.close()

            state.quotes.forEach(::closeCards)
            viewModel.onAction(DeletedCardsAction.Closed(state.quotes))
        }
    }
}

private fun RouteStack.closeCards(quoteId: Long) {
    for (depth in 1..routes.lastIndex) closeCard(depth, quoteId)
}

private fun RouteStack.closeCard(depth: Int, quoteId: Long) {
    when (val route = routes[depth]) {
        is ForgeRoute -> if (route.quoteId == quoteId) replaceAt(depth, null)
        is GalleryRoute -> {
            val updated = route.withoutQuote(quoteId, handleOf(depth)[GALLERY_PAGE])

            if (updated != route) replaceAt(depth, updated)
        }
    }
}
