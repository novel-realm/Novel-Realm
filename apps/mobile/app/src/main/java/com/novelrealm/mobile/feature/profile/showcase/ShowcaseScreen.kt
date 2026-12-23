package com.novelrealm.mobile.feature.profile.showcase

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.client.model.ShowcaseNovelResponse
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.choice.foldSearchText
import com.novelrealm.mobile.core.designsystem.dialog.NrDiscardDialog
import com.novelrealm.mobile.core.designsystem.field.NrSearchEvents
import com.novelrealm.mobile.core.designsystem.field.NrSearchField
import com.novelrealm.mobile.core.designsystem.frame.NrFrame
import com.novelrealm.mobile.core.designsystem.frame.NrMessage
import com.novelrealm.mobile.core.designsystem.frame.NrScreen
import com.novelrealm.mobile.core.designsystem.frame.NrScreenFeedback
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyScreen
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.link.unlinkedNovelText
import com.novelrealm.mobile.core.ui.navigation.MoveWhenResumed
import com.novelrealm.mobile.feature.profile.overview.accountFeedback

@Composable
fun ShowcaseScreen(navigation: ShowcaseNavigation, modifier: Modifier = Modifier,
    viewModel: ShowcaseViewModel = viewModel(factory = ShowcaseViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    MoveWhenResumed(state.saved) { navigation.onBack() }

    ShowcaseContent(state, viewModel::onAction, navigation.onBack, modifier)
}

@Composable
private fun ShowcaseContent(state: ShowcaseUiState, onAction: (ShowcaseAction) -> Unit, onBack: () -> Unit,
    modifier: Modifier = Modifier) {
    var query by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    var asking by rememberSaveable { mutableStateOf(false) }
    var replacing by rememberSaveable { mutableStateOf<Long?>(null) }
    val guarded = state.hasChanges && !state.saving
    val leave = { if (guarded) asking = true else onBack() }

    BackHandler(guarded) { asking = true }

    val frame = NrFrame.Detail(NrTopBarSpec(stringResource(R.string.profile_showcase_title), leave), bottomBar = {
        if (state.books != null) SaveButton(state) { onAction(ShowcaseAction.Save) }
    })

    val pick = { novel: ShowcaseNovelResponse ->
        if (state.replaces(novel)) replacing = novel.id else onAction(ShowcaseAction.Toggle(novel.id))
    }

    NrScreen(frame, showcaseFeedback(state, onAction), modifier) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            ShowcaseSlots(state.chosen) { onAction(ShowcaseAction.Toggle(it)) }
            NrSearchField(query, NrSearchEvents(stringResource(R.string.profile_showcase_search_hint), { query = it }),
                Modifier.padding(horizontal = NrSpace.lg, vertical = NrSpace.sm))
            ShowcaseList(state, query.text, pick, Modifier.weight(1f))
        }
    }

    ReplacePrompt(state, replacing, onAction) { replacing = null }

    if (asking) NrDiscardDialog(onBack, { asking = false })
}

/** A novel picked while every place is taken asks which one it replaces. */
private fun ShowcaseUiState.replaces(novel: ShowcaseNovelResponse): Boolean = full && novel.id !in selected

/** The feedback of the account, or else the novel picked that the server does not know yet. */
@Composable
private fun showcaseFeedback(state: ShowcaseUiState, onAction: (ShowcaseAction) -> Unit): NrScreenFeedback {
    val feedback = accountFeedback(state.error, state.books != null) {
        onAction(if (state.books == null) ShowcaseAction.Load else ShowcaseAction.Save)
    }

    val unlinked = state.unlinked

    if (unlinked == null || feedback.banner != null) return feedback

    return feedback.copy(banner = NrMessage(unlinkedNovelText(unlinked.refused).resolve(), ""))
}

@Composable
private fun ShowcaseList(state: ShowcaseUiState, query: String, onPick: (ShowcaseNovelResponse) -> Unit,
    modifier: Modifier = Modifier) {
    val books = state.books.orEmpty()
    val shown = remember(books, query) {
        val term = query.trim().foldSearchText()

        if (term.isEmpty()) books else books.filter { term in "${it.title} ${it.author}".foldSearchText() }
    }

    if (shown.isEmpty()) {
        val emptyMessage = stringResource(
            if (query.isBlank()) R.string.profile_showcase_empty_choose else R.string.profile_showcase_empty_search)
        EmptyScreen(emptyMessage, modifier, actions = null)

        return
    }

    LazyColumn(modifier.fillMaxWidth()) {
        items(shown, key = { it.id }) { novel ->
            val chosen = novel.id in state.selected
            ShowcaseChoiceRow(ShowcaseChoice(novel, chosen, state.full && !chosen)) { onPick(novel) }
        }
    }
}

@Composable
private fun ReplacePrompt(state: ShowcaseUiState, incoming: Long?, onAction: (ShowcaseAction) -> Unit,
    close: () -> Unit) {
    val novel = state.books.orEmpty().firstOrNull { it.id == incoming } ?: return

    if (!state.full || novel.id in state.selected) return

    ShowcaseReplaceDialog(ShowcaseReplacement(novel, state.chosen), { outgoing ->
        onAction(ShowcaseAction.Replace(outgoing, novel.id))
        close()
    }, close)
}

@Composable
private fun SaveButton(state: ShowcaseUiState, save: () -> Unit) {
    val status = when {
        state.saving -> NrButtonStatus.Loading
        !state.hasChanges -> NrButtonStatus.Disabled
        else -> NrButtonStatus.Ready
    }

    NrButton(NrButtonSpec(stringResource(R.string.profile_showcase_save_label), state = status), save,
        Modifier.fillMaxWidth().padding(horizontal = NrSpace.lg, vertical = NrSpace.sm))
}
