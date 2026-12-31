package com.novelrealm.mobile.core.designsystem.field

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.designsystem.theme.post
import com.novelrealm.mobile.core.designsystem.theme.postFocus
import com.novelrealm.mobile.core.designsystem.theme.postWords

sealed interface NrInlineKind {
    data object Search : NrInlineKind
    /** A few words on one line. */
    data object Line : NrInlineKind
    data object Notes : NrInlineKind
    data class Post(val full: Boolean, val readOnly: Boolean,
        val layout: (TextLayoutResult) -> Unit = {}) : NrInlineKind
    data class Message(val maxLines: Int, val enabled: Boolean, val compact: Boolean = false) : NrInlineKind
}

data class NrInlineFieldSpec(val hint: String, val kind: NrInlineKind,
    val transformation: VisualTransformation = VisualTransformation.None, val maxLength: Int = Int.MAX_VALUE,
    val onSearch: (() -> Unit)? = null)

/** Editors drawn directly on their canvas keep focus and IME composition while the owner observes the text. */
@Composable
fun NrInlineField(value: String, onChange: (String) -> Unit, spec: NrInlineFieldSpec, modifier: Modifier = Modifier) {
    val draft = rememberDraftFieldState(value)

    NrInlineField(draft.value, { draft.edit(it)?.let(onChange) }, spec, modifier)
}

@Composable
fun NrInlineField(value: TextFieldValue, onChange: (TextFieldValue) -> Unit, spec: NrInlineFieldSpec,
    modifier: Modifier = Modifier) {
    val oneLine = spec.kind == NrInlineKind.Search || spec.kind == NrInlineKind.Line
    val message = spec.kind as? NrInlineKind.Message
    val post = spec.kind as? NrInlineKind.Post
    val colors = materialAppearance().colors
    val style = inlineStyle(spec.kind, value.text.isEmpty())
    val alignment = if (oneLine || message != null) Alignment.CenterStart else Alignment.TopStart
    val maxLines = if (oneLine) 1 else message?.maxLines ?: Int.MAX_VALUE
    val labelled = modifier.semantics { contentDescription = spec.hint }
    val actions = spec.onSearch?.let { submit -> KeyboardActions(onSearch = { submit() }) } ?: KeyboardActions.Default

    BasicTextField(value, { onChange(it.within(spec.maxLength, value)) }, labelled,
        enabled = message?.enabled ?: true, singleLine = oneLine,
        onTextLayout = post?.layout ?: {},
        readOnly = post?.readOnly == true, visualTransformation = spec.transformation, maxLines = maxLines,
        cursorBrush = SolidColor(colors.accentInk),
        textStyle = style.copy(color = colors.ink), keyboardActions = actions,
        keyboardOptions = spec.kind.keyboardOptions(), decorationBox = { inner ->
            Box(contentAlignment = alignment) {
                if (value.text.isEmpty()) {
                    Box(Modifier.clearAndSetSemantics {}) {
                        NrText(NrTextRole.Inherit, spec.hint, options = NrTextOptions(colors.inkMuted, style = style))
                    }
                }

                inner()
            }
        })
}

@Composable
private fun inlineStyle(kind: NrInlineKind, empty: Boolean): TextStyle {
    val type = MaterialTheme.typography

    return when {
        kind is NrInlineKind.Message && kind.compact -> type.bodyMedium
        kind == NrInlineKind.Line -> type.post
        kind !is NrInlineKind.Post -> type.bodyLarge
        kind.full -> type.postWords
        empty -> type.post
        else -> type.postFocus
    }
}

private fun NrInlineKind.keyboardOptions() = when (this) {
    NrInlineKind.Search -> KeyboardOptions(imeAction = ImeAction.Search)
    NrInlineKind.Line -> KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done)
    NrInlineKind.Notes, is NrInlineKind.Post, is NrInlineKind.Message ->
        KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
}
