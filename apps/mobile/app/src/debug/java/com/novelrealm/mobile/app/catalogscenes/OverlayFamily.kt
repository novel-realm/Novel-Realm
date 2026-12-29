package com.novelrealm.mobile.app.catalogscenes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.novelrealm.mobile.app.catalog.CatalogFamily
import com.novelrealm.mobile.app.catalog.CatalogLink
import com.novelrealm.mobile.app.catalog.CatalogSheetHost
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.frame.NrFrame
import com.novelrealm.mobile.core.designsystem.frame.NrScreen
import com.novelrealm.mobile.core.designsystem.frame.NrSheetHeight
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.frame.nrImmersiveBarPadding
import com.novelrealm.mobile.core.designsystem.motion.NrBarEdge
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance

private const val SAMPLE_DAYS = 12

internal val OverlayFamily = CatalogFamily("Cadres d’écran") {
    val appearance = this

    var active by rememberSaveable { mutableStateOf<String?>(null) }

    Column(Modifier.padding(NrSpace.lg), verticalArrangement = Arrangement.spacedBy(NrSpace.md)) {
        listOf("Onglet", "Détail", "Lecture immersive",
            "Feuille").forEach { label -> CatalogLink(label) { active = label } }
    }

    active?.let { label ->
        val close = { active = null }

        if (label == "Feuille") {
            CatalogSheetHost(close) { appearance.FrameExample(label, close) }
        } else {
            Dialog(onDismissRequest = close,
                properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
                appearance.FrameExample(label, close)
            }
        }
    }
}

@Composable
private fun NrAppearance.FrameExample(label: String, close: () -> Unit) {
    val appearance = this

    var chrome by rememberSaveable { mutableStateOf(true) }
    val bar = NrTopBarSpec("Historique", actions = { NrIconButton(NrIconButtonSpec("Fermer",
        Icons.Outlined.Close), close, owner = appearance) })
    val frame = when (label) {
        "Onglet" -> NrFrame.Tab(bar)
        "Détail" -> NrFrame.Detail(NrTopBarSpec("Détail du chapitre", close))
        "Feuille" -> NrFrame.Sheet("Lectures récentes", close, NrSheetHeight.Partial)
        else -> NrFrame.Immersive(MaterialTheme.colorScheme.background, chrome,
            topBar = { NrIconButton(NrIconButtonSpec("Quitter la lecture", Icons.Outlined.Close), close,
                Modifier.nrImmersiveBarPadding(NrBarEdge.Top), owner = appearance) })
    }

    NrScreen(frame) { padding ->
        LazyColumn(contentPadding = padding, modifier = Modifier.fillMaxWidth().padding(horizontal = NrSpace.lg),
            verticalArrangement = Arrangement.spacedBy(NrSpace.lg)) {
            if (frame is NrFrame.Immersive) {
                item { NrButton(NrButtonSpec(if (chrome) "Masquer les commandes" else "Afficher les commandes"),
                    { chrome = !chrome }, Modifier.padding(top = NrSpace.hero), owner = appearance) }
            }

            items(SAMPLE_DAYS) { HistoryScene(owner = appearance) }
        }
    }
}
