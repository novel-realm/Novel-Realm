// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.core.designsystem.preferencedialog

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonKind
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.preference.ListPreference
import com.novelrealm.mobile.core.designsystem.preference.TextPreferenceWidget
import com.novelrealm.mobile.core.designsystem.settingsitem.CheckboxItem
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole

@Composable
fun MultiSelectListPreferenceWidget(preference: ListPreference<String>, selected: Set<String>,
    onChange: (Set<String>) -> Unit, modifier: Modifier = Modifier) {
    val (title, entries, options) = preference
    var draft by rememberSaveable { mutableStateOf<List<String>?>(null) }

    TextPreferenceWidget(title, modifier, options) { draft = selected.toList() }

    draft?.let { choices ->
        PreferenceListDialog(title, { draft = null }, {
            draft = null
            onChange(choices.toSet())
        }) {
            LazyColumn {
                entries.forEach { (key, label) ->
                    item(key) {
                        CheckboxItem(label, key in choices) {
                            draft = if (key in choices) choices - key else choices + key
                        }
                    }
                }
            }
        }
    }
}

/** The list owns the scroll so a long set of choices leaves both dialog buttons in view. */
@Composable
internal fun PreferenceListDialog(title: String, onCancel: () -> Unit, onApply: () -> Unit,
    content: @Composable () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { NrText(NrTextRole.Subhead, title) },
        text = content,
        dismissButton = {
            NrButton(NrButtonSpec(stringResource(R.string.common_cancel), NrButtonKind.Text), onCancel)
        },
        confirmButton = {
            NrButton(NrButtonSpec(stringResource(R.string.common_apply), NrButtonKind.Text), onApply)
        },
    )
}
