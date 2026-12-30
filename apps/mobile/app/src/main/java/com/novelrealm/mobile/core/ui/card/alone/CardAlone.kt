package com.novelrealm.mobile.core.ui.card.alone

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.novelrealm.mobile.core.designsystem.color.NrPigment
import com.novelrealm.mobile.core.designsystem.scaffold.Scaffold
import com.novelrealm.mobile.core.designsystem.scaffold.ScaffoldBars
import com.novelrealm.mobile.core.designsystem.scaffold.ScaffoldOptions
import com.novelrealm.mobile.core.designsystem.surface.NrDarkRoom

/**
 * A card alone on the screen, in the dark whatever the theme: its [ground] behind everything, the [bars] over it, and
 * the [card] itself, which gets the room they leave and stands in it with [cardPlace].
 */
@Composable
fun CardAlone(ground: @Composable () -> Unit, bars: ScaffoldBars, modifier: Modifier = Modifier,
    card: @Composable (PaddingValues) -> Unit) {
    NrDarkRoom(modifier.fillMaxSize(), background = NrPigment.transparent) {
        ground()
        Scaffold(Modifier.fillMaxSize(), bars, ScaffoldOptions(containerColor = NrPigment.transparent,
            contentColor = NrPigment.white), card)
    }
}
