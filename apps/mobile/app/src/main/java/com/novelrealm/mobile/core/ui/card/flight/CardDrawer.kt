package com.novelrealm.mobile.core.ui.card.flight

import android.view.Window
import androidx.compose.animation.core.animate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import kotlinx.coroutines.awaitCancellation

/**
 * Fades the window of a [drawer] out over the card that was touched in it. The window stands over every screen of the
 * app, so a card could only fly out of it unseen: its screen is in place at once, and shows as the drawer goes.
 */
@Composable
internal fun DrawerFade(drawer: Window, motion: NrMotion) = LaunchedEffect(drawer) {
    try {
        animate(1f, 0f, animationSpec = motion.cardDeparture()) { alpha, _ -> drawer.fade(alpha) }

        // The drawer leaves with its screen, once this one covers it: it comes back only if the card goes before that.
        awaitCancellation()
    } finally {
        drawer.fade(1f)
    }
}

private fun Window.fade(alpha: Float) {
    attributes = attributes.apply { this.alpha = alpha }
}
