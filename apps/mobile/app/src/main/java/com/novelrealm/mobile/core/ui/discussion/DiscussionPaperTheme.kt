package com.novelrealm.mobile.core.ui.discussion

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance

private const val LIGHT_INK_LUMINANCE = 0.5f

@Composable
internal fun DiscussionPaperTheme(ink: Color, appearance: NrAppearance, content: @Composable NrAppearance.() -> Unit) {
    val darkPaper = ink.luminance() > LIGHT_INK_LUMINANCE

    val paper = NrAppearance(darkPaper, appearance.motion, appearance.choice)
    NovelRealmTheme(paper, content)
}
