package com.novelrealm.mobile.core.designsystem.field

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.alpha
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.designsystem.theme.postFocus

sealed interface NrInlineKind {
    data object Search : NrInlineKind
    data object Notes : NrInlineKind
    data object Post : NrInlineKind
    data class Message(val maxLines: Int, val enabled: Boolean) : NrInlineKind
}

data class NrInlineFieldSpec(val hint: String, val kind: NrInlineKind, val onSearch: (() -> Unit)? = null)

/** Editors drawn directly on their canvas keep focus and IME composition while the owner observes the text. */
@Composable
fun NrInlineField(value: String, onChange: (String) -> Unit, spec: NrInlineFieldSpec, modifier: Modifier = Modifier) {
    val draft = rememberDraftFieldState(value)

    NrInlineField(draft.value, { draft.edit(it)?.let(onChange) }, spec, modifier)
}

@Composable
fun NrInlineField(value: TextFieldValue, onChange: (TextFieldValue) -> Unit, spec: NrInlineFieldSpec,
    modifier: Modifier = Modifier) {
    val search = spec.kind == NrInlineKind.Search
    val message = spec.kind as? NrInlineKind.Message
    val colors = materialAppearance().colors
    val type = MaterialTheme.typography
    val style = when (spec.kind) {
        NrInlineKind.Post -> type.postFocus
        is NrInlineKind.Message -> type.bodyMedium
        else -> type.bodyLarge
    }

    val alignment = if (search || message != null) Alignment.CenterStart else Alignment.TopStart
    val maxLines = if (search) 1 else message?.maxLines ?: Int.MAX_VALUE
    val actions = spec.onSearch?.let { submit -> KeyboardActions(onSearch = { submit() }) } ?: KeyboardActions.Default

    BasicTextField(value, onChange, modifier, enabled = message?.enabled ?: true, singleLine = search,
        maxLines = maxLines, cursorBrush = SolidColor(colors.accentInk),
        textStyle = style.copy(color = colors.ink), keyboardActions = actions,
        keyboardOptions = spec.kind.keyboardOptions(), decorationBox = { inner ->
            Box(contentAlignment = alignment) {
                if (value.text.isEmpty()) {
                    NrText(NrTextRole.Inherit, spec.hint, options = NrTextOptions(colors.inkMuted, style = style))
                }

                inner()
            }
        })
}

private fun NrInlineKind.keyboardOptions() = when (this) {
    NrInlineKind.Search -> KeyboardOptions(imeAction = ImeAction.Search)
    NrInlineKind.Notes, NrInlineKind.Post, is NrInlineKind.Message ->
        KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
}

/** Text input for a canvas that draws its own selection and caret. */
@Composable
fun NrCanvasInput(value: TextFieldValue, onChange: (TextFieldValue) -> Unit, modifier: Modifier = Modifier) {
    BasicTextField(value, onChange, modifier.size(NrSpace.hair).alpha(0f),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
}
