package com.novelrealm.mobile.core.ui.mentionpicker

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.novelrealm.client.model.MentionSuggestionResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.elevation.NrElevation
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.motion.rememberReducedMotion
import com.novelrealm.mobile.core.designsystem.surface.NrSurface
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceRole
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.resolve

private val Anchor = TransformOrigin(pivotFractionX = 0.1f, pivotFractionY = 1f)

@Composable
fun MentionSuggestions(
    state: MentionSuggestionsUiState,
    onPick: (MentionSuggestionResponse) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Suggestions(state, Choices(onPick, onDismiss), false, modifier)
}

@Composable
internal fun InlineMentionSuggestions(state: MentionSuggestionsUiState, onPick: (MentionSuggestionResponse) -> Unit,
    onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Suggestions(state, Choices(onPick, onDismiss), true, modifier)
}

private class Choices(val pick: (MentionSuggestionResponse) -> Unit, val dismiss: () -> Unit)

@Composable
private fun Suggestions(state: MentionSuggestionsUiState, choices: Choices, inline: Boolean,
    modifier: Modifier = Modifier) {
    val reducedMotion = rememberReducedMotion()
    // Closing clears the suggestions before their exit animation finishes.
    var lastOpen by remember { mutableStateOf(state) }
    val shown = if (state.isOpen) state else lastOpen

    SideEffect { if (state.isOpen) lastOpen = state }

    BackHandler(enabled = state.isOpen, onBack = choices.dismiss)

    AnimatedVisibility(
        visible = state.isOpen,
        enter = if (reducedMotion) {
            EnterTransition.None
        } else {
            fadeIn(tween(MentionPickerStyle.ENTER_MILLIS)) +
                scaleIn(tween(MentionPickerStyle.ENTER_MILLIS), MentionPickerStyle.ENTER_SCALE, Anchor)
        },
        exit = if (reducedMotion) {
            ExitTransition.None
        } else {
            fadeOut(tween(MentionPickerStyle.EXIT_MILLIS)) +
                scaleOut(tween(MentionPickerStyle.EXIT_MILLIS), MentionPickerStyle.ENTER_SCALE, Anchor)
        },
        modifier = modifier,
    ) {
        MentionPopover(shown, choices.pick, inline)
    }
}

@Composable
private fun MentionPopover(state: MentionSuggestionsUiState, onPick: (MentionSuggestionResponse) -> Unit,
    inline: Boolean) {
    val title = stringResource(R.string.ui_mention_readers_title)

    val announcement = suggestionsAnnouncement(state).resolve()

    val border = BorderStroke(MentionPickerStyle.BorderWidth,
        MaterialTheme.colorScheme.onSurface.copy(alpha = MentionPickerStyle.BORDER_ALPHA))

    val panel = if (inline) NrSurfaceSpec(NrSurfaceRole.Overlay, MentionPickerStyle.Shape, outlined = true)
        else NrSurfaceSpec(NrSurfaceRole.Raised, MentionPickerStyle.Shape, NrElevation.modal, border = border)
    val gap = if (inline) NrSocialGeometry.replyInset else NrSpace.none

    NrSurface(
        panel,
        modifier = Modifier.fillMaxWidth().padding(bottom = gap)
            .then(if (rememberReducedMotion()) Modifier else Modifier.animateContentSize())
            .semantics {
                paneTitle = title
                stateDescription = announcement
                liveRegion = LiveRegionMode.Polite
            },
    ) {
        when {
            state.suggestions.isNotEmpty() -> SuggestionList(state, onPick, inline)
            state.loading -> MentionSkeletonRows()
            else -> MentionNoMatch()
        }
    }
}

@Composable
private fun SuggestionList(state: MentionSuggestionsUiState, onPick: (MentionSuggestionResponse) -> Unit,
    inline: Boolean) {
    val haptics = rememberNrHaptics()
    val listState = rememberLazyListState()
    val query = state.query.orEmpty()

    LaunchedEffect(query) { listState.scrollToItem(0) }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(vertical = if (inline) NrSpace.none else MentionPickerStyle.ListPadding),
        modifier = Modifier.heightIn(
            max = MentionPickerStyle.RowHeight * MentionPickerStyle.VISIBLE_ROWS + MentionPickerStyle.ListPadding * 2,
        ),
    ) {
        items(state.suggestions, key = { it.id }) { suggestion ->
            MentionSuggestionItem(
                suggestion = suggestion,
                query = query,
                onClick = {
                    haptics.tick()
                    onPick(suggestion)
                },
                modifier = if (rememberReducedMotion()) Modifier else Modifier.animateItem(),
            )
        }
    }
}
