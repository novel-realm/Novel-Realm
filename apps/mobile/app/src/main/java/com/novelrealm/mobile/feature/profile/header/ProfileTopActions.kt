package com.novelrealm.mobile.feature.profile.header

import android.content.Context
import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.client.model.MemberAction
import com.novelrealm.client.model.MemberProfileResponse
import com.novelrealm.client.model.Target as ReportKind
import com.novelrealm.mobile.core.data.account.MemberCommand
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmDialog
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmEvents
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmation
import com.novelrealm.mobile.core.designsystem.menu.NrMenu
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec
import com.novelrealm.mobile.core.designsystem.menu.NrMenuSpec
import com.novelrealm.mobile.core.ui.notification.NotificationBell
import com.novelrealm.mobile.feature.profile.overview.ProfileNavigation
import com.novelrealm.mobile.feature.profile.overview.ProfileUiState
import com.novelrealm.mobile.core.ui.report.ReportTarget
import com.novelrealm.mobile.core.ui.report.reporting

/**
 * Anyone shares from the bar, then the owner's preview, the bell, and the settings at the edge as a menu sits; a
 * visitor finds the safety actions in the overflow.
 */
@Composable
internal fun ProfileTopActions(state: ProfileUiState, navigation: ProfileNavigation, change: (MemberCommand) -> Unit) {
    if (state.preview) return

    val context = LocalContext.current
    val profile = state.profile
    val actions = profile?.actions.orEmpty()

    if (profile != null) {
        NrIconButton(NrIconButtonSpec(stringResource(R.string.profile_share_label), Icons.Outlined.Share),
            { shareProfile(context, profile.member.pseudo) })
    }

    if (profile != null && state.owner) {
        NrIconButton(
            NrIconButtonSpec(stringResource(R.string.profile_preview_as_member_label), Icons.Outlined.Visibility),
            { navigation.onPreview(profile.member.id) })
    }

    if (profile != null && !state.owner) VisitorMenu(profile, state.busy, change)

    NotificationBell(navigation.bell)

    if (MemberAction.SETTINGS in actions || (profile == null && navigation.onBack == null)) {
        NrIconButton(NrIconButtonSpec(stringResource(R.string.profile_settings_label), Icons.Outlined.Settings),
            navigation.onSettings)
    }
}

internal fun shareProfile(context: Context, pseudo: String) {
    val message = context.getString(R.string.profile_share_text, pseudo)
    val title = context.getString(R.string.profile_share_chooser_title)
    val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message)
    context.startActivity(Intent.createChooser(share, title))
}

@Composable
private fun VisitorMenu(profile: MemberProfileResponse, busy: Boolean,
    change: (MemberCommand) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var blocking by rememberSaveable { mutableStateOf(false) }
    val reports = reporting()
    val member = profile.member
    val report = ReportTarget(ReportKind.MEMBER, member.id, member.id, member.pseudo, profile.blocked)
    val items = safetyItems(profile.actions, change, { reports.open(report) }, { blocking = true })

    if (items.isEmpty()) return

    NrMenu(NrMenuSpec(expanded, items), { expanded = false }) {
        NrIconButton(NrIconButtonSpec(stringResource(R.string.profile_options_label), Icons.Outlined.MoreVert),
            { if (!busy) expanded = true })
    }

    if (blocking) {
        NrConfirmDialog(NrConfirmation(stringResource(R.string.profile_block_confirm, profile.member.pseudo),
            stringResource(R.string.profile_block_help), stringResource(R.string.common_block), destructive = true),
            NrConfirmEvents({
                blocking = false
                change(MemberCommand.Block)
            }, { blocking = false }))
    }
}

@Composable
private fun safetyItems(allowed: List<MemberAction>, change: (MemberCommand) -> Unit,
    report: () -> Unit, block: () -> Unit): List<NrMenuItemSpec> {
    val items = mutableListOf<NrMenuItemSpec>()

    for (action in allowed) {
        val item = when (action) {
            MemberAction.MUTE -> NrMenuItemSpec(stringResource(R.string.common_mute),
                { change(MemberCommand.Mute) }, Icons.AutoMirrored.Outlined.VolumeOff)
            MemberAction.UNMUTE -> NrMenuItemSpec(stringResource(R.string.profile_unmute_label),
                { change(MemberCommand.Unmute) }, Icons.AutoMirrored.Outlined.VolumeOff)
            MemberAction.REPORT -> NrMenuItemSpec(stringResource(R.string.common_report), report, Icons.Outlined.Flag)
            MemberAction.BLOCK -> NrMenuItemSpec(stringResource(R.string.common_block), block, Icons.Outlined.Block,
                destructive = true)
            else -> null
        }

        if (item != null) items += item
    }

    return items
}
