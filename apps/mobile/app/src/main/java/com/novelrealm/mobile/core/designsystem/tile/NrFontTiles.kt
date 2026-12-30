package com.novelrealm.mobile.core.designsystem.tile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.reveal.revealedWhen
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole

private const val ROWS = 2
private val HEIGHT = 52.dp

/** Optical sizes for samples with different cap heights and widths. */
object NrFontSampleSize {
    val text = 20.sp
    val condensed = 22.sp
    val poster = 25.sp
    val display = 19.sp
    val technical = 18.sp
    val script = 30.sp
}

/** A typeface that a card can take: its name, written in itself. */
@Immutable
data class NrFontTile(val name: String, val style: TextStyle)

/** The typefaces of a card in two rows that scroll together; [chosen] is null when the text wears another one. */
@Composable
fun NrFontTiles(fonts: List<NrFontTile>, chosen: Int?, onChoose: (Int) -> Unit, modifier: Modifier = Modifier) {
    val columns = (fonts.size + ROWS - 1) / ROWS

    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
        .semantics { collectionInfo = CollectionInfo(ROWS, columns) }
        .padding(horizontal = NrSpace.lg, vertical = NrSpace.hair), Arrangement.spacedBy(NrSpace.sm)) {
        fonts.chunked(ROWS).forEachIndexed { column, pair ->
            Column(Modifier.width(IntrinsicSize.Max), Arrangement.spacedBy(NrSpace.sm)) {
                pair.forEachIndexed { row, font ->
                    val index = column * ROWS + row

                    FontTile(font, index == chosen, { onChoose(index) },
                        Modifier.revealedWhen(index == chosen)
                            .semantics { collectionItemInfo = CollectionItemInfo(row, 1, column, 1) })
                }
            }
        }
    }
}

@Composable
private fun FontTile(font: NrFontTile, chosen: Boolean, onChoose: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberNrHaptics()
    val ring = if (chosen) Modifier.border(NrLayout.focusStroke, scheme.primary, NrShape.medium) else Modifier

    Box(modifier.fillMaxWidth().heightIn(min = HEIGHT).clip(NrShape.medium)
        .background(if (chosen) scheme.secondaryContainer else scheme.surfaceContainerHigh).then(ring)
        .selectable(chosen, role = Role.RadioButton) {
            if (!chosen) {
                haptics.tick()
                onChoose()
            }
        }.padding(horizontal = NrSpace.lg), Alignment.Center) {
        NrText(NrTextRole.Inherit, font.name, options = NrTextOptions(
            if (chosen) scheme.onSecondaryContainer else scheme.onSurface, maxLines = 1, style = font.style))
    }
}
