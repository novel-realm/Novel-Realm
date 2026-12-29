package com.novelrealm.mobile.app.catalogexamples

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.app.catalog.CatalogFamily
import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.core.designsystem.actionpill.NrActionPill
import com.novelrealm.mobile.core.designsystem.actionpill.NrPillItem
import com.novelrealm.mobile.core.designsystem.badge.NrBadgedIconButton
import com.novelrealm.mobile.core.designsystem.badge.NrBadgedIconSpec
import com.novelrealm.mobile.core.designsystem.button.FloatingButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonKind
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.button.NrFloatingButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrIconKind
import com.novelrealm.mobile.core.designsystem.button.NrPillButton
import com.novelrealm.mobile.core.designsystem.button.NrPillSize
import com.novelrealm.mobile.core.designsystem.button.NrPillSpec
import com.novelrealm.mobile.core.designsystem.button.NrPillStyle
import com.novelrealm.mobile.core.designsystem.button.NrToolButton
import com.novelrealm.mobile.core.designsystem.button.NrToolSpec
import com.novelrealm.mobile.core.designsystem.dialog.NrDialog
import com.novelrealm.mobile.core.designsystem.dialog.NrDiscardDialog
import com.novelrealm.mobile.core.designsystem.field.NrBudgetSpec
import com.novelrealm.mobile.core.designsystem.field.NrCharacterRing
import com.novelrealm.mobile.core.designsystem.field.NrInlineField
import com.novelrealm.mobile.core.designsystem.field.NrInlineFieldSpec
import com.novelrealm.mobile.core.designsystem.field.NrInlineKind
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole

private val NarrowRoom = 240.dp

internal val ActionFamily = CatalogFamily("Boutons") {
    val appearance = this

    var saved by rememberSaveable { mutableStateOf(false) }
    var state by rememberSaveable { mutableStateOf(NrButtonStatus.Ready) }
    val toggle = { saved = !saved }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(NrSpace.lg),
        verticalArrangement = Arrangement.spacedBy(NrSpace.md)) {
        CatalogButtonState(state) { state = it }
        NrButton(NrButtonSpec("Reprendre la lecture", state = state, icon = Icons.Outlined.PlayArrow), toggle, owner =
            appearance)
        NrButton(NrButtonSpec("Ajouter à la bibliothèque", NrButtonKind.Secondary, state), toggle, owner = appearance)
        NrButton(NrButtonSpec("Enregistrer le passage", NrButtonKind.Tonal, state), toggle, owner = appearance)
        NrButton(NrButtonSpec("Voir le chapitre", NrButtonKind.Text, state), toggle, owner = appearance)
        NrButton(NrButtonSpec("Retirer de l’historique", NrButtonKind.Destructive, state,
            Icons.Outlined.DeleteOutline), toggle, owner = appearance)
        NrText(NrTextRole.Section, "Actions compactes")
        Row {
            NrIconButton(NrIconButtonSpec("Marquer le passage",
                if (saved) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                state = state, checked = saved), toggle, owner = appearance)
            NrIconButton(NrIconButtonSpec("Reprendre", Icons.Outlined.PlayArrow, NrIconKind.Tonal, state), toggle,
                owner = appearance)
            NrIconButton(NrIconButtonSpec("Retirer", Icons.Outlined.DeleteOutline, NrIconKind.Danger, state), toggle,
                owner = appearance)
        }

        PassageActions(enabled = state == NrButtonStatus.Ready, toggle)
        SocialActions()
        EditorActions()
    }
}

/** The same actions in the room they ask for, then in a narrower one. */
@Composable
private fun PassageActions(enabled: Boolean, onAction: () -> Unit) {
    val actions = listOf(
        NrPillItem("Citer", Icons.Rounded.FormatQuote, onAction, enabled, highlighted = true),
        NrPillItem("Commenter", Icons.Outlined.ChatBubbleOutline, onAction),
        NrPillItem("Copier", Icons.Outlined.ContentCopy, onAction),
    )

    Column(verticalArrangement = Arrangement.spacedBy(NrSpace.md)) {
        NrText(NrTextRole.Section, "Actions sur un passage")
        NrActionPill(actions)
        NrActionPill(actions, Modifier.widthIn(max = NarrowRoom))
    }
}

@Composable
private fun SocialActions() {
    var unread by rememberSaveable { mutableStateOf(true) }
    var writing by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable { mutableStateOf("") }
    val label = if (unread) "12 notifications non lues" else "Notifications"

    Column(verticalArrangement = Arrangement.spacedBy(NrSpace.md)) {
        NrText(NrTextRole.Section, "Actions du fil")
        Row(horizontalArrangement = Arrangement.spacedBy(NrSpace.lg)) {
            NrBadgedIconButton(NrBadgedIconSpec(Icons.Outlined.Notifications, label, "9+".takeIf { unread }),
                { unread = !unread })
            NrFloatingButton(FloatingButtonSpec("Écrire une publication", Icons.Outlined.Edit) { writing = true })
        }

        if (writing) {
            DraftDialog(draft, { draft = it }, { writing = false })
        }
    }
}

@Composable
private fun DraftDialog(saved: String, onSave: (String) -> Unit, onClose: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(saved) }
    var discarding by rememberSaveable { mutableStateOf(false) }
    val close: () -> Unit = {
        if (text == saved) onClose() else discarding = true
    }

    if (discarding) {
        NrDiscardDialog(onClose, { discarding = false })

        return
    }

    NrDialog("Nouvelle publication", close) {
        NrInlineField(text, { text = it }, NrInlineFieldSpec("Votre avis",
            NrInlineKind.Post(full = false, readOnly = false)), Modifier.fillMaxWidth())
        NrCharacterRing(NrBudgetSpec(text.length, PostDraft.MAX_TEXT))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
            NrButton(NrButtonSpec("Fermer", NrButtonKind.Text), close)
            NrPillButton(NrPillSpec("Garder le brouillon", enabled = text.length <= PostDraft.MAX_TEXT), {
                onSave(text)
                onClose()
            })
        }
    }
}

@Composable
private fun CatalogButtonState(selected: NrButtonStatus, change: (NrButtonStatus) -> Unit) {
    com.novelrealm.mobile.app.catalog.CatalogChoices("État", listOf("Prêt", "Désactivé", "En cours"),
        selected.ordinal) {
        change(NrButtonStatus.entries[it])
    }
}

@Composable
private fun EditorActions() {
    var marked by rememberSaveable { mutableStateOf(false) }
    val toggle = { marked = !marked }

    NrText(NrTextRole.Section, "Outils de rédaction")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
        NrToolButton(NrToolSpec("Marquer", Icons.Outlined.Bookmark, checked = marked), toggle)
        NrToolButton(NrToolSpec("Retirer", Icons.Outlined.DeleteOutline, enabled = marked), { marked = false })
        NrPillButton(NrPillSpec("Sur la carte", NrPillStyle.Overlay, size = NrPillSize.Dense), toggle)
    }
}
