package com.novelrealm.mobile.core.designsystem.frame

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.novelrealm.mobile.core.designsystem.appbar.pageChromeColor
import com.novelrealm.mobile.core.designsystem.motion.platformMotion
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Duration
import com.novelrealm.mobile.core.designsystem.theme.materialColors

/**
 * Over the picture the bar is clear, its icons light and its title hidden; once the picture has scrolled away it fades
 * to the page's own colour as Mihon's manga bar does, and the title fades in. It never takes a colour the page has not.
 */
@Composable
internal fun heroBarLook(mode: NrBarMode): HeroBarLook {
    val cover by animateFloatAsState(if (mode == NrBarMode.OverCover) 1f else 0f,
        platformMotion().effect(Duration.normal), label = "hero bar")

    if (mode == NrBarMode.Fixed) return HeroBarLook(null, null, 1f)

    val page = pageChromeColor()
    val content = lerp(MaterialTheme.colorScheme.onSurface, materialColors().onMedia, cover)

    return HeroBarLook(page.copy(alpha = page.alpha * (1f - cover)), content, 1f - cover)
}

/** How the bar of a hero page looks: no [background] or [content] keeps the bar's own. */
internal data class HeroBarLook(val background: Color?, val content: Color?, val titleAlpha: Float)
