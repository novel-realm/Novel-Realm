// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.core.designsystem.preference

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace

@Composable
fun SwitchPreferenceWidget(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, enabled: Boolean =
    true) {
    SwitchPreferenceWidget(TogglePreference(title, checked, PreferenceOptions(enabled = enabled)), onCheckedChange)
}

/** The widget of the options, such as a button to the settings of what the switch shows, stands before the switch. */
@Composable
fun SwitchPreferenceWidget(preference: TogglePreference, onCheckedChange: (Boolean) -> Unit, modifier: Modifier =
    Modifier) {
    val (title, checked, options) = preference
    val input = modifier.toggleable(checked, options.enabled, Role.Switch, onValueChange = onCheckedChange)
    TextPreferenceWidget(title, input, options.copy(widget = {
        Row(horizontalArrangement = Arrangement.spacedBy(NrSpace.lg), verticalAlignment = Alignment.CenterVertically) {
            options.widget?.invoke()
            Switch(checked, onCheckedChange = null, enabled = options.enabled)
        }
    }))
}
