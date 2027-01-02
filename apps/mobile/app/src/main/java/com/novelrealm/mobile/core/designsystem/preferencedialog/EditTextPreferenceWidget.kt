// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.

package com.novelrealm.mobile.core.designsystem.preferencedialog

import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.preference.PreferenceOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.TextFieldValue
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmDialog
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmEvents
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmation
import com.novelrealm.mobile.core.designsystem.field.NrFieldKind
import com.novelrealm.mobile.core.designsystem.field.NrFieldModel
import com.novelrealm.mobile.core.designsystem.preference.TextPreferenceWidget

/** What the row of a [secret] shows in place of its value, whatever the length of the value. */
private const val HIDDEN_VALUE = "••••••••"

/** A text the member types; a [secret], such as a password, is hidden in its row and as it is typed. */
data class TextPreference(val title: String, val value: String, val secret: Boolean = false)

@Composable
fun EditTextPreferenceWidget(preference: TextPreference, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val (title, value, secret) = preference
    val shown = if (secret && value.isNotEmpty()) HIDDEN_VALUE else value
    var open by rememberSaveable { mutableStateOf(false) }

    TextPreferenceWidget(title, modifier, options = PreferenceOptions(subtitle = shown), onPreferenceClick = {
        open = true
    })

    if (!open) return

    var draft by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(value)) }
    val kind = if (secret) NrFieldKind.Password else NrFieldKind.Text
    val prompt = NrConfirmation(title, "", stringResource(R.string.common_save),
        field = NrFieldModel(draft, title, kind), enabled = draft.text != value)

    NrConfirmDialog(prompt, NrConfirmEvents(onConfirm = {
        open = false
        onChange(draft.text)
    }, onCancel = { open = false }, onInput = { draft = it }))
}
