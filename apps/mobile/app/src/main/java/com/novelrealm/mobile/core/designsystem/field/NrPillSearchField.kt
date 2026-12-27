package com.novelrealm.mobile.core.designsystem.field

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.keyboard.FocusWhenResumed
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens
import com.novelrealm.mobile.core.designsystem.theme.materialDark

/**
 * A filled pill with a loupe and the field, a cross once something is typed, the search of a bar, a picker or a sheet.
 * The keyboard's search key runs [NrPillSearchSpec.onSearch] and puts the keyboard away, so that the results show
 * whole.
 */
@Composable
fun NrPillSearchField(value: TextFieldValue, onChange: (TextFieldValue) -> Unit, spec: NrPillSearchSpec,
    modifier: Modifier = Modifier) {
    PillFrame(spec, PillInput(value.text, { onChange(TextFieldValue()) }) { field, style, actions ->
        BasicTextField(value, onChange, field, textStyle = style, singleLine = true,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = actions,
            decorationBox = { inner -> Placeholder(value.text, spec.placeholder, style, inner) })
    }, modifier)
}

/** The same field over a plain [query], for a search whose caret nothing outside the field moves. */
@Composable
fun NrPillSearchField(query: String, onChange: (String) -> Unit, spec: NrPillSearchSpec,
    modifier: Modifier = Modifier) {
    val field = rememberDraftFieldState(query)

    NrPillSearchField(field.value, { field.edit(it)?.let(onChange) }, spec, modifier)
}

/**
 * What a pill search field says and does: its [placeholder]; a [mark] at its end, as the name of the source of the
 * results, or null for none; what the keyboard's search key does with the text; whether the field takes the focus
 * while it is empty once its screen is resumed; and what happens when it gains the focus.
 */
data class NrPillSearchSpec(
    val placeholder: String,
    val mark: String? = null,
    val onSearch: (String) -> Unit = {},
    val focusWhenEmpty: Boolean = false,
    val onFocus: () -> Unit = {},
    val inSheet: Boolean = false,
)

/** The text of the pill, how to clear it, and its field, given its modifier, its style and its keyboard actions. */
private class PillInput(val text: String, val onClear: () -> Unit,
    val field: @Composable RowScope.(Modifier, TextStyle, KeyboardActions) -> Unit)

@Composable
private fun PillFrame(spec: NrPillSearchSpec, input: PillInput, modifier: Modifier = Modifier) {
    val text = input.text
    val colors = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val style = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface)
    val actions = KeyboardActions(onSearch = {
        spec.onSearch(text)
        focusManager.clearFocus()
        keyboard?.hide()
    })

    Row(modifier.fillMaxWidth().pillSurface(spec.inSheet).padding(start = NrSpace.md + NrSpace.hair),
        horizontalArrangement = Arrangement.spacedBy(NrSpace.sm + NrSpace.hair),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Search, null, Modifier.size(NrSize.iconInline), colors.onSurfaceVariant)

        val field = Modifier.weight(1f).focusRequester(focus).onFocusChanged { if (it.isFocused) spec.onFocus() }
            .semantics { contentDescription = spec.placeholder }

        input.field(this, field, style, actions)

        spec.mark?.let { mark ->
            Text(mark, Modifier.clearAndSetSemantics {}, colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }

        if (text.isNotEmpty()) {
            NrIconButton(
                NrIconButtonSpec(stringResource(R.string.kit_search_clear_query_description), Icons.Outlined.Close), {
                input.onClear()
                focus.requestFocus()
            })
        } else {
            Box(Modifier.size(NrSpace.md))
        }
    }

    if (spec.focusWhenEmpty) FocusWhenResumed(focus, asked = remember { text.isEmpty() })
}

@Composable
private fun Placeholder(text: String, placeholder: String, style: TextStyle, inner: @Composable () -> Unit) {
    Box(contentAlignment = Alignment.CenterStart) {
        if (text.isEmpty()) {
            Text(placeholder, Modifier.clearAndSetSemantics {}, style = style,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        inner()
    }
}

@Composable
@ReadOnlyComposable
private fun Modifier.pillSurface(inSheet: Boolean): Modifier {
    val colors = MaterialTheme.colorScheme

    if (!inSheet) return heightIn(min = NrSize.touch - NrSpace.xs).clip(NrShape.pill).background(colors.surfaceVariant)

    val fill = if (materialDark()) colors.surfaceContainerHighest
        else colors.onSurface.copy(alpha = NrSharedTokens.Opacity.hover)

    return heightIn(min = NrSize.touch).clip(NrShape.medium).background(fill)
}
