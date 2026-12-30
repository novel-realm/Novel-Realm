package com.novelrealm.mobile.core.designsystem.field

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Duration
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

@Composable
fun NrTextField(field: NrFieldModel, events: NrFieldEvents, modifier: Modifier = Modifier, owner: NrAppearance =
    materialAppearance()) {
    val motion = owner.motion
    val colors = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    var revealed by remember(field.kind) { mutableStateOf(false) }
    val password = field.kind == NrFieldKind.Password
    val border by animateColorAsState(if (field.error == null) colors.outline else colors.error,
        motion.effect(Duration.fast), label = "field border")
    val adornment = field.enabled && !field.readOnly && (password || field.canClear)

    OutlinedTextField(
        value = field.value, onValueChange = events.onChange,
        modifier = modifier.fillMaxWidth().focusRequester(focus).semantics {
            field.autofill?.let { contentType = it }
            field.error?.let { error(it) }
        },
        enabled = field.enabled, readOnly = field.readOnly, singleLine = field.kind != NrFieldKind.Multiline,
        minLines = field.lines.first, maxLines = field.lines.last,
        label = field.label.ifEmpty { null }?.let { { Text(it) } }, isError = field.error != null,
        supportingText = field.supportingText(),
        visualTransformation = if (password && !revealed) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = field.keyboardOptions, keyboardActions = events.keyboardActions, shape = NrShape.medium,
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = colors.primary,
            unfocusedBorderColor = border, errorBorderColor = border, errorSupportingTextColor = colors.error),
        trailingIcon = if (!adornment) null else ({
            owner.FieldButtons(field, revealed, onClear = {
                events.onChange(TextFieldValue())
                focus.requestFocus()
            }, onTogglePassword = { revealed = !revealed })
        }),
    )
}

private fun NrFieldModel.supportingText(): (@Composable () -> Unit)? {
    val message = error ?: help ?: return null
    val status = if (error == null) Modifier else Modifier.semantics { liveRegion = LiveRegionMode.Polite }

    return { Text(message, status) }
}

@Composable
private fun NrAppearance.FieldButtons(field: NrFieldModel, revealed: Boolean, onClear: () -> Unit,
    onTogglePassword: () -> Unit) {
    val appearance = this

    Row {
        if (field.canClear) {
            NrIconButton(NrIconButtonSpec(stringResource(R.string.kit_field_clear_description), Icons.Outlined.Close),
                onClear, owner = appearance)
        }

        if (field.kind == NrFieldKind.Password) {
            val icon = if (revealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility
            val label = stringResource(if (revealed) R.string.kit_field_hide_password_description
            else R.string.kit_field_show_password_description)
            NrIconButton(NrIconButtonSpec(label, icon), onTogglePassword, owner = appearance)
        }
    }
}

@Composable
fun NrSearchField(query: TextFieldValue, events: NrSearchEvents, modifier: Modifier = Modifier,
    state: NrSearchOptions = NrSearchOptions()) =
    materialAppearance().NrSearchField(query, events, modifier, state)

@Composable
fun NrAppearance.NrSearchField(query: TextFieldValue, events: NrSearchEvents, modifier: Modifier = Modifier,
    state: NrSearchOptions = NrSearchOptions()) {
    val appearance = this

    val colors = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    val options = NrFieldModel(query, events.label, imeAction = ImeAction.Search).keyboardOptions
    val actions = events.onSearch?.let { KeyboardActions(onSearch = { it() }) } ?: KeyboardActions.Default

    TextField(
        value = query, onValueChange = events.onChange,
        modifier = modifier.fillMaxWidth().focusRequester(focus).semantics {
            contentDescription = events.label
            state.error?.let { error(it) }
        },
        enabled = state.enabled, readOnly = state.readOnly, isError = state.error != null,
        supportingText = state.error?.let { { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) } },
        placeholder = {
            Text(events.label, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.bodyMedium)
        },
        leadingIcon = { appearance.SearchLeading(events.onClose, state.enabled) },
        trailingIcon = if (query.text.isEmpty() || !state.editable) null else ({
            NrIconButton(
                NrIconButtonSpec(stringResource(R.string.kit_search_clear_query_description), Icons.Outlined.Close), {
                events.onChange(TextFieldValue())
                focus.requestFocus()
            }, owner = appearance)
        }),
        singleLine = true, keyboardOptions = options, keyboardActions = actions,
        shape = if (state.pill) NrShape.pill else NrShape.medium,
        colors = TextFieldDefaults.colors(focusedContainerColor = colors.surfaceVariant,
            unfocusedContainerColor = colors.surfaceVariant, cursorColor = colors.primary,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            errorContainerColor = colors.surfaceVariant, errorSupportingTextColor = colors.error,
            focusedPlaceholderColor = colors.onSurfaceVariant, unfocusedPlaceholderColor = colors.onSurfaceVariant),
    )
}

@Composable
private fun NrAppearance.SearchLeading(close: (() -> Unit)?, enabled: Boolean) {
    if (close == null) Icon(Icons.Outlined.Search, null) else {
        val status = if (enabled) NrButtonStatus.Ready else NrButtonStatus.Disabled
        val button = NrIconButtonSpec(stringResource(R.string.kit_search_exit_description),
            Icons.AutoMirrored.Outlined.ArrowBack, state = status)
        NrIconButton(button, close, owner = this@SearchLeading)
    }
}
