// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.feature.messages.conversation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.appbar.AppBar
import com.novelrealm.mobile.core.designsystem.appbar.AppBarOptions
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.ui.avatar.UserAvatar
import com.novelrealm.mobile.core.ui.avatar.displayName
import com.novelrealm.mobile.core.ui.avatar.profileLink
import com.novelrealm.mobile.feature.messages.preview.avatar

/** The bar of a conversation: the member, who types or is muted under the name, and the info button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ConversationHeader(peer: DirectMemberResponse, state: ConversationUiState, nav: ConversationNavigation,
    onInfo: () -> Unit) {
    val chat = state.chat
    val colors = MaterialTheme.colorScheme
    val identity = peer.avatar()
    val link = if (chat == null || state.readOnly) Modifier
        else Modifier.profileLink(identity) { nav.onMember(peer.id) }

    AppBar(titleContent = {
        Row(Modifier.heightIn(min = NrSize.touch).then(link),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(NrSpace.md)) {
            UserAvatar(identity, NrSize.iconState)
            Column {
                NrText(NrTextRole.Item, identity.displayName(),
                    options = NrTextOptions(maxLines = 1, overflow = TextOverflow.Ellipsis))

                when {
                    state.typing -> NrText(NrTextRole.Meta, stringResource(R.string.messages_conversation_typing_state),
                        options = NrTextOptions(color = colors.primary))
                    chat?.muted == true -> NrText(NrTextRole.Meta,
                        stringResource(R.string.messages_conversation_muted_state),
                        options = NrTextOptions(color = colors.onSurfaceVariant))
                }
            }
        }
    }, options = AppBarOptions(navigateUp = nav.onBack, actions = {
        if (chat != null) {
            NrIconButton(NrIconButtonSpec(stringResource(R.string.messages_conversation_info_description),
                Icons.Outlined.Info), onInfo)
        }
    }, windowInsets = WindowInsets(0)))
}
