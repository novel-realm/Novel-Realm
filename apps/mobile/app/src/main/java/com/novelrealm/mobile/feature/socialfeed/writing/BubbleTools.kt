package com.novelrealm.mobile.feature.socialfeed.writing

import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.CloseFullscreen
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.GifBox
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrPillButton
import com.novelrealm.mobile.core.designsystem.button.NrPillSpec
import com.novelrealm.mobile.core.designsystem.button.NrPillStyle
import com.novelrealm.mobile.core.designsystem.button.NrToolButton
import com.novelrealm.mobile.core.designsystem.button.NrToolSpec
import com.novelrealm.mobile.core.designsystem.field.NrBudgetSpec
import com.novelrealm.mobile.core.designsystem.field.NrCharacterRing
import com.novelrealm.mobile.core.designsystem.gesture.compactTouchTarget
import com.novelrealm.mobile.core.designsystem.icon.NrGlyphs
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrDivider
import com.novelrealm.mobile.core.designsystem.veil.NrSpoilerStyle
import com.novelrealm.mobile.core.designsystem.veil.NrSpoilerToggle
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleAction
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleSheet
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleUiState

internal class BubbleTools(val state: BubbleUiState, val send: (BubbleAction) -> Unit, val photo: () -> Unit,
    val mention: () -> Unit) {
    fun open(sheet: BubbleSheet) = send(BubbleAction.Open(sheet))

    fun remove(action: BubbleAction): (() -> Unit)? = if (state.editing) null else ({ send(action) })
}

private data class Tool(@StringRes val label: Int, val icon: ImageVector, val enabled: Boolean, val active: Boolean)

@Composable
internal fun BubbleToolbar(tools: BubbleTools, named: Boolean, modifier: Modifier = Modifier) {
    val gap = NrSocialGeometry.lineGap

    Column(modifier) {
        if (named) NrDivider()

        Row(Modifier.fillMaxWidth().padding(start = gap, end = if (named) gap else NrSpace.md, bottom = NrSpace.xs),
            verticalAlignment = Alignment.CenterVertically) {
            BoxWithConstraints(Modifier.weight(1f)) {
                Row(Modifier.horizontalScroll(rememberScrollState()).widthIn(min = maxWidth),
                    Arrangement.SpaceAround, Alignment.CenterVertically) {
                    AllTools(tools, named)
                }
            }

            if (!named) Publish(tools)
        }
    }
}

@Composable
private fun AllTools(tools: BubbleTools, named: Boolean) {
    val state = tools.state
    val draft = state.draft
    val style = if (named) NrSpoilerStyle.Labelled else NrSpoilerStyle.Icon
    val book = Tool(R.string.feed_tool_novel_label, NrGlyphs.Novel, state.canAnchor,
        state.bookCard != null)
    val reader = Tool(R.string.feed_tool_reader_label, Icons.Outlined.AlternateEmail, true,
        state.suggestions.isOpen || draft.mentions.isNotEmpty())
    val gif = Tool(R.string.ui_gif_label, Icons.Outlined.GifBox, state.canAddGif,
        state.canAddGif && draft.gif != null)

    ToolButton(tools.photoTool(), named, tools.photo)
    ToolButton(gif, named) { tools.open(BubbleSheet.Gif) }
    ToolButton(tools.quoteTool(), named) { tools.open(BubbleSheet.Cards) }
    ToolButton(book, named) { tools.open(BubbleSheet.Book) }

    NrSpoilerToggle(draft.spoiler, if (named) Modifier else Compact, style) {
        tools.send(BubbleAction.ToggleSpoiler)
    }

    ToolButton(reader, named, tools.mention)
}

private fun BubbleTools.photoTool() = Tool(R.string.feed_tool_photo_label, Icons.Outlined.Image,
    state.canAddImages, !state.editing && state.canAnchor && state.draft.images.isNotEmpty())

private fun BubbleTools.quoteTool() = Tool(R.string.feed_tool_quote_label, Icons.Outlined.FormatQuote,
    state.canAddCard, state.canAddCard && state.draft.card != null)

@Composable
internal fun QuickTools(tools: BubbleTools, modifier: Modifier = Modifier) {
    Row(modifier) {
        ToolButton(tools.quoteTool().copy(active = true), false) { tools.open(BubbleSheet.Cards) }
        ToolButton(tools.photoTool().copy(active = true), false, tools.photo)
    }
}

@Composable
private fun ToolButton(tool: Tool, named: Boolean, click: () -> Unit) {
    val label = stringResource(tool.label)

    if (named) {
        NrToolButton(NrToolSpec(label, tool.icon, tool.enabled, highlighted = tool.active), click)
    } else {
        val status = if (tool.enabled) NrButtonStatus.Ready else NrButtonStatus.Disabled

        NrIconButton(NrIconButtonSpec(label, tool.icon, state = status, highlighted = tool.active), click, Compact)
    }
}

@Composable
internal fun ExpandedBar(tools: BubbleTools) {
    Row(Modifier.fillMaxWidth().padding(start = NrSpace.xs, end = NrSpace.md, top = NrSpace.xs, bottom = NrSpace.xs),
        Arrangement.SpaceBetween, Alignment.CenterVertically) {
        ResizeButton(tools, true)
        Publish(tools)
    }
}

@Composable
internal fun ResizeButton(tools: BubbleTools, full: Boolean, modifier: Modifier = Modifier) {
    val label = if (full) R.string.feed_bubble_reduce_description else R.string.feed_bubble_expand_description
    val icon = if (full) Icons.Outlined.CloseFullscreen else Icons.Outlined.OpenInFull

    NrIconButton(NrIconButtonSpec(stringResource(label), icon),
        { tools.send(BubbleAction.Resize(!full)) }, modifier)
}

@Composable
private fun Publish(tools: BubbleTools) {
    val state = tools.state
    val length = state.draft.text.length
    val label = if (state.editing) R.string.common_save else R.string.common_publish

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
        if (length >= PostDraft.COUNTER_FROM) NrCharacterRing(NrBudgetSpec(length, PostDraft.MAX_TEXT))

        NrPillButton(NrPillSpec(stringResource(label), NrPillStyle.Accent,
            enabled = state.canPublish, busy = state.publishing && !state.editing),
            { tools.send(BubbleAction.Publish) })
    }
}

private val Compact = Modifier.compactTouchTarget(NrSize.touch, NrSocialGeometry.action)
