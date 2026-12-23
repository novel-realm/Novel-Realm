package com.novelrealm.mobile.feature.messages.people

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.mobile.core.ui.mention.MentionEdit
import com.novelrealm.mobile.core.ui.mentionpicker.MentionSuggestions

/** The suggestions above the field while an « @ » followed by a letter is typed; there is no mention button. */
@Composable
internal fun MessageMentionsPanel(lookup: MentionLookup, onPick: (DirectMemberResponse) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MessageMentionsViewModel = viewModel(factory = MessageMentionsViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val typed = lookup.typed

    SideEffect(typed, lookup.peer.id) {
        viewModel.onAction(if (typed == null) MessageMentionsAction.Close
            else MessageMentionsAction.Write(typed.text, typed.caret, lookup.peer))
    }

    MentionSuggestions(state, { member ->
        onPick(DirectMemberResponse(avatarUrl = member.avatarUrl, id = member.id, pseudo = member.pseudo))
    }, { if (typed != null) viewModel.onAction(MessageMentionsAction.Dismiss(typed.text, typed.caret)) }, modifier)
}

/** What the suggestions answer: the text [typed] and its caret, null once nothing is, to be sent to [peer]. */
internal data class MentionLookup(val typed: MentionEdit?, val peer: DirectMemberResponse)
