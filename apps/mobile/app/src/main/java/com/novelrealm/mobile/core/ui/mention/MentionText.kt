package com.novelrealm.mobile.core.ui.mention

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import com.novelrealm.client.model.MentionResponse
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole

private const val USER_LINK_TAG_PREFIX = "user:"

@Immutable
data class MentionedText(val body: String, val mentions: List<MentionResponse>)

/** A tap on a mention opens the member [onOpen] receives; a long press does [onHold], as anywhere else on the text. */
@Immutable
data class MentionGestures(val onOpen: (Long) -> Unit, val onHold: (() -> Unit)? = null)

/** The [text] of a message, and the [accent] of its mentions, the one of the app unless it lies on a colour. */
@Immutable
data class MentionStyle(val text: TextStyle, val accent: Color = Color.Unspecified,
    val weight: FontWeight = FontWeight.SemiBold)

@Composable
fun MentionText(text: MentionedText, style: MentionStyle, modifier: Modifier = Modifier,
    gestures: MentionGestures? = null) {
    val annotated = text.linked(gestures, style)

    NrText(NrTextRole.Inherit, annotated, modifier.holdOverLinks(gestures?.onHold),
        NrTextOptions(style = style.text))
}

@Composable
internal fun MentionedText.linked(gestures: MentionGestures?,
    style: MentionStyle = MentionStyle(TextStyle.Default)): CharSequence {
    if (mentions.isEmpty()) return body

    val onOpen = gestures?.onOpen
    val accent = style.accent.takeOrElse { MaterialTheme.colorScheme.primary }

    return remember(this, accent, style.weight, onOpen) {
        annotateMentions(this, SpanStyle(color = accent, fontWeight = style.weight), onOpen)
    }
}

/**
 * A link keeps the press from whatever surrounds the text, and takes a long one for a tap: once it kept one long
 * enough, [onHold] runs and the link never sees the finger rise.
 */
@Composable
internal fun Modifier.holdOverLinks(onHold: (() -> Unit)?): Modifier {
    val hold by rememberUpdatedState(onHold)

    return if (onHold == null) this else pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)

            if (heldOnLink(down)) {
                hold?.invoke()
                consumeUntilUp()
            }
        }
    }
}

/** Whether the finger of [down], which a link kept for itself, stays in place for the time of a long press. */
private suspend fun AwaitPointerEventScope.heldOnLink(down: PointerInputChange): Boolean = try {
    withTimeout(viewConfiguration.longPressTimeoutMillis) { waitForUpOrCancellation(PointerEventPass.Initial) }
    false
} catch (_: PointerEventTimeoutCancellationException) {
    down.isConsumed
}

private suspend fun AwaitPointerEventScope.consumeUntilUp() {
    do {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        event.changes.forEach { it.consume() }
    } while (event.changes.any { it.pressed })
}

private fun annotateMentions(
    text: MentionedText,
    mentionStyle: SpanStyle,
    onOpen: ((Long) -> Unit)?,
): AnnotatedString {
    return buildAnnotatedString {
        append(text.body)
        findMentionSpans(text.body, text.mentions).forEach { span ->
            if (onOpen == null) {
                addStyle(mentionStyle, span.start, span.end)
            } else {
                val link = LinkAnnotation.Clickable(
                    tag = USER_LINK_TAG_PREFIX + span.userId,
                    styles = TextLinkStyles(style = mentionStyle),
                    linkInteractionListener = { onOpen(span.userId) },
                )

                addLink(link, span.start, span.end)
            }
        }
    }
}
