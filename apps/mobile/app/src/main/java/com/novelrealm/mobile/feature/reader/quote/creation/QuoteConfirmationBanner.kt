package com.novelrealm.mobile.feature.reader.quote.creation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.novelrealm.client.model.QuoteResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.color.NrPigment
import com.novelrealm.mobile.core.designsystem.haptics.NrHaptics
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.motion.platformMotion
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.theme.materialColors
import com.novelrealm.mobile.core.designsystem.veil.NrSpoilerToggle
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteSelectionState
import com.novelrealm.mobile.feature.reader.quote.surface.QuoteSurface
import kotlinx.coroutines.delay

private const val CONFIRMATION_MILLIS = 6000L
private const val FLIGHT_MILLIS = 560
private val BannerBottom = NrSize.expandedBar

private val ChipHalfHeight = NrSize.touch / 2
private val ArcLift = NrSize.twoLineRow
private val OrbRadius = NrSpace.sm
private val HaloRadius = NrSpace.xxl

private const val TRAIL = 14
private const val TRAIL_STEP = 0.012f

private const val BEND_SHARE = 0.25f
private const val HALO_ALPHA = 0.35f
private const val LANDING_FADE = 0.9f
private const val CORE_SHARE = 0.4f
private const val CORE_ALPHA = 0.9f
private const val SHRINK = 0.45f
private const val CHIP_IN_MILLIS = 140
private const val CHIP_OUT_MILLIS = 220
private const val CHIP_FROM_SCALE = 0.6f
private const val CHIP_TO_SCALE = 0.92f

private class Flight(val from: Offset, val progress: () -> Float)

@Composable
fun BoxScope.QuoteConfirmationBanner(
    quote: QuoteSelectionState,
    onCreateCard: (QuoteResponse) -> Unit,
    modifier: Modifier = Modifier,
    policy: NrMotion = platformMotion(),
) {
    val accessibility = LocalAccessibilityManager.current
    val failed = quote.uiState.markError != null
    val message = quote.uiState.said
    val confirmationText = message?.resolve()
    val motion = quote.motion
    val haptic = rememberNrHaptics()
    val travel = remember { Animatable(0f) }
    var flight by remember { mutableStateOf<Flight?>(null) }
    var landed by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }

    LaunchedEffect(confirmationText, quote.uiState.savedQuote?.id) {
        landed = false

        if (confirmationText == null) return@LaunchedEffect

        text = confirmationText
        motion.launch?.takeIf { motion.level.decorated }?.let { from ->
            flight = Flight(from) { travel.value }
            travel.snapTo(0f)
            travel.animateTo(1f, tween(FLIGHT_MILLIS, easing = LinearEasing))
        }

        flight = null
        motion.launch = null
        landed = true

        haptic.answer(failed)

        val timeout = accessibility?.calculateRecommendedTimeoutMillis(CONFIRMATION_MILLIS, containsControls = true)
        delay(timeout ?: CONFIRMATION_MILLIS)
        quote.onAction(ChapterQuoteAction.ConfirmationShown)
    }

    Box(modifier.matchParentSize()) {
        flight?.let { QuoteFlight(it, Modifier.fillMaxSize()) }

        AnimatedVisibility(
            visible = message != null && landed,
            enter = if (!motion.level.decorated) fadeIn(policy.effect()) else fadeIn(tween(CHIP_IN_MILLIS)) +
                scaleIn(policy.popSpring(), initialScale = CHIP_FROM_SCALE),
            exit = if (!motion.level.decorated) fadeOut(policy.effect())
                else fadeOut(tween(CHIP_OUT_MILLIS)) + scaleOut(tween(CHIP_OUT_MILLIS), targetScale = CHIP_TO_SCALE),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = BannerBottom),
        ) {
            ConfirmationChip(ChipMessage(text, failed), quote.uiState.savedQuote?.spoiler == true,
                { quote.onAction(ChapterQuoteAction.ToggleSpoiler) }) { quote.uiState.savedQuote?.let(onCreateCard) }
        }
    }
}

private fun NrHaptics.answer(failed: Boolean) = if (failed) reject() else confirm()

private data class ChipMessage(val text: String, val failed: Boolean)

/** “Quote saved”, or why its mark went back, the eye that marks it as a spoiler, and the way to its card. */
@Composable
private fun ConfirmationChip(message: ChipMessage, spoiler: Boolean, onToggleSpoiler: () -> Unit,
    onCreateCard: () -> Unit) {
    QuoteSurface(Modifier.padding(horizontal = NrSpace.lg)) {
        val colors = materialColors()
        Row(Modifier.padding(start = NrSpace.md, end = NrSpace.xs), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(NrSize.iconAction).background(colors.accentFill, NrShape.circle),
                contentAlignment = Alignment.Center) {
                CompositionLocalProvider(LocalContentColor provides colors.onAccentFill) {
                    NrIcon(NrIconSpec(if (message.failed) Icons.Rounded.PriorityHigh else Icons.Rounded.Check,
                        size = NrSize.iconMeta))
                }
            }

            Spacer(Modifier.width(NrSpace.sm))
            NrText(NrTextRole.Label, message.text,
                Modifier.weight(1f, fill = false).semantics { liveRegion = LiveRegionMode.Polite })
            NrSpoilerToggle(spoiler, onToggle = onToggleSpoiler)
            NrIconButton(NrIconButtonSpec(stringResource(R.string.reader_quote_create_card_label),
                Icons.Outlined.Style), onCreateCard)
        }
    }
}

@Composable
private fun QuoteFlight(flight: Flight, modifier: Modifier = Modifier) {
    val color = materialColors().accentFill
    var origin by remember { mutableStateOf(Offset.Zero) }

    Canvas(modifier.onGloballyPositioned { origin = it.positionInRoot() }) {
        val progress = flight.progress()

        if (progress >= 1f) return@Canvas

        val start = flight.from - origin
        val end = Offset(size.width / 2, size.height - (BannerBottom + ChipHalfHeight).toPx())
        val bend = Offset(start.x + (end.x - start.x) * BEND_SHARE, minOf(start.y, end.y) - ArcLift.toPx())
        val fade = if (progress < LANDING_FADE) 1f else (1f - progress) / (1f - LANDING_FADE)
        val travelled = FastOutSlowInEasing.transform(progress)

        for (step in TRAIL downTo 0) {
            val at = (travelled - step * TRAIL_STEP).coerceAtLeast(0f)
            val wake = 1f - step.toFloat() / (TRAIL + 1)
            drawOrb(arc(start, bend, end, at), color, wake * wake * fade, halo = step == 0)
        }
    }
}

private fun DrawScope.drawOrb(center: Offset, color: Color, alpha: Float, halo: Boolean) {
    val radius = OrbRadius.toPx() * (SHRINK + (1f - SHRINK) * alpha)

    if (halo) {
        val glow = HaloRadius.toPx()
        drawCircle(
            Brush.radialGradient(listOf(color.copy(alpha = HALO_ALPHA * alpha), NrPigment.transparent), center, glow),
            glow,
            center,
        )
    }

    drawCircle(color, radius, center, alpha = alpha)

    if (halo) drawCircle(NrPigment.white, radius * CORE_SHARE, center, alpha = CORE_ALPHA * alpha)
}

private fun arc(start: Offset, bend: Offset, end: Offset, fraction: Float): Offset {
    val rest = 1f - fraction

    return start * (rest * rest) + bend * (2 * rest * fraction) + end * (fraction * fraction)
}
