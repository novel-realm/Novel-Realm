package com.novelrealm.mobile.app.catalogeditor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.novelrealm.mobile.core.designsystem.focusmenu.NrFocusCard
import com.novelrealm.mobile.core.designsystem.focusmenu.NrFocusCardSpec
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec
import com.novelrealm.mobile.core.designsystem.tile.NrTile
import com.novelrealm.mobile.core.designsystem.tile.NrTileEvents
import com.novelrealm.mobile.core.designsystem.tile.NrTileIcon
import com.novelrealm.mobile.core.designsystem.tile.NrTileMark
import com.novelrealm.mobile.core.designsystem.tile.NrTileRow
import com.novelrealm.mobile.core.designsystem.tile.NrTileRowLayout
import com.novelrealm.mobile.core.designsystem.tile.NrTileRowSpec
import com.novelrealm.mobile.core.designsystem.tile.NrTileSize
import com.novelrealm.mobile.core.designsystem.tile.NrTileSpec

private val Styles = listOf("Mélanger", "Affiche", "Ciel", "Encre", "Relique", "Nuit", "Tout voir")
private val Tools = mapOf(Styles.first() to NrTileIcon(Icons.Filled.Casino, highlighted = true),
    Styles.last() to NrTileIcon(Icons.Outlined.GridView))
private val Actions = listOf(NrMenuItemSpec("Renommer", {}, Icons.Filled.Edit),
    NrMenuItemSpec("Toujours commencer avec", {}, Icons.Filled.Star),
    NrMenuItemSpec("Supprimer", {}, Icons.Outlined.Delete, destructive = true))

/** The first tab: the styles of a card, with a tile that acts at each end and a long press on each style. */
@Composable
internal fun StylePanel() {
    var chosen by rememberSaveable { mutableStateOf("Affiche") }
    var held by rememberSaveable { mutableStateOf(chosen) }
    var open by rememberSaveable { mutableStateOf(false) }
    val row = remember { NrTileRowSpec(Styles, { it }, NrTileRowLayout.Styles) }

    NrTileRow(row) { style, place ->
        val tool = Tools[style]

        if (tool == null) {
            val mark = NrTileMark.First.takeIf { style == "Ciel" }
            val events = NrTileEvents({ chosen = style }, {
                held = style
                open = true
            }, "Afficher les actions")

            NrTile(NrTileSpec(style, NrTileSize.style, style == chosen, mark = mark), events, place) {
                Swatch(Styles.indexOf(style))
            }
        } else {
            NrTile(NrTileSpec(style, NrTileSize.styleAction, icon = tool), NrTileEvents({}), place)
        }
    }

    NrFocusCard(NrFocusCardSpec(open, held, Actions), { open = false }) {
        Box(Modifier.size(NrTileSize.styleInMenu)) { Swatch(Styles.indexOf(held)) }
    }
}
