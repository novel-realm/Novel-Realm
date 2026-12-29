package com.novelrealm.mobile.core.ui.emoji.picker

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.field.NrPillSearchField
import com.novelrealm.mobile.core.designsystem.field.NrPillSearchSpec
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.sheet.PartialSheet
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetExit
import com.novelrealm.mobile.core.designsystem.sheetmotion.rememberSheetExit
import com.novelrealm.mobile.core.designsystem.spacing.NrEmojiGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.ui.emoji.palette.EmojiCategory
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionPalette
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionTarget
import kotlinx.coroutines.launch

private const val HANDLE_ALPHA = 0.4f
private val HandleWidth = NrSpace.section
private val HandleHeight = NrSpace.xs

/** On a tablet the sheet is a dialog, which would otherwise take the whole height of the screen. */
private val PickerMaxHeight = NrEmojiGeometry.pickerHeight

/**
 * The full emoji picker, the same for the paragraphs, the comments and the messages: a sheet that opens at half the
 * height, a search field, the categories as tabs over pages swiped sideways, the reader's frequent emoji first. The
 * caller closes it from [ReactionTarget.onPick].
 */
@Composable
fun EmojiPickerSheet(palette: ReactionPalette, target: ReactionTarget, onDismiss: () -> Unit,
    modifier: Modifier = Modifier) =
    materialAppearance().EmojiPickerSheet(palette, target, rememberSheetExit(onDismiss), modifier)

@Composable
fun NrAppearance.EmojiPickerSheet(palette: ReactionPalette, target: ReactionTarget, exit: NrSheetExit,
    modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }

    this.PartialSheet(exit, expanded, modifier) {
        EmojiPicker(palette, target, onExpand = { expanded = true })
    }
}

@Composable
private fun EmojiPicker(palette: ReactionPalette, target: ReactionTarget, onExpand: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val haptics = rememberNrHaptics()
    val selected = target.selected
    val actions = EmojiGridActions(
        selected = selected,
        onPick = { emoji ->
            haptics.confirm()

            if (emoji !in selected) palette.events.onUse(emoji)
            target.onPick(emoji)
        },
        onTone = palette.events.onTone,
    )

    Column(Modifier.fillMaxWidth().heightIn(max = PickerMaxHeight).fillMaxHeight()) {
        DragHandle()
        // The field does not take the keyboard on opening: the picker opens to react with a tap, and a keyboard
        // popping up would cover half of the emoji. Touching it takes the focus and expands the sheet.
        NrPillSearchField(query, { value ->
            query = value
            palette.events.onSearch(value)
        }, NrPillSearchSpec(stringResource(R.string.ui_emoji_search_hint), onFocus = onExpand),
            Modifier.padding(horizontal = NrSpace.md))

        if (query.isBlank()) {
            CategoryPager(palette, actions)
        } else {
            val results = palette.results.takeIf { it.query == query }

            EmojiSearchGrid(query, results?.choices, actions)
        }
    }
}

@Composable
private fun ColumnScope.DragHandle() {
    Box(
        Modifier
            .align(Alignment.CenterHorizontally)
            .padding(vertical = NrSpace.sm)
            .size(HandleWidth, HandleHeight)
            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = HANDLE_ALPHA), CircleShape),
    )
}

@Composable
private fun ColumnScope.CategoryPager(palette: ReactionPalette, actions: EmojiGridActions) {
    val categories = EmojiCategory.entries
    val pager = rememberPagerState { categories.size }
    val scope = rememberCoroutineScope()

    EmojiCategoryTabs(
        selected = pager.currentPage,
        onSelect = { page -> scope.launch { pager.animateScrollToPage(page) } },
        modifier = Modifier.padding(horizontal = NrSpace.sm),
    )

    HorizontalPager(
        state = pager,
        beyondViewportPageCount = 1,
        key = { page -> categories[page].name },
        modifier = Modifier.fillMaxWidth().weight(1f),
    ) { page ->
        EmojiGrid(palette.page(categories[page]), actions)
    }
}
