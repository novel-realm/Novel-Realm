package com.novelrealm.mobile.feature.profile.header

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.novelrealm.client.model.MemberProfileResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrPillButton
import com.novelrealm.mobile.core.designsystem.button.NrPillSpec
import com.novelrealm.mobile.core.designsystem.button.NrPillStyle
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole

/**
 * Says in words why a profile shows nothing past its identity: the lock sits next to the sentence it stands for. A
 * member the viewer blocked shows “Unblock” under it, as X does.
 */
@Composable
internal fun PrivateProfileNotice(profile: MemberProfileResponse, onUnblock: () -> Unit,
    modifier: Modifier = Modifier) {
    val pseudo = profile.member.pseudo
    val (icon, title, detail) = when {
        profile.blocked -> Triple(Icons.Outlined.Block,
            stringResource(R.string.profile_blocked_notice_title, pseudo),
            stringResource(R.string.profile_blocked_notice_message, pseudo))
        else -> Triple(Icons.Outlined.Lock, stringResource(R.string.member_private_profile_title),
            stringResource(R.string.profile_private_notice_message, pseudo))
    }

    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier.fillMaxWidth().padding(horizontal = NrSpace.xxl, vertical = NrSpace.section),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
        CompositionLocalProvider(LocalContentColor provides muted) {
            NrIcon(NrIconSpec(icon, null, NrSize.iconState))
        }

        NrText(NrTextRole.Section, title, options = NrTextOptions(textAlign = TextAlign.Center))
        NrText(NrTextRole.Secondary, detail, options = NrTextOptions(color = muted, textAlign = TextAlign.Center))

        if (profile.blocked) {
            NrPillButton(NrPillSpec(stringResource(R.string.profile_unblock_label), NrPillStyle.Outlined,
                clickLabel = stringResource(R.string.profile_unblock_member_label, pseudo)), onUnblock,
                Modifier.padding(top = NrSpace.sm))
        }
    }
}
