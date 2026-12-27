package com.novelrealm.mobile.feature.socialfeed.writing

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.core.designsystem.keyboard.revealedBy
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.ui.avatar.UserAvatar
import com.novelrealm.mobile.core.ui.bookcard.BookBackdrop
import com.novelrealm.mobile.core.ui.bookcard.BookSurface
import com.novelrealm.mobile.core.ui.composer.ComposerContextBar
import com.novelrealm.mobile.core.ui.composer.ComposerContextContent
import com.novelrealm.mobile.core.ui.mentionpicker.InlineMentionSuggestions
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleAction
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleNavigation
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleUiState
import com.novelrealm.mobile.feature.socialfeed.bubblemotion.BubbleMotion
import com.novelrealm.mobile.feature.socialfeed.bubblemotion.bubbleDrag

private const val HALF = 0.5f

@Composable
internal fun BubbleEditor(state: BubbleUiState, motion: BubbleMotion, send: (BubbleAction) -> Unit,
    navigation: BubbleNavigation) {
    if (!state.ready) return Spacer(Modifier.fillMaxWidth().height(NrSize.field))

    val picker = rememberLauncherForActivityResult(GalleryPictures) { send(BubbleAction.AddImages(it)) }
    val photo = {
        if (state.imagesAllowed) picker.launch(PostDraft.MAX_IMAGES - state.draft.images.size)
        else send(BubbleAction.AddImages(emptyList()))
    }

    val text = rememberBubbleText(state, send, navigation.member)
    val keyboard = LocalSoftwareKeyboardController.current
    val tools = BubbleTools(state, send, photo) {
        text.mention()
        keyboard?.show()
    }

    val content = Writing(tools, text, motion, navigation)
    val cover = state.draft.review?.cover ?: state.bookCard?.cover

    BookBackdrop(cover.takeIf { motion.full }, BookSurface.Composer, Modifier.alpha(motion.contentAlpha)) {
        WritingArea(content)
    }
}

private class Writing(val tools: BubbleTools, val text: BubbleText, val motion: BubbleMotion,
    val navigation: BubbleNavigation) {
    val showTools get() = motion.writing > 0f
    val controlsHeight get() = NrSize.field + (if (tools.state.editing) NrSize.field else NrSpace.none) +
        (if (motion.full) NrSize.field else NrSpace.none)
}

@Composable
private fun WritingArea(content: Writing) {
    val tools = content.tools
    val text = content.text
    val motion = content.motion

    BoxWithConstraints(Modifier.fillMaxWidth().editorKeys(content)) {
        val fixed = content.controlsHeight
        val suggestionHeight = minOf(maxHeight * HALF, (maxHeight - fixed).coerceAtLeast(NrSize.row))
        val narrow = maxWidth < NrSocialGeometry.previewWidth ||
            LocalDensity.current.fontScale >= NrSocialGeometry.LARGE_TEXT
        val short = maxHeight < fixed + NrSize.twoLineRow * 2
        val frame = if (short) Modifier.verticalScroll(rememberScrollState()) else Modifier
        val drag = Modifier.bubbleDrag(motion, tools.state.stage, tools.send)

        Column(frame.fillMaxWidth()) {
            ExpandedHeader(content)

            val editor = if (short) Modifier else Modifier.weight(1f, fill = false)
                .stretch(motion).verticalScroll(rememberScrollState())

            WritingBody(content, narrow, editor)
            InlineMentionSuggestions(tools.state.suggestions, { text.pick(it, tools.state.draft.mentions) },
                text::dismiss, Modifier.padding(horizontal = NrLayout.resultPadding).heightIn(max = suggestionHeight))

            if (content.showTools) BubbleToolbar(tools, motion.full, drag.revealedBy { motion.writing })
        }
    }
}

@Composable
private fun Modifier.editorKeys(content: Writing): Modifier {
    val manager = LocalFocusManager.current

    return focusProperties { onExit = { cancelFocusChange() } }.focusGroup().onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false

        when {
            event.key == Key.Tab -> content.tab(manager, event.isShiftPressed)
            event.key == Key.Escape -> content.escape()
            event.key == Key.Enter && event.isCtrlPressed -> content.tools.send(BubbleAction.Publish)
            else -> return@onPreviewKeyEvent false
        }

        true
    }
}

private fun Writing.tab(manager: FocusManager, reverse: Boolean) {
    val direction = if (reverse) FocusDirection.Previous else FocusDirection.Next

    if (!manager.moveFocus(direction)) text.focus.requestFocus()
}

