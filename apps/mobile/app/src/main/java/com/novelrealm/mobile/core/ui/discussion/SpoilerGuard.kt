package com.novelrealm.mobile.core.ui.discussion

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.novelrealm.mobile.core.designsystem.veil.NrSpoilerLine
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason

/**
 * The line of [veil] in place of the message, or the message once nothing veils it: « Spoiler · Afficher ». A tap on
 * the line shows the message, which fades in where the line was.
 */
@Composable
fun SpoilerGuard(veil: NrVeilReason?, onReveal: () -> Unit, modifier: Modifier = Modifier,
    content: @Composable () -> Unit) {
    AnimatedContent(veil, modifier, transitionSpec = { fadeIn() togetherWith fadeOut() },
        contentKey = { it == null }, label = "spoiler") { reason ->

        if (reason == null) content() else NrSpoilerLine(reason, onReveal)
    }
}
