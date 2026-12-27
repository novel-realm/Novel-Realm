package com.novelrealm.mobile.feature.socialfeed.suggestions

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.person.PersonCarousel
import com.novelrealm.mobile.core.ui.person.SuggestionEvents

/**
 * Where a suggestion leads: a reader's profile, a [message] to them, or « Rechercher des lecteurs » for « Voir tout »;
 * [say] tells in the notices of the Fil why a follow or a dismissal failed.
 */
internal data class SuggestionLinks(val profile: (Long) -> Unit, val message: (Long) -> Unit, val seeAll: () -> Unit,
    val say: (UiText) -> Unit)

private fun events(links: SuggestionLinks, send: (SuggestedReadersAction) -> Unit) = SuggestionEvents(
    open = { links.profile(it.id) },
    follow = { send(SuggestedReadersAction.Follow(it)) },
    dismiss = { send(SuggestedReadersAction.Dismiss(it)) },
    message = links.message,
    seeAll = links.seeAll,
    failed = { failure ->
        links.say(failure.error.toUiText())
        send(SuggestedReadersAction.NoticeHandled(failure.id))
    },
)

@Composable
internal fun SuggestedReadersPanel(links: SuggestionLinks, modifier: Modifier = Modifier,
    viewModel: SuggestedReadersViewModel = viewModel(factory = SuggestedReadersViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    PersonCarousel(state, events(links, viewModel::onAction), modifier.padding(vertical = NrSpace.sm))
}
