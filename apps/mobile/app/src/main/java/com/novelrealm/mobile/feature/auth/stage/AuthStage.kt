package com.novelrealm.mobile.feature.auth.stage

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Duration
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

/** The switch from the page of the brand to a form, and from one form to the other, as a crossfade. */
@Composable
internal fun AuthStage(page: AuthPage, modifier: Modifier = Modifier, content: @Composable (AuthPage) -> Unit) {
    val fade = materialAppearance().motion.effect<Float>(Duration.fadeThrough)

    AnimatedContent(page, modifier.fillMaxSize(), label = "auth page",
        transitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) }) { shown ->
        content(shown)
    }
}
