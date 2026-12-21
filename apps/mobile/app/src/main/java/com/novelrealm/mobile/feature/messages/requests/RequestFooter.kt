package com.novelrealm.mobile.feature.messages.requests

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrPillButton
import com.novelrealm.mobile.core.designsystem.button.NrPillSpec
import com.novelrealm.mobile.core.designsystem.button.NrPillStyle
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.feature.messages.conversation.ConversationUiState

/** The answers to a request, in place of the field: block, refuse, or accept and write back. */
@Composable
internal fun RequestFooter(state: ConversationUiState, events: RequestFooterEvents, modifier: Modifier = Modifier) {
    val notice = state.readOnlyNotice?.let { stringResource(it) }
        ?: stringResource(R.string.messages_request_read_notice, state.chat?.member?.pseudo.orEmpty())

    Column(modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(NrSpace.lg),
        verticalArrangement = Arrangement.spacedBy(NrSpace.md)) {
        NrText(NrTextRole.Secondary, notice,
            options = NrTextOptions(color = MaterialTheme.colorScheme.onSurfaceVariant))
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(NrSpace.sm, Alignment.End)) {
            if (!state.readOnly) NrPillButton(NrPillSpec(stringResource(R.string.messages_mailbox_block_label),
                NrPillStyle.Muted), events.block)
            NrPillButton(NrPillSpec(stringResource(R.string.messages_mailbox_decline_label),
                NrPillStyle.Outlined,
                clickLabel = stringResource(R.string.messages_request_decline_description)),
                { if (!state.busy) events.answer(false) })
            if (!state.readOnly) NrPillButton(NrPillSpec(stringResource(R.string.messages_mailbox_accept_label),
                busy = state.busy,
                clickLabel = stringResource(R.string.messages_request_accept_description)),
                { events.answer(true) })
        }
    }
}

internal data class RequestFooterEvents(val answer: (Boolean) -> Unit, val block: () -> Unit)
