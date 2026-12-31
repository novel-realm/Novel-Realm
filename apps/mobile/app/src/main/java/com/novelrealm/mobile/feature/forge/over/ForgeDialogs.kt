package com.novelrealm.mobile.feature.forge.over

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.sp
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.prints.styles.CardStyles
import com.novelrealm.mobile.core.data.card.recipe.CardText
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonKind
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.dialog.NrWritingDialog
import com.novelrealm.mobile.core.designsystem.dialog.NrWritingFrame
import com.novelrealm.mobile.core.designsystem.editor.NrEditorGeometry
import com.novelrealm.mobile.core.designsystem.field.NrFieldEvents
import com.novelrealm.mobile.core.designsystem.field.NrFieldKind
import com.novelrealm.mobile.core.designsystem.field.NrFieldModel
import com.novelrealm.mobile.core.designsystem.field.NrTextField
import com.novelrealm.mobile.core.designsystem.field.within
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.tile.NrTileSize
import com.novelrealm.mobile.feature.forge.edit.WordEdit
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import com.novelrealm.mobile.feature.forge.editor.StyleCommand
import com.novelrealm.mobile.feature.forge.tile.ForgeStyle
import com.novelrealm.mobile.feature.forge.tile.StyleDesk
import com.novelrealm.mobile.feature.forge.tile.StylePicture

private val NAME_SIDE = NrSpace.xl + NrSpace.md
private val SENTENCE_SIDE = NrSpace.xxl

@Composable
internal fun RenameDialog(id: String, desk: StyleDesk, onDismiss: () -> Unit) {
    val style = desk.state.shelf.styles.find { it.id == id }

    if (style == null) {
        if (desk.state.work != null) LaunchedEffect(id) { onDismiss() }

        return
    }

    var name by rememberSaveable(id, stateSaver = TextFieldValue.Saver) { mutableStateOf(style.name.atEnd()) }

    val rename = {
        desk.onAction(ForgeAction.Style(StyleCommand.Rename(id, name.text)))
        onDismiss()
    }.takeIf { name.text.isNotBlank() }

    ForgeDialog(NrWritingFrame(stringResource(R.string.forge_style_rename_label), NAME_SIDE), onDismiss, rename) {
        Row(horizontalArrangement = Arrangement.spacedBy(NrSpace.lg), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(NrTileSize.styleInDialog).clip(NrShape.medium)) {
                StylePicture(ForgeStyle.of(style), NrTileSize.styleInDialog, desk.state)
            }

            NrTextField(NrFieldModel(name, stringResource(R.string.forge_style_name_label), imeAction = ImeAction.Done,
                clearable = false, sentences = true),
                NrFieldEvents({ name = it.within(CardStyles.NAME_LIMIT, name) },
                    KeyboardActions(onDone = { rename?.invoke() })), Modifier.focused())
        }
    }
}

@Composable
internal fun CorrectionDialog(state: ForgeUiState, onAction: (ForgeAction) -> Unit, onDismiss: () -> Unit) {
    val words = state.recipe?.words ?: return
    val fonts = state.stage.card?.pictures?.fonts ?: return

    var text by rememberSaveable(state.passage, stateSaver = TextFieldValue.Saver) {
        mutableStateOf((words.rewrite ?: state.passage.original).atEnd())
    }

    val book = remember(fonts) { FontFamily(fonts.page) }
    val name = stringResource(R.string.forge_phrase_field_description)
    val frame = NrWritingFrame(stringResource(R.string.forge_phrase_correct_title), SENTENCE_SIDE)

    val correct = {
        onAction(ForgeAction.Edit(WordEdit.Correct(text.text)))
        onDismiss()
    }.takeIf { text.text.isNotBlank() }

    ForgeDialog(frame, onDismiss, correct) {
        ProvideTextStyle(LocalTextStyle.current.copy(fontFamily = book, fontSize = NrEditorGeometry.correctionSize,
            lineHeight = NrEditorGeometry.correctionLine, letterSpacing = 0.sp)) {
            NrTextField(NrFieldModel(text, "", NrFieldKind.Multiline, clearable = false),
                NrFieldEvents({ text = it.within(CardText.MAX_LENGTH, text) }),
                Modifier.focused().height(NrEditorGeometry.correctionHeight).semantics { contentDescription = name })
        }
    }
}

@Composable
private fun ForgeDialog(frame: NrWritingFrame, onDismiss: () -> Unit, onConfirm: (() -> Unit)?,
    content: @Composable () -> Unit) {
    val status = if (onConfirm == null) NrButtonStatus.Disabled else NrButtonStatus.Ready

    NrWritingDialog(frame, onDismiss) {
        content()
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(NrSpace.sm, Alignment.End)) {
            NrButton(NrButtonSpec(stringResource(R.string.common_cancel), NrButtonKind.Text), onDismiss)
            NrButton(NrButtonSpec(stringResource(R.string.forge_dialog_confirm_label), NrButtonKind.Primary, status),
                { onConfirm?.invoke() })
        }
    }
}

@Composable
private fun Modifier.focused(): Modifier {
    val focus = remember { FocusRequester() }

    SideEffect(Unit) { focus.requestFocus() }

    return focusRequester(focus)
}

private fun String.atEnd() = TextFieldValue(this, TextRange(length))
