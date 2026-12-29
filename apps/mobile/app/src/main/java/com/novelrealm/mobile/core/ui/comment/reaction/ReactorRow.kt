package com.novelrealm.mobile.core.ui.comment.reaction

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
import androidx.compose.ui.semantics.semantics
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.avatar.NrAvatarSize
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.avatar.UserAvatar
import com.novelrealm.mobile.core.ui.avatar.displayName
import com.novelrealm.mobile.core.ui.avatar.profileLink

@Composable
internal fun ReactorRow(member: AvatarIdentity, mine: Boolean, onOpen: ((Long) -> Unit)?,
    trailing: @Composable (() -> Unit)? = null) {
    val link = if (onOpen == null) Modifier else Modifier.profileLink(member) { member.userId?.let(onOpen) }

    Row(
        Modifier.fillMaxWidth().then(link).semantics(mergeDescendants = true) {}.padding(NrLayout.rowPadding),
        horizontalArrangement = Arrangement.spacedBy(NrSpace.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UserAvatar(member, NrAvatarSize.row)

        Column(Modifier.weight(1f)) {
            NrText(NrTextRole.Body, member.displayName())

            if (mine) {
                NrText(NrTextRole.Secondary, stringResource(R.string.common_you),
                    options = NrTextOptions(color = MaterialTheme.colorScheme.onSurfaceVariant))
            }
        }

        trailing?.invoke()
    }
}
