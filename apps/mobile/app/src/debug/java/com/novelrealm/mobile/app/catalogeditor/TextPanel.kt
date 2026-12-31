package com.novelrealm.mobile.app.catalogeditor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import com.novelrealm.mobile.core.designsystem.chip.NrTogglePill
import com.novelrealm.mobile.core.designsystem.chip.NrToolChips
import com.novelrealm.mobile.core.designsystem.chip.NrToolToggles
import com.novelrealm.mobile.core.designsystem.choice.NrChoice
import com.novelrealm.mobile.core.designsystem.choice.NrChoiceGroup
import com.novelrealm.mobile.core.designsystem.palette.NrColorRow
import com.novelrealm.mobile.core.designsystem.palette.NrColorRowSpec
import com.novelrealm.mobile.core.designsystem.slider.NrSliderSpec
import com.novelrealm.mobile.core.designsystem.slider.NrToolSlider
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.tile.NrFontTile
import com.novelrealm.mobile.core.designsystem.tile.NrFontTiles
import com.novelrealm.mobile.core.designsystem.tile.NrTile
import com.novelrealm.mobile.core.designsystem.tile.NrTileEvents
import com.novelrealm.mobile.core.designsystem.tile.NrTileRow
import com.novelrealm.mobile.core.designsystem.tile.NrTileRowLayout
import com.novelrealm.mobile.core.designsystem.tile.NrTileRowSpec
import com.novelrealm.mobile.core.designsystem.tile.NrTileSize
import com.novelrealm.mobile.core.designsystem.tile.NrTileSpec
import com.novelrealm.mobile.core.designsystem.field.NrInlineFieldSpec
import com.novelrealm.mobile.core.designsystem.field.NrInlineKind
import com.novelrealm.mobile.core.designsystem.toolpanel.NrHelpLine
import com.novelrealm.mobile.core.designsystem.toolpanel.NrNoteField
import com.novelrealm.mobile.core.designsystem.toolpanel.NrToolSegments
import com.novelrealm.mobile.core.designsystem.toolpanel.NrToolSwitches
import kotlin.math.roundToInt

private const val PERCENT = 100
private const val AUTO = 0.5f
private val Pages = listOf("Police", "Couleur", "Taille et place", "Marquer", "Décor").map { NrChoice(it, it) }
private val Sides = listOf("Gauche", "Centre", "Droite", "Large").map { NrChoice(it, it) }
private val Heights = listOf("Haut", "Milieu", "Bas").map { NrChoice(it, it) }
private val Shapes = listOf("Portrait" to NrTileSize.portrait, "Carré" to NrTileSize.square,
    "Story" to NrTileSize.story)

@Composable
internal fun TextPanel() {
    var page by rememberSaveable { mutableStateOf("Couleur") }

    NrToolChips(NrChoiceGroup(Pages, page), { page = it })

    when (page) {
        "Police" -> FontPage()
        "Couleur" -> {
            var color by rememberSaveable { mutableIntStateOf(0) }

            NrColorRow(NrColorRowSpec("Lettres", EditorSample.colors, color), { color = it }, {})
        }
        "Taille et place" -> SizePage()
        else -> NrHelpLine("Touchez les mots à marquer")
    }
}

@Composable
private fun FontPage() {
    val type = MaterialTheme.typography.titleLarge
    val fonts = remember(type) {
        listOf(FontFamily.Serif, FontFamily.SansSerif, FontFamily.Monospace, FontFamily.Cursive).flatMap { family ->
            listOf("Lecture", "Affiche noire").map { NrFontTile(it, type.copy(fontFamily = family)) }
        }
    }

    var chosen by rememberSaveable { mutableIntStateOf(0) }
    var letters by remember {
        mutableStateOf(listOf("Gras", "Italique", "Majuscules").map { NrTogglePill(it, false) })
    }

    NrFontTiles(fonts, chosen, { chosen = it })
    NrToolSwitches(letters, { index ->
        letters = letters.mapIndexed { at, pill -> if (at == index) pill.copy(on = !pill.on) else pill }
    }, Modifier.padding(horizontal = NrSpace.lg))
}

@Composable
private fun SizePage() {
    var size by rememberSaveable { mutableFloatStateOf(AUTO) }
    var side by rememberSaveable { mutableStateOf("Gauche") }
    var height by rememberSaveable { mutableStateOf("Milieu") }

    val reads = if (size == AUTO) "Auto" else (size * PERCENT).roundToInt().toString()

    Column(verticalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
        NrToolSlider(NrSliderSpec("Taille", reads, size), { size = it })
        NrToolSegments(NrChoiceGroup(Sides, side), { side = it }, Modifier.padding(horizontal = NrSpace.lg))
        NrToolSegments(NrChoiceGroup(Heights, height), { height = it }, Modifier.padding(horizontal = NrSpace.lg))
    }
}

@Composable
internal fun SignaturePanel() {
    var note by rememberSaveable { mutableStateOf("") }
    var lines by remember {
        mutableStateOf(listOf("Titre", "Chapitre", "Auteur", "Votre nom").mapIndexed { at, name ->
            NrTogglePill(name, at < 2)
        })
    }

    NrToolToggles(lines, { index ->
        lines = lines.mapIndexed { at, pill -> if (at == index) pill.copy(on = !pill.on) else pill }
    })

    val field = NrInlineFieldSpec("Votre mot sur la carte, si vous voulez", NrInlineKind.Line)

    NrNoteField(note, { note = it }, field, Modifier.padding(horizontal = NrSpace.lg))
}

@Composable
internal fun FormatPanel() {
    var chosen by rememberSaveable { mutableStateOf("Portrait") }
    val row = remember { NrTileRowSpec(Shapes, { it.first }, NrTileRowLayout.Shapes) }

    NrTileRow(row) { (name, size), place ->
        NrTile(NrTileSpec(name, size, name == chosen), NrTileEvents({ chosen = name }), place)
    }
}