private fun Writing.escape() {
    if (tools.state.suggestions.isOpen) text.dismiss() else tools.send(BubbleAction.Close)
}

@Composable
private fun WritingBody(content: Writing, narrow: Boolean, modifier: Modifier = Modifier) {
    val motion = content.motion
    val indent = if (narrow || motion.full) NrSpace.none else NrSocialGeometry.rootAvatar + NrSpace.md

    Column(modifier) {
        AuthorAndText(content.tools, content.text, motion)
        BubbleAttachments(content.tools, content.navigation, motion,
            Modifier.padding(start = NrLayout.resultPadding + indent).revealedBy { motion.writing })
    }
}

@Composable
private fun ExpandedHeader(content: Writing) {
    val tools = content.tools
    val motion = content.motion

    Column {
        if (tools.state.editing) {
            val title = stringResource(R.string.feed_edit_post_description)

            ComposerContextBar(ComposerContextContent(null, title), { tools.send(BubbleAction.CancelEdit) },
                Modifier.padding(top = NrSpace.sm, start = NrSpace.sm, end = NrSpace.sm))
        }

        // Keep both drag targets mounted until the finger lifts, even when the controls switch places.
        Box(Modifier.bubbleDrag(motion, tools.state.stage, tools.send)) {
            if (motion.full) ExpandedBar(tools)
        }
    }
}

private fun Modifier.stretch(motion: BubbleMotion) = layout { measurable, constraints ->
    val body = measurable.measure(constraints)
    val height = lerp(body.height, constraints.maxHeight, motion.stretch)

    layout(body.width, height) { body.place(0, 0) }
}

private class FieldFrame(motion: BubbleMotion, text: BubbleText) {
    val full = motion.full
    val bar = motion.writing < HALF && text.value.text.isEmpty()
    val inset = if (bar) NrSpace.md else NrLayout.resultPadding
    val face = when {
        full -> NrSocialGeometry.avatar
        bar -> NrSocialGeometry.inlineCover
        else -> NrSocialGeometry.rootAvatar
    }

    val end = when {
        full -> inset
        bar -> NrSocialGeometry.action * 2 + NrSpace.md
        else -> NrSize.touch
    }

    val lead = if (full) NrSpace.none else face + NrSpace.md
    val top = if (full) NrSpace.hair else lerp(NrSpace.sm, NrSpace.lg, motion.writing)
    val gap = lerp(NrSpace.sm, NrLayout.resultPadding, motion.writing)
    val line = if (full) face + NrSocialGeometry.replyInset
        else lerp(NrSpace.sm, NrSocialGeometry.lineGap, motion.writing)
}

@Composable
private fun AuthorAndText(tools: BubbleTools, text: BubbleText, motion: BubbleMotion) {
    val state = tools.state
    val drag = Modifier.bubbleDrag(motion, state.stage, tools.send)
    val frame = FieldFrame(motion, text)
    val padding = Modifier.padding(start = frame.inset, top = frame.top, bottom = frame.gap)

    Box(Modifier.fillMaxWidth().heightIn(min = NrSize.field).then(padding)) {
        Row(drag.padding(end = frame.inset), verticalAlignment = Alignment.CenterVertically) {
            UserAvatar(state.author, frame.face)

            if (frame.full) NrText(NrTextRole.PostName, state.author.pseudo.orEmpty(),
                Modifier.padding(start = NrSpace.md),
                NrTextOptions(color = MaterialTheme.colorScheme.onSurface, maxLines = 1,
                    overflow = TextOverflow.Ellipsis))
        }

        val scroll = rememberScrollState()
        val field = if (frame.full) Modifier else Modifier.heightIn(max = NrSocialGeometry.draftTextLimit)
            .verticalScroll(scroll)

        PostField(state, text, frame.full, Modifier.fillMaxWidth()
            .padding(start = frame.lead, end = frame.end, top = frame.line)
            .then(field).onFocusChanged { motion.fieldFocused = it.isFocused })

        Box(Modifier.align(Alignment.TopEnd).then(drag)) {
            val trailing = Modifier.padding(end = NrSpace.xs).lift(frame.top)

            if (frame.bar && !state.editing) QuickTools(tools, trailing.alpha(1f - motion.writing))
            else if (!frame.full && !frame.bar) ResizeButton(tools, false, trailing)
        }
    }
}

private fun Modifier.lift(top: Dp) = layout { measurable, constraints ->
    val buttons = measurable.measure(constraints)
    val offset = minOf(top.roundToPx(), NrSpace.sm.roundToPx())

    layout(buttons.width, buttons.height - offset) { buttons.place(0, -offset) }
}
