package com.novelrealm.mobile.feature.socialfeed.chrome

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.novelrealm.client.model.SocialActorResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.elevation.NrElevation
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrSurface
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceRole
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceSpec
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Curve
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Duration
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.ui.avatar.UserAvatar
import com.novelrealm.mobile.core.ui.avatar.identity

/**
 * The new posts waiting above the list, as X shows them: an arrow and up to three of their authors' faces, no word. It
 * slides down into place when they come and fades when they are read, still showing them while it fades.
 */
@Composable
fun ArrivalsPill(arrivals: Arrivals, modifier: Modifier = Modifier) {
    val slide = with(LocalDensity.current) { NrSize.touch.roundToPx() }
    val last = remember { mutableStateOf(arrivals) }

    SideEffect(arrivals.count, arrivals.authors) {
        if (arrivals.count > 0) last.value = arrivals
    }

    AnimatedVisibility(arrivals.count > 0, modifier,
        enter = slideInVertically(tween(Duration.normal, easing = Curve.decelerate)) { -slide } +
            fadeIn(tween(Duration.normal, easing = Curve.decelerate)),
        exit = fadeOut(tween(Duration.exit, easing = Curve.accelerate))) {
        PillBody(if (arrivals.count > 0) arrivals else last.value.copy(onClick = arrivals.onClick))
    }
}

/** The new posts waiting above the list: [count] of them, by [authors]; a tap brings them in. */
data class Arrivals(val count: Int, val authors: List<SocialActorResponse>, val onClick: () -> Unit)

@Composable
private fun PillBody(arrivals: Arrivals) {
    val colors = materialAppearance().colors
    val haptics = rememberNrHaptics()
    val label = pluralStringResource(R.plurals.feed_new_post_count, arrivals.count, arrivals.count)
    val action = stringResource(R.string.feed_show_arrivals_description)
    val faces = arrivals.authors.distinctBy { it.id }.take(MAX_FACES)

    NrSurface(NrSurfaceSpec(NrSurfaceRole.Accent, NrShape.pill, NrElevation.bar, clickLabel = action),
        Modifier.height(NrSize.iconState).semantics {
            contentDescription = label
            liveRegion = LiveRegionMode.Polite
        }, onClick = {
            haptics.tick()
            arrivals.onClick()
        }) {
        Row(Modifier.padding(horizontal = NrSpace.md), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NrSpace.xs)) {
            NrIcon(NrIconSpec(Icons.Outlined.ArrowUpward, null), Modifier.size(NrSize.iconMeta))
            Box {
                faces.forEachIndexed { index, face ->
                    UserAvatar(face.identity, NrSize.iconInline,
                        Modifier.offset(x = FACE_STEP * index)
                            .border(NrLayout.focusStroke, colors.accentFill, NrShape.circle))
                }

                Box(Modifier.padding(start = FACE_STEP * (faces.size - 1).coerceAtLeast(0)).size(NrSize.iconInline))
            }
        }
    }
}

private const val MAX_FACES = 3

/** Each face overlaps the one before it by 8 dp. */
private val FACE_STEP = NrSize.iconInline - NrSpace.sm
