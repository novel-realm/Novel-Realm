package com.novelrealm.mobile.core.designsystem.surface

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

/** The viewer can replace the editor's ground with black or leave it transparent during a transition. */
@Composable
fun NrDarkRoom(modifier: Modifier = Modifier, hidden: NrHiddenBars = NrHiddenBars.NONE, background: Color? = null,
    content: @Composable NrAppearance.() -> Unit) {
    NrDarkSystemBars(hidden)
    NovelRealmTheme(materialAppearance().inTheDark()) {
        val tint = background?.let { NrSurfaceTint(it, colors.ink) }

        NrSurface(NrSurfaceSpec(NrSurfaceRole.Canvas, NrShape.none, tint = tint), modifier) { content() }
    }
}
