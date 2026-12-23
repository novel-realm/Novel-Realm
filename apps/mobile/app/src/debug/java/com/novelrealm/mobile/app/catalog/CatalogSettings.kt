package com.novelrealm.mobile.app.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.constrainHeight
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonKind
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.frame.NrFrame
import com.novelrealm.mobile.core.designsystem.frame.NrScreen
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

internal data class CatalogOptions(val dark: Boolean, val motion: NrMotion?, val compact: Boolean)

internal data class CatalogChanges(
    val theme: (Boolean) -> Unit,
    val motion: (NrMotion?) -> Unit,
    val width: (Boolean) -> Unit,
)

@Composable
internal fun NrAppearance.CatalogSettings(options: CatalogOptions, changes: CatalogChanges, onClose: () -> Unit) {
    CatalogSheetHost(onClose) {
        NrScreen(NrFrame.Sheet("Réglages du catalogue", onClose)) { padding ->
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(padding)
                    .padding(vertical = NrSpace.lg),
                verticalArrangement = Arrangement.spacedBy(NrSpace.md),
            ) {
                CatalogChoices("Thème", listOf("Clair", "Sombre"),
                    if (options.dark) 1 else 0) { changes.theme(it == 1) }
                val motions = listOf(null, NrMotion.Full, NrMotion.Reduced, NrMotion.Instant)
                CatalogChoices("Mouvement", listOf("Système", "Complet", "Réduit", "Aucun"),
                    motions.indexOf(options.motion)) {
                    changes.motion(motions[it])
                }

                CatalogChoices("Largeur", listOf("Fenêtre", "320 dp"),
                    if (options.compact) 1 else 0) { changes.width(it == 1) }
            }
        }
    }
}

@Composable
internal fun CatalogChoices(title: String, names: List<String>, selected: Int, onSelect: (Int) -> Unit) =
    materialAppearance().CatalogChoices(title, names, selected, onSelect)

@Composable
internal fun NrAppearance.CatalogChoices(title: String, names: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    NrText(NrTextRole.Section, title)
    Layout(
        content = {
            names.forEachIndexed { index, label -> this@CatalogChoices.ChoiceButton(label, index == selected,
                { onSelect(index) }) }
        },
        modifier = Modifier.fillMaxWidth().selectableGroup(),
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val choices = measurables.map { it.measure(loose) }
        val gap = NrSpace.xs.roundToPx()
        var x = 0
        var y = 0
        var lineHeight = 0
        val positions = choices.map { choice ->
            if (x > 0 && x + choice.width > constraints.maxWidth) {
                x = 0
                y += lineHeight + gap
                lineHeight = 0
            }

            val origin = IntOffset(x, y)
            x += choice.width + gap
            lineHeight = maxOf(lineHeight, choice.height)
            origin
        }

        layout(constraints.maxWidth, constraints.constrainHeight(y + lineHeight)) {
            choices.forEachIndexed { index, choice -> choice.placeRelative(positions[index]) }
        }
    }
}

@Composable
private fun NrAppearance.ChoiceButton(label: String, active: Boolean, onSelect: () -> Unit, modifier: Modifier =
    Modifier) {
    val kind = if (active) NrButtonKind.Tonal else NrButtonKind.Text
    val spec = NrButtonSpec(label, kind, icon = if (active) Icons.Outlined.Check else null)

    NrButton(spec, onSelect, modifier.semantics { selected = active }, owner = this@ChoiceButton)
}
