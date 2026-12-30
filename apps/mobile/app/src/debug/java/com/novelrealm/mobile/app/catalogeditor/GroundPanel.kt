package com.novelrealm.mobile.app.catalogeditor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.novelrealm.mobile.core.designsystem.chip.NrToolChips
import com.novelrealm.mobile.core.designsystem.choice.NrChoice
import com.novelrealm.mobile.core.designsystem.choice.NrChoiceGroup
import com.novelrealm.mobile.core.designsystem.palette.NrColorPicker
import com.novelrealm.mobile.core.designsystem.palette.NrColorPickerEvents
import com.novelrealm.mobile.core.designsystem.palette.NrColorPickerSpec
import com.novelrealm.mobile.core.designsystem.palette.NrColorRow
import com.novelrealm.mobile.core.designsystem.palette.NrColorRowSpec
import com.novelrealm.mobile.core.designsystem.palette.NrHsv
import com.novelrealm.mobile.core.designsystem.slider.NrSliderSpec
import com.novelrealm.mobile.core.designsystem.slider.NrToolSlider
import com.novelrealm.mobile.core.designsystem.tile.NrTile
import com.novelrealm.mobile.core.designsystem.tile.NrTileEvents
import com.novelrealm.mobile.core.designsystem.tile.NrTileRow
import com.novelrealm.mobile.core.designsystem.tile.NrTileRowSpec
import com.novelrealm.mobile.core.designsystem.tile.NrTileSize
import com.novelrealm.mobile.core.designsystem.tile.NrTileSpec
import kotlin.math.roundToInt

private const val PERCENT = 100
private val Pages = listOf("Image", "Effet", "Couleur", "Matière", "Cadre").map { NrChoice(it, it) }
private val Effects = listOf("Aucun", "Flou", "Voile", "Grain", "Duo", "Encre", "Brume")

/** The second tab, with the row of colours and the free picker it opens. */
@Composable
internal fun GroundPanel() {
    var page by rememberSaveable { mutableStateOf("Couleur") }
    var picked by remember { mutableStateOf<NrHsv?>(null) }

    picked?.let { color ->
        NrColorPicker(NrColorPickerSpec("Couleur du fond", color, EditorSample.colors.drop(1).map { it.color }),
            NrColorPickerEvents({ picked = it }, {}, { picked = null }))

        return
    }

    NrToolChips(NrChoiceGroup(Pages, page), { page = it })

    if (page == "Couleur") {
        var color by rememberSaveable { mutableIntStateOf(1) }

        NrColorRow(NrColorRowSpec("Fond", EditorSample.colors, color), { color = it }, {
            picked = NrHsv.of(EditorSample.colors[color].color)
        })
    } else {
        EffectTiles()
    }
}

@Composable
private fun EffectTiles() {
    var chosen by rememberSaveable { mutableStateOf("Flou") }
    var strength by rememberSaveable { mutableFloatStateOf(0.4f) }
    val row = remember { NrTileRowSpec(Effects, { it }) }

    NrTileRow(row) { effect, place ->
        NrTile(NrTileSpec(effect, NrTileSize.choice, effect == chosen), NrTileEvents({ chosen = effect }), place) {
            Swatch(Effects.indexOf(effect))
        }
    }

    NrToolSlider(NrSliderSpec("Force", (strength * PERCENT).roundToInt().toString(), strength), { strength = it })
}

/** Stands for the picture of a tile. */
@Composable
internal fun Swatch(index: Int) =
    Box(Modifier.fillMaxSize().background(EditorSample.colors[index % EditorSample.colors.size].color))
