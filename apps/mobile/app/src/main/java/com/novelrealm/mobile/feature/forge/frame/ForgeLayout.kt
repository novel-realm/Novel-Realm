package com.novelrealm.mobile.feature.forge.frame

import android.graphics.Bitmap
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.prints.media.CardMediaRepository
import com.novelrealm.mobile.core.data.card.recipe.CardRatio
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeQueue
import com.novelrealm.mobile.core.designsystem.notice.NrSnackbarHost
import com.novelrealm.mobile.core.designsystem.paging.NrPageError
import com.novelrealm.mobile.core.designsystem.placeholder.NrProgress
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Curve
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Duration
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.ui.card.alone.CardExits
import com.novelrealm.mobile.core.ui.card.alone.CardFoot
import com.novelrealm.mobile.core.ui.card.alone.CardGround
import com.novelrealm.mobile.core.ui.viewer.rememberDownload
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.editor.ForgeTask
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import com.novelrealm.mobile.feature.forge.panel.ForgeBar
import com.novelrealm.mobile.feature.forge.panel.ForgeDock
import com.novelrealm.mobile.feature.forge.panel.ForgePanel
import com.novelrealm.mobile.feature.forge.press.PressedCard
import com.novelrealm.mobile.feature.forge.stage.CardStage
import com.novelrealm.mobile.feature.forge.view.ForgeLayer
import kotlinx.coroutines.delay

private const val LATE_MILLIS = 600L
private const val ROOM_COMES = 280
private const val FOOT_COMES = 250
private const val FOOT_WAITS = 120

/** The card over its tools, or alone on the screen over the blur of its picture. */
@Composable
internal fun ForgeLayout(state: ForgeUiState, onAction: (ForgeAction) -> Unit, onClose: () -> Unit,
    opening: ForgeOpening) {
    val motion = materialAppearance().motion
    val alone = state.view.alone
    val lit = animateFloatAsState(if (alone) 0f else 1f, motion.effect(), label = "tools")
    val tools = { lit.value * opening.tools() }
    val room = animateFloatAsState(if (alone) 1f else 0f,
        motion.effect(if (alone) ROOM_COMES else Duration.fadeThrough), label = "room")
    val exits = animateFloatAsState(if (alone) 1f else 0f, motion.footSpec(alone), label = "exits")
    val ground = MaterialTheme.colorScheme.background

    BoxWithConstraints(Modifier.fillMaxSize().drawBehind { drawRect(ground, alpha = opening.shown()) }) {
        val frame = forgeFrame(lifted = state.view.layer.let { it == null || it is ForgeLayer.Picker })
        var foot by remember { mutableIntStateOf(0) }
        val stage = frame.stage(foot)
        val ratio = state.recipe?.ratio ?: CardRatio.PORTRAIT

        AloneGround(state.stage.card, alone) { room.value }
        CardStage(state, stage, onAction, Modifier.growing(opening) { stage.card(ratio, state.view.alone) })
        StageStatus(state, onAction, Modifier.padding(top = frame.top + NrSize.row,
            bottom = frame.panelFoot + frame.panel))
        ForgeBar(state, onAction, onClose, Modifier.padding(top = frame.top).height(NrSize.row)
            .faded { lit.value * opening.shown() })
        ForgePanel(state, onAction, Modifier.align(Alignment.BottomStart).padding(bottom = frame.panelFoot)
            .height(frame.panel).rising(opening).faded(tools))
        ForgeDock(state.view, onAction, Modifier.align(Alignment.BottomStart).padding(bottom = frame.dockFoot)
            .height(frame.dock).rising(opening).faded(tools))
        AloneFoot(state, onAction, Modifier.align(Alignment.BottomCenter).onSizeChanged { foot = it.height }
            .faded { exits.value })
        NrSnackbarHost(NrNoticeQueue(state.notices) { id, result -> onAction(ForgeAction.Notice(id, result)) },
            Modifier.align(Alignment.BottomCenter).padding(bottom = frame.dockFoot + frame.dock))
    }
}

/** The buttons under a card alone wait for the tools to leave their place, and give it back at once. */
private fun NrMotion.footSpec(alone: Boolean): FiniteAnimationSpec<Float> = when {
    !alone -> snap()
    decorated -> tween(FOOT_COMES, FOOT_WAITS, Curve.standard)
    else -> effect()
}

/** What there is to see before the card is drawn, or when it cannot be. */
@Composable
private fun BoxScope.StageStatus(state: ForgeUiState, onAction: (ForgeAction) -> Unit, modifier: Modifier = Modifier) {
    if (state.stage.image != null) return

    Box(modifier.align(Alignment.TopCenter).fillMaxSize().padding(NrSpace.lg), Alignment.Center) {
        if (state.stage.failed) NrPageError(stringResource(R.string.forge_card_failed_message),
            { onAction(ForgeAction.Retry) }, Modifier.verticalScroll(rememberScrollState())) else LateProgress()
    }
}

/** A card is there before one would look for a sign of it: only one that is late shows that it is on its way. */
@Composable
private fun LateProgress() {
    var late by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(LATE_MILLIS)
        late = true
    }

    if (late) NrProgress()
}

@Composable
private fun AloneFoot(state: ForgeUiState, onAction: (ForgeAction) -> Unit, modifier: Modifier = Modifier) {
    val filename = { CardMediaRepository.filename(state.passage.chapter) }
    val download = rememberDownload(filename) { onAction(ForgeAction.Download(it)) }

    CardFoot(CardExits({ onAction(ForgeAction.Share()) }, download, state.task == ForgeTask.SHARE,
        state.task == ForgeTask.DOWNLOAD), modifier)
}

@Composable
private fun AloneGround(card: PressedCard?, alone: Boolean, fade: () -> Float) {
    val visible by remember { derivedStateOf { fade() > 0f } }

    if (alone || visible) CardGround(card?.ground(), Modifier.fillMaxSize().faded(fade))
}

private fun PressedCard.ground(): Bitmap =
    pictures.bitmap?.takeIf { recipe.look.ground.pictured } ?: image.asAndroidBitmap()

/** Fades as [shown] says, and is not there at all, for a finger as for a screen reader, once it is gone. */
private fun Modifier.faded(shown: () -> Float): Modifier = layout { measurable, constraints ->
    val content = measurable.measure(constraints)

    layout(content.width, content.height) {
        if (shown() > 0f) content.placeWithLayer(0, 0) { alpha = shown() }
    }
}
