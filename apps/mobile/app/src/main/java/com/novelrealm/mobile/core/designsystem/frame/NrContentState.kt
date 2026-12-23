// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.core.designsystem.frame

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonKind
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.connectivity.networkAvailable
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyScreen
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyScreenCommand
import com.novelrealm.mobile.core.designsystem.placeholder.LoadingScreen
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.designsystem.theme.materialColors

@Composable
internal fun NrContentState(feedback: NrScreenFeedback, padding: PaddingValues,
    content: @Composable (PaddingValues) -> Unit) {
    val phase = feedback.phase
    val showContent = when (phase) {
        is NrPhase.Error -> phase.hasContent
        is NrPhase.Offline -> phase.hasContent
        else -> phase == NrPhase.Content
    }

    if (showContent) {
        content(padding)

        return
    }

    val offline = !networkAvailable()

    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
        when (phase) {
            is NrPhase.Loading -> LoadingScreen(owner = feedback.appearance ?: materialAppearance())
            is NrPhase.Empty -> NrMessageState(phase.message, Icons.Outlined.Bookmarks)
            is NrPhase.Error -> if (offline) NrCompactMessage(phase.message)
                else NrMessageState(phase.message, Icons.Rounded.Refresh)
            is NrPhase.Offline -> NrCompactMessage(phase.message)
            NrPhase.Content -> Unit
        }
    }
}

/** What a screen with nothing to show says while the app's strip already tells the device is offline. */
@Composable
internal fun NrCompactMessage(message: NrMessage, modifier: Modifier = Modifier) {
    val text = listOf(message.title, message.detail).filter { it.isNotBlank() }.joinToString("\n")
    val action = message.action?.takeIf { it.enabled }
    val scroll = rememberScrollState()

    // A lazy item measures with an unbounded height, where verticalScroll throws: there the message only wraps.
    BoxWithConstraints(modifier.fillMaxSize()) {
        val frame = if (constraints.hasBoundedHeight) Modifier.fillMaxSize().verticalScroll(scroll)
            else Modifier.fillMaxWidth()

        Column(frame.padding(horizontal = NrSpace.xxl),
            verticalArrangement = Arrangement.spacedBy(NrSpace.xs, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center)

            action?.let { NrButton(NrButtonSpec(it.label, NrButtonKind.Text), onClick = it.onClick) }
        }
    }
}

/** [icon] marks the buttons of the message's actions that bring none, not the message itself. */
@Composable
internal fun NrMessageState(message: NrMessage, icon: ImageVector, modifier: Modifier = Modifier) {
    val text = listOf(message.title, message.detail).filter { it.isNotBlank() }.joinToString("\n")
    val actions = listOfNotNull(message.action, message.other).filter { it.enabled }
        .map { EmptyScreenCommand(it.label, it.icon ?: icon, it.onClick) }

    EmptyScreen(text, modifier, actions)
}

@Composable
internal fun NrInlineMessage(message: NrMessage) {
    val colors = materialColors()

    Column(
        Modifier.fillMaxWidth().background(colors.warningSurface).padding(horizontal = NrSpace.lg,
            vertical = NrSpace.sm)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(NrSpace.sm), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.ErrorOutline, null, tint = colors.warningInk)
            Column {
                Text(message.title, style = MaterialTheme.typography.labelLarge, color = colors.warningInk)

                if (message.detail.isNotBlank()) Text(message.detail,
                    style = MaterialTheme.typography.bodyMedium, color = colors.warningInk)
            }
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
            listOfNotNull(message.action, message.other).forEach { NrMessageButton(it) }
        }
    }
}

@Composable
private fun NrMessageButton(action: NrMessageActionSpec) {
    val state = if (action.enabled) NrButtonStatus.Ready else NrButtonStatus.Disabled

    NrButton(NrButtonSpec(action.label, NrButtonKind.Secondary, state), onClick = action.onClick)
}
