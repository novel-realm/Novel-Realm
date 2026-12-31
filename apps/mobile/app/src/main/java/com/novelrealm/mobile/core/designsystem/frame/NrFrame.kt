// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.core.designsystem.frame

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

enum class NrBarMode { Fixed, OverCover, PastCover }

/** [closing] draws « Fermer » with a cross in place of the back arrow, for a screen dismissed as a composer is. */
data class NrTopBarSpec(
    val title: String,
    val onBack: (() -> Unit)? = null,
    val mode: NrBarMode = NrBarMode.Fixed,
    val closing: Boolean = false,
    val actions: @Composable () -> Unit = {},
)

enum class NrSheetHeight { Content, Partial, Expanded }

sealed interface NrFrame {
    sealed interface Page : NrFrame {
        val topBar: NrTopBarSpec?
        val bottomBar: (@Composable () -> Unit)? get() = null
    }

    data class Tab(
        override val topBar: NrTopBarSpec? = null,
        val keyboardOverlay: Boolean = false,
        override val bottomBar: (@Composable () -> Unit)? = null,
    ) : Page

    /** A page whose picture runs [underStatusBar] leaves the height of that bar at its own top. */
    data class Detail(
        override val topBar: NrTopBarSpec? = null,
        override val bottomBar: (@Composable () -> Unit)? = null,
        val listRestorationKey: String? = null,
        val underStatusBar: Boolean = false,
    ) : Page

    data class Immersive(
        val background: Color,
        val chromeVisible: Boolean = true,
        val topBar: @Composable () -> Unit = {},
        val bottomBar: @Composable () -> Unit = {},
        val foreground: Color = Color.Unspecified,
    ) : NrFrame

    data class Sheet(
        val title: String,
        val onDismiss: () -> Unit,
        val height: NrSheetHeight = NrSheetHeight.Content,
    ) : NrFrame
}
