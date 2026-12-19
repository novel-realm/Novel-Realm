package com.novelrealm.mobile.core.ui.person

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.menu.NrMenu
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec
import com.novelrealm.mobile.core.designsystem.menu.NrMenuSpec

/** The items of a member row's menu, in the order the menu shows them; each list offers only those it lists. */
enum class MemberMenuItem(@param:StringRes val label: Int, val icon: ImageVector, val destructive: Boolean = false) {
    Message(R.string.ui_person_send_a_message_label, Icons.Outlined.MailOutline),
    StopSuggesting(R.string.ui_person_stop_suggesting_label, Icons.Outlined.VisibilityOff),
    ForgetRecent(R.string.ui_person_remove_from_recents_label, Icons.Outlined.Close),
    RemoveFollower(R.string.ui_person_remove_follower_label, Icons.Outlined.PersonRemove, destructive = true),
    Mute(R.string.common_mute, Icons.AutoMirrored.Outlined.VolumeOff),
    Unmute(R.string.profile_unmute_label, Icons.AutoMirrored.Outlined.VolumeOff),
    Report(R.string.common_report, Icons.Outlined.Flag),
}

data class MemberMenuSpec(val items: List<MemberMenuItem>, val pick: (MemberMenuItem) -> Unit)

/** A person row whose long press opens its menu, titled with the member's pseudo; no row has a « … » or a swipe. */
@Composable
fun MemberRow(row: PersonRowSpec, events: PersonRowEvents, menu: MemberMenuSpec, modifier: Modifier = Modifier) {
    MemberMenuHost(row.person.pseudo, menu, modifier) { open -> PersonRow(row, events.copy(hold = open)) }
}

/** Anchors a member's menu on [content], which receives what opens it, or null when the menu offers nothing. */
@Composable
fun MemberMenuHost(title: String, menu: MemberMenuSpec, modifier: Modifier = Modifier,
    content: @Composable (open: (() -> Unit)?) -> Unit) {
    var open by rememberSaveable(title) { mutableStateOf(false) }
    val actions = menu.items.sortedBy { it.ordinal }.map { item ->
        NrMenuItemSpec(stringResource(item.label), { menu.pick(item) }, item.icon, destructive = item.destructive)
    }

    NrMenu(NrMenuSpec(open, actions, title = title), { open = false }, modifier) {
        content({ open = true }.takeIf { actions.isNotEmpty() })
    }
}
