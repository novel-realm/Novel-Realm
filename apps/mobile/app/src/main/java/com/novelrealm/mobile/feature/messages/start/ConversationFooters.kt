package com.novelrealm.mobile.feature.messages.start

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole

/** In place of the field while a request waits for its answer. */
@Composable
internal fun OutgoingFooter(peer: String, modifier: Modifier = Modifier) =
    FooterLine(stringResource(com.novelrealm.mobile.R.string.messages_start_outgoing_request, peer), modifier)

/** In place of the field for a member who accepts no message from the reader. */
@Composable
internal fun ClosedFooter(peer: String, modifier: Modifier = Modifier) =
    FooterLine(stringResource(com.novelrealm.mobile.R.string.messages_start_closed_member, peer), modifier)

@Composable
internal fun ReadOnlyFooter(@StringRes notice: Int, modifier: Modifier = Modifier) =
    FooterLine(stringResource(notice), modifier)

/** Above the field of a first message to a member who does not follow the reader: where it will arrive. */
@Composable
internal fun RequestNotice(peer: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme

    Row(modifier.fillMaxWidth().background(colors.background).padding(horizontal = NrSpace.xl)
        .padding(top = NrSpace.sm), horizontalArrangement = Arrangement.spacedBy(NrSpace.sm),
        verticalAlignment = Alignment.CenterVertically) {
        NrIcon(NrIconSpec(Icons.Outlined.Inbox, null), Modifier.size(NrSize.iconMeta),
            tint = colors.onSurfaceVariant)
        NrText(NrTextRole.Meta, stringResource(com.novelrealm.mobile.R.string.messages_start_request_notice, peer),
            options = NrTextOptions(color = colors.onSurfaceVariant))
    }
}

@Composable
private fun FooterLine(text: String, modifier: Modifier = Modifier) {
    NrText(NrTextRole.Secondary, text,
        modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(NrSpace.lg),
        NrTextOptions(color = MaterialTheme.colorScheme.onSurfaceVariant))
}
