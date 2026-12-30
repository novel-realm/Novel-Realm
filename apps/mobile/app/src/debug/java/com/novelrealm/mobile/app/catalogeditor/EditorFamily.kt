package com.novelrealm.mobile.app.catalogeditor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import com.novelrealm.mobile.app.catalog.CatalogFamily
import com.novelrealm.mobile.core.designsystem.bounding.NrBounding
import com.novelrealm.mobile.core.designsystem.bounding.nrBounding
import com.novelrealm.mobile.core.designsystem.bounding.nrCentreGuide
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrPairedPill
import com.novelrealm.mobile.core.designsystem.button.NrPillButton
import com.novelrealm.mobile.core.designsystem.button.NrPillPair
import com.novelrealm.mobile.core.designsystem.button.NrPillSize
import com.novelrealm.mobile.core.designsystem.button.NrPillSpec
import com.novelrealm.mobile.core.designsystem.button.NrPillStyle
import com.novelrealm.mobile.core.designsystem.editor.NrEditorGeometry
import com.novelrealm.mobile.core.designsystem.editor.NrToolDock
import com.novelrealm.mobile.core.designsystem.editor.NrToolItem
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrDarkRoom
import com.novelrealm.mobile.core.designsystem.toolpanel.NrHistory
import com.novelrealm.mobile.core.designsystem.toolpanel.NrHistoryPair

private val Tools = listOf(NrToolItem("Style", Icons.Outlined.Style), NrToolItem("Fond", Icons.Outlined.Image),
    NrToolItem("Texte", Icons.Outlined.TextFields), NrToolItem("Signature", Icons.Outlined.Badge),
    NrToolItem("Format", Icons.Outlined.AspectRatio))
private const val TEXT = 2

/** Where the words of the sample card stand, as shares of it. */
private const val SIDE = 0.08f
private const val TOP = 0.24f
private const val FOOT = 0.68f

/** The pieces of a card editor, laid as the editor lays them. */
internal val EditorFamily = CatalogFamily("Éditeur de carte", "editor", page = { EditorPage(it) })

@Composable
private fun EditorPage(onBack: () -> Unit) {
    var tool by rememberSaveable { mutableIntStateOf(TEXT) }
    var finished by rememberSaveable { mutableStateOf(false) }

    NrDarkRoom(Modifier.fillMaxSize()) {
        if (finished) {
            FinishedCard { finished = false }

            return@NrDarkRoom
        }

        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            EditorBar(onBack) { finished = true }
            EditorCanvas(Modifier.weight(1f).padding(horizontal = NrSpace.xl))
            Column(Modifier.padding(top = NrSpace.md).height(NrEditorGeometry.panelHeight),
                Arrangement.spacedBy(NrEditorGeometry.rowGap)) { EditorPanel(tool) }
            NrToolDock(Tools, tool, { tool = it }, Modifier.padding(horizontal = NrSpace.xs))
        }
    }
}

@Composable
private fun ColumnScope.EditorPanel(tool: Int) = when (tool) {
    0 -> StylePanel()
    1 -> GroundPanel()
    TEXT -> TextPanel()
    TEXT + 1 -> SignaturePanel()
    else -> FormatPanel()
}

@Composable
private fun EditorBar(onBack: () -> Unit, onSave: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(1) }

    Row(Modifier.fillMaxWidth().height(NrSize.row).padding(start = NrSpace.xs, end = NrSpace.md),
        verticalAlignment = Alignment.CenterVertically) {
        NrIconButton(NrIconButtonSpec("Fermer", Icons.Outlined.Close), onBack)
        Box(Modifier.weight(1f), Alignment.Center) {
            NrHistoryPair(NrHistory(step > 0, step < 2), { step -= 1 }, { step += 1 })
        }

        NrPillButton(NrPillSpec("Enregistrer", NrPillStyle.Accent, size = NrPillSize.Bar), onSave)
    }
}

/** The card alone, once saved, with what can be done with it. */
@Composable
private fun FinishedCard(onClose: () -> Unit) {
    val novel = NrPillSpec("Ouvrir le roman", NrPillStyle.Glass, size = NrPillSize.Bar,
        icon = Icons.AutoMirrored.Outlined.MenuBook)
    val share = NrPillSpec("Partager", NrPillStyle.Glass, size = NrPillSize.Action, icon = Icons.Outlined.Share)
    val download = NrPillSpec("Télécharger", NrPillStyle.Accent, size = NrPillSize.Action,
        icon = Icons.Outlined.Download)

    Column(Modifier.fillMaxSize().systemBarsPadding().padding(NrSpace.lg), Arrangement.spacedBy(NrSpace.lg)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NrIconButton(NrIconButtonSpec("Fermer", Icons.Outlined.Close), onClose)
            Box(Modifier.weight(1f), Alignment.CenterEnd) { NrPillButton(novel, {}) }
        }

        Box(Modifier.weight(1f).fillMaxWidth().background(EditorSample.Ground, NrShape.editorPreview))
        NrPillPair(NrPairedPill(share) {}, NrPairedPill(download) {})
    }
}

/** An empty card whose words are held: the ring, its handle and the guide line. */
@Composable
private fun EditorCanvas(modifier: Modifier = Modifier) {
    var width by rememberSaveable { mutableIntStateOf(0) }
    var height by rememberSaveable { mutableIntStateOf(0) }

    Box(modifier.fillMaxSize().onSizeChanged {
        width = it.width
        height = it.height
    }.nrCentreGuide { true }.nrBounding {
        NrBounding(Rect(Offset(width * SIDE, height * TOP), Offset(width * (1 - SIDE), height * FOOT)), sizable = true)
    }.background(EditorSample.Ground, NrShape.editorPreview))
}
