package com.novelrealm.mobile.feature.forge.stage

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.recipe.CardPicture
import com.novelrealm.mobile.core.designsystem.gesture.TouchExploration
import com.novelrealm.mobile.core.designsystem.keyboard.nrKeyboardTarget
import com.novelrealm.mobile.core.designsystem.theme.materialColors
import com.novelrealm.mobile.feature.forge.edit.CardEdit
import com.novelrealm.mobile.feature.forge.edit.CardLevel
import com.novelrealm.mobile.feature.forge.edit.LookEdit
import com.novelrealm.mobile.feature.forge.edit.SceneEdit
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import com.novelrealm.mobile.feature.forge.grip.CardGrip
import com.novelrealm.mobile.feature.forge.grip.placed
import com.novelrealm.mobile.feature.forge.grip.zoomedBy
import com.novelrealm.mobile.feature.forge.view.CardPiece

private const val MOVE_STEP = 54f
private const val GROWTH = 0.1f

@Composable
internal fun Modifier.stageSemantics(state: ForgeUiState, onAction: (ForgeAction) -> Unit): Modifier {
    // Accessibility can retain the previous action after the card bitmap changes.
    val view = state.view
    val name = stringResource(R.string.forge_card_description, state.sentence)
    val touch = stringResource(if (view.alone) R.string.forge_tools_show_action else R.string.forge_alone_action)
    val steps = nudges(state, onAction)
    val toggle = {
        onAction(ForgeAction.Show(view.toggleTools()))
        true
    }

    return semantics {
        contentDescription = name
        onClick(touch, toggle)
        customActions = steps.values.toList()
    }.cardKeys(view.alone) { key ->
        when (key) {
            Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.DirectionCenter -> toggle
            Key.Equals, Key.NumPadAdd -> steps[Key.Plus]?.action
            Key.NumPadSubtract -> steps[Key.Minus]?.action
            else -> steps[key]?.action
        }
    }
}

/** Escape needs a focused child even before Tab and when the tools disappear. TalkBack sets its own initial focus. */
@Composable
private fun Modifier.cardKeys(alone: Boolean, action: (Key) -> (() -> Boolean)?): Modifier {
    val focus = remember { FocusRequester() }
    val exploring = TouchExploration.active(LocalContext.current)

    LaunchedEffect(alone, exploring) {
        withFrameNanos { }

        if (!exploring) focus.requestFocus()
    }

    return focusRequester(focus).nrKeyboardTarget(materialColors().accentInk, alwaysFocusable = true, action)
}

@Composable
private fun nudges(state: ForgeUiState, onAction: (ForgeAction) -> Unit): Map<Key, CustomAccessibilityAction> {
    val recipe = state.recipe
    val piece = state.view.held
    val picture = state.pictureHeld()
    val still = piece == null || piece == CardPiece.PICTURE && picture == null

    if (recipe == null || still) return emptyMap()

    fun move(offset: Offset): CardEdit = if (picture != null) {
        CardGrip.Aim(Offset.Zero, picture).at(offset)
    } else {
        SceneEdit.Move(CardGrip.Move(piece, Offset.Zero, recipe.moved).at(offset))
    }

    fun resize(by: Float): CardEdit = if (picture != null) recipe.picture.zoomedBy(1f + by)
        else LookEdit.Level(CardLevel.SIZE, recipe.look.size + by)

    @Composable
    fun step(label: Int, edit: CardEdit) = CustomAccessibilityAction(stringResource(label)) {
        onAction(ForgeAction.Edit(edit))
        true
    }

    val sides = mapOf(
        Key.DirectionUp to step(R.string.forge_move_up_action, move(Offset(0f, -MOVE_STEP))),
        Key.DirectionDown to step(R.string.forge_move_down_action, move(Offset(0f, MOVE_STEP))),
        Key.DirectionLeft to step(R.string.forge_move_left_action, move(Offset(-MOVE_STEP, 0f))),
        Key.DirectionRight to step(R.string.forge_move_right_action, move(Offset(MOVE_STEP, 0f))),
    )

    return if (piece == CardPiece.SIGNATURE) sides else sides + mapOf(
        Key.Plus to step(R.string.forge_size_up_action, resize(GROWTH)),
        Key.Minus to step(R.string.forge_size_down_action, resize(-GROWTH)),
    )
}

/** The picture as it stands, when it is what the member holds. */
private fun ForgeUiState.pictureHeld(): CardPicture? {
    val held = recipe?.takeIf { view.held == CardPiece.PICTURE && it.look.ground.pictured }

    return stage.card?.pictures?.let { held?.picture?.placed(it) }
}
