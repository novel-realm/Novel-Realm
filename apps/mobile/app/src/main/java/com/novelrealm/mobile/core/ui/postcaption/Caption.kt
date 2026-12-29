package com.novelrealm.mobile.core.ui.postcaption

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.social.NrLikeTarget
import com.novelrealm.mobile.core.designsystem.social.NrLikeTiming
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.ui.activity.PostFormat
import com.novelrealm.mobile.core.ui.mention.MentionGestures
import com.novelrealm.mobile.core.ui.mention.MentionedText
import com.novelrealm.mobile.core.ui.mention.holdOverLinks
import com.novelrealm.mobile.core.ui.mention.linked

/** The words of a post, what its mentions do and whether they can be selected. */
internal data class Caption(val words: MentionedText, val gestures: MentionGestures? = null,
    val selectable: Boolean = true)

@Composable
private fun Modifier.captionLinks(caption: Caption): Modifier =
    if (caption.words.mentions.isEmpty()) this else holdOverLinks(caption.gestures?.onHold)

@Composable
internal fun PostText(caption: Caption, format: PostFormat, modifier: Modifier = Modifier) {
    val text = caption.words.linked(caption.gestures)
    val links = Modifier.captionLinks(caption)
    val role = if (format == PostFormat.Activity) NrTextRole.Post else NrTextRole.PostWords
    val colors = materialAppearance().colors

    if (format == PostFormat.Message) {
        NrText(NrTextRole.Post, text, modifier, NrTextOptions(color = colors.ink, maxLines = MESSAGE_LINES,
            overflow = TextOverflow.Ellipsis))

        return
    }

    if (format == PostFormat.Opened) {
        val ink = NrTextOptions(color = colors.ink)

        if (caption.selectable) {
            NrLikeTiming(NrLikeTarget.SelectableText) {
                SelectionContainer(modifier) { NrText(role, text, links, ink) }
            }
        } else NrText(role, text, modifier.then(links), ink)

        return
    }

    FoldedText(text, role, modifier, links)
}

/** Words cut after a few lines, which a touch unfolds. */
@Composable
private fun FoldedText(text: CharSequence, role: NrTextRole, modifier: Modifier = Modifier,
    linksModifier: Modifier = Modifier) {
    val colors = materialAppearance().colors
    // The links of a mention are new objects at each drawing: only the words decide when to fold again.
    val words = text.toString()
    var expanded by rememberSaveable(words) { mutableStateOf(false) }
    var overflows by remember(words) { mutableStateOf(false) }

    Column(modifier) {
        NrText(role, text, linksModifier, options = NrTextOptions(color = colors.ink,
            maxLines = if (expanded) Int.MAX_VALUE else MAX_LINES, overflow = TextOverflow.Ellipsis,
            onTextLayout = { overflows = it.hasVisualOverflow }))

        if (overflows && !expanded) {
            NrText(NrTextRole.Post, stringResource(R.string.ui_post_show_more_label),
                Modifier.padding(top = NrSpace.hair).clip(NrShape.small)
                    .clickable(onClickLabel = stringResource(R.string.ui_post_expand_description)) { expanded = true },
                NrTextOptions(color = colors.accentInk))
        }
    }
}

private const val MESSAGE_LINES = 3
private const val MAX_LINES = 8
