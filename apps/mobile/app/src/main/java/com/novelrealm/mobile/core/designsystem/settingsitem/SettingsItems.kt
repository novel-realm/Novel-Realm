// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.

package com.novelrealm.mobile.core.designsystem.settingsitem

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.DisabledByDefault
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.header

/** Mihon's settings rows: the side inset and the space above and below each row. */
internal object SettingsItemDefaults {
    val horizontal = NrSpace.xxl
    private val vertical = NrSpace.sm + NrSpace.hair
    val padding = PaddingValues(horizontal = horizontal, vertical = vertical)
}

@Composable
fun HeadingItem(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.semantics { heading() }.padding(SettingsItemDefaults.padding),
        style = MaterialTheme.typography.header)
}

@Composable
fun SortItem(label: String, sortDescending: Boolean?, modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null) {
    val direction = stringResource(when (sortDescending) {
        true -> R.string.kit_sort_descending_state
        false -> R.string.kit_sort_ascending_state
        null -> R.string.kit_sort_unselected_state
    })

    val icon = when (sortDescending) {
        true -> Icons.Rounded.ArrowDownward
        false -> Icons.Rounded.ArrowUpward
        null -> null
    }

    BaseSortItem(label, icon, modifier.semantics { stateDescription = direction }, onClick)
}

/** A sort row whose selected state is [icon], such as the reshuffle of a random order. */
@Composable
fun BaseSortItem(label: String, icon: ImageVector?, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    SettingsItem(label, modifier.clickable(enabled = onClick != null) { onClick?.invoke() }) {
        if (icon != null) Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        else Spacer(Modifier.size(NrSize.iconAction))
    }
}

internal data class CheckboxItemSpec(val label: String, val checked: Boolean, val count: Long? = null)

@Composable
@NonRestartableComposable
fun CheckboxItem(label: String, checked: Boolean, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) =
    CheckboxItem(CheckboxItemSpec(label, checked), modifier, onClick)

@Composable
internal fun CheckboxItem(item: CheckboxItemSpec, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val input = modifier.toggleable(item.checked, enabled = onClick != null, role = Role.Checkbox) { onClick?.invoke() }

    SettingsItem(item.label, input, item.count) {
        Checkbox(item.checked, onCheckedChange = null, enabled = onClick != null)
    }
}

@Composable
fun RadioItem(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val input = modifier.selectable(selected, enabled = onClick != null, role = Role.RadioButton) { onClick?.invoke() }
    SettingsItem(label, input) {
        RadioButton(selected, onClick = null, enabled = onClick != null)
    }
}

enum class FilterChoice(@param:StringRes val description: Int) {
    Any(R.string.kit_filter_all_state), Include(R.string.kit_filter_included_state),
        Exclude(R.string.kit_filter_excluded_state);

    fun next() = entries[(ordinal + 1) % entries.size]
}

@Composable
fun TriStateItem(label: String, state: FilterChoice, onClick: ((FilterChoice) -> Unit)?,
    modifier: Modifier = Modifier) {
    val description = stringResource(state.description)
    val enabled = onClick != null
    val icon = when (state) {
        FilterChoice.Any -> Icons.Rounded.CheckBoxOutlineBlank
        FilterChoice.Include -> Icons.Rounded.CheckBox
        FilterChoice.Exclude -> Icons.Rounded.DisabledByDefault
    }

    SettingsItem(label, modifier.clickable(enabled = enabled) { onClick?.invoke(state.next()) }
        .semantics { stateDescription = description }) {
        Icon(icon, null, tint = if (enabled && state != FilterChoice.Any) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SettingsItem(label: String, modifier: Modifier = Modifier, count: Long? = null,
    widget: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min = NrSize.touch).padding(SettingsItemDefaults.padding),
        horizontalArrangement = Arrangement.spacedBy(NrSpace.xxl), verticalAlignment = Alignment.CenterVertically) {
        widget()
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)

        if (count != null) Text(count.toString(), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
