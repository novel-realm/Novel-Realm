package com.novelrealm.mobile.feature.socialfeed.writing

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.novelrealm.client.model.MentionSuggestionResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.field.NrInlineField
import com.novelrealm.mobile.core.designsystem.field.NrInlineFieldSpec
import com.novelrealm.mobile.core.designsystem.field.NrInlineKind
import com.novelrealm.mobile.core.designsystem.keyboard.FocusWhenResumed
import com.novelrealm.mobile.core.ui.mention.MentionEdit
import com.novelrealm.mobile.core.ui.mention.activeMentionToken
import com.novelrealm.mobile.core.ui.mention.findMentionSpans
import com.novelrealm.mobile.core.ui.mention.insertMentionTrigger
import com.novelrealm.mobile.core.ui.mention.replaceMention
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleAction
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleUiState
import com.novelrealm.mobile.feature.socialfeed.bubblemotion.ownsKeyboard

@Stable
internal class BubbleText(initial: TextFieldValue, private val send: (BubbleAction) -> Unit,
    private val member: (Long) -> Unit) {
    var layout: TextLayoutResult? = null
    val focus = FocusRequester()
    var value by mutableStateOf(initial)
        private set

    fun write(field: TextFieldValue) {
        if (value.text != field.text || value.selection != field.selection) {
            send(BubbleAction.Write(field.text, caret = field.selection.end))
        }

        value = field
    }

    fun mention() {
        val edit = insertMentionTrigger(value.text, value.selection.end)

        focus.requestFocus()
        write(edit.field())
    }

    fun pick(member: MentionSuggestionResponse, selected: Map<Long, String>) {
        val result = replaceMention(value.text, value.selection.end, member.pseudo)
        val mentions = selected + (member.id to member.pseudo)

        dismiss()
        value = result.field()
        send(BubbleAction.Write(value.text, mentions, result.caret))
        focus.requestFocus()
    }

    fun dismiss() = send(BubbleAction.DismissSuggestions(value.selection.end))

    fun close() = send(BubbleAction.Close)

    fun visit(id: Long) {
        close()
        member(id)
    }

    private fun MentionEdit.field() = TextFieldValue(text, TextRange(caret))
}

@Composable
internal fun rememberBubbleText(state: BubbleUiState, send: (BubbleAction) -> Unit, member: (Long) -> Unit):
    BubbleText {
    val open by rememberUpdatedState(member)
    val draft = state.draft

    return remember(draft.key, send) {
        BubbleText(TextFieldValue(draft.text, TextRange(draft.text.length)), send) { open(it) }
    }
}

@Composable
internal fun PostField(state: BubbleUiState, text: BubbleText, full: Boolean, modifier: Modifier = Modifier) {
    val name = state.author.pseudo
    val hint = if (name.isNullOrBlank()) stringResource(R.string.feed_bubble_empty_hint)
        else stringResource(R.string.feed_bubble_hint, name)
    val mentions = state.draft.mentions
    val accent = MaterialTheme.colorScheme.primary
    val caret = text.value.selection.end

    val highlight = remember(mentions, accent, caret) {
        VisualTransformation { input ->
            val styled = buildAnnotatedString {
                append(input)

                val ink = SpanStyle(color = accent)

                findMentionSpans(input.text, mentions).forEach { addStyle(ink, it.start, it.end) }
                activeMentionToken(input.text, caret)?.takeUnless { it.query.any(Char::isWhitespace) }?.let {
                    addStyle(ink, it.start, caret.coerceAtMost(input.length))
                }
            }

            TransformedText(styled, OffsetMapping.Identity)
        }
    }

    val kind = NrInlineKind.Post(full, state.publishing || !state.active) { text.layout = it }
    val profiles = if (kind.readOnly) emptyMap() else mentions

    // With a keyboard the sheet restores focus to its opener. Only touch needs the editor to reopen the IME.
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard

    FocusWhenResumed(text.focus, asked = if (keyboard) state.active else state.ownsKeyboard())
    NrInlineField(text.value, text::write, NrInlineFieldSpec(hint, kind, transformation = highlight),
        modifier.focusRequester(text.focus).profiles(text, profiles).semantics {
            dismiss {
                text.close()
                true
            }
        })
}

@Composable
private fun Modifier.profiles(text: BubbleText, mentions: Map<Long, String>): Modifier {
    if (mentions.isEmpty()) return this

    val actions = mentions.map { (id, name) ->
        CustomAccessibilityAction(stringResource(R.string.ui_comment_member_profile_description, name)) {
            text.visit(id)
            true
        }
    }

    return semantics { customActions = actions }.pointerInput(text, mentions) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val id = text.layout?.profileAt(down.position, mentions) ?: return@awaitEachGesture
            val up = waitForUpOrCancellation(PointerEventPass.Initial) ?: return@awaitEachGesture

            if (up.uptimeMillis - down.uptimeMillis < viewConfiguration.longPressTimeoutMillis) {
                up.consume()
                text.visit(id)
            }
        }
    }
}

private fun TextLayoutResult.profileAt(position: Offset, mentions: Map<Long, String>): Long? {
    val offset = getOffsetForPosition(position)

    return findMentionSpans(layoutInput.text.text, mentions).firstOrNull { span ->
        offset in span.start..span.end && getPathForRange(span.start, span.end).getBounds().contains(position)
    }?.userId
}
