// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.core.designsystem.pager

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabIndicatorScope
import androidx.compose.material3.TabPosition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.novelrealm.mobile.core.designsystem.appbar.pageChromeColor
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.tabs.CountedTab
import com.novelrealm.mobile.core.designsystem.tabs.TabText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val SHARED_WIDTH_TABS = 3
private val INDICATOR_HEIGHT = 3.dp

/**
 * [accent] colours the indicator, [pinned] says the row sits under the top bar, where a hairline parts it from the
 * content, [scrollable] keeps a few tabs at the width of their labels from the start, as Mihon's categories, rather
 * than sharing the width, and [onReselect] receives a tap on the tab already shown. [quiet] leaves the accent to the
 * indicator alone, as X does: the label shown is in the ink colour, the others muted.
 */
data class NrPagerTabs(
    val tabs: List<CountedTab>,
    val pager: PagerState,
    val accent: Color = Color.Unspecified,
    val pinned: Boolean = false,
    val quiet: Boolean = false,
    val scrollable: Boolean = false,
    val onReselect: (Int) -> Unit = {},
)

/** A tab row over a pager whose indicator follows the finger, from one label to the next. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NrPagerTabRow(spec: NrPagerTabs, modifier: Modifier = Modifier) {
    if (spec.tabs.isEmpty()) return

    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val haptics = rememberNrHaptics()
    val accent = spec.accent.takeOrElse { colors.primary }
    val selected = spec.pager.currentPage.coerceIn(spec.tabs.indices)
    val container = pageChromeColor()
    val shownInk = if (spec.quiet) colors.onSurface else accent
    val otherInk = if (spec.quiet) colors.onSurfaceVariant else colors.onSurface
    val indicator: @Composable TabIndicatorScope.() -> Unit = { PagerIndicator(spec.pager, accent) }
    val tabs: @Composable () -> Unit = {
        spec.tabs.forEachIndexed { index, tab ->
            Tab(selected = selected == index, enabled = tab.enabled, onClick = { spec.open(index, selected, scope) },
                text = { TabText(tab.title, tab.count) }, selectedContentColor = shownInk,
                unselectedContentColor = otherInk)
        }
    }

    LaunchedEffect(spec.pager) { snapshotFlow { spec.pager.settledPage }.drop(1).collect { haptics.tick() } }

    Column(modifier.fillMaxWidth().background(container)) {
        if (spec.sharesWidth) {
            PrimaryTabRow(selected, containerColor = container, indicator = indicator, divider = {}, tabs = tabs)
        } else {
            PrimaryScrollableTabRow(selected, containerColor = container, edgePadding = NrSpace.none,
                indicator = indicator, divider = {}, tabs = tabs)
        }

        val hairline = if (spec.pinned) colors.outlineVariant else Color.Transparent
        Box(Modifier.fillMaxWidth().height(NrLayout.hairline).background(hairline))
    }
}

private val NrPagerTabs.sharesWidth: Boolean get() = !scrollable && tabs.size <= SHARED_WIDTH_TABS

/** Scrolls to the tab at [index], or hands a tap on the [selected] one to [NrPagerTabs.onReselect]. */
private fun NrPagerTabs.open(index: Int, selected: Int, scope: CoroutineScope) {
    if (index == selected) onReselect(index) else scope.launch { pager.animateScrollToPage(index) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TabIndicatorScope.PagerIndicator(pager: PagerState, color: Color) {
    val shape = RoundedCornerShape(topStart = INDICATOR_HEIGHT, topEnd = INDICATOR_HEIGHT)
    Box(Modifier.tabIndicatorLayout { measurable, constraints, positions ->
        val page = pager.currentPage.coerceIn(positions.indices)
        val fraction = pager.currentPageOffsetFraction
        val next = (if (fraction > 0f) page + 1 else page - 1).coerceIn(positions.indices)
        val from = positions[page]
        val to = positions[next]
        val progress = abs(fraction)
        val width = lerp(from.labelWidth, to.labelWidth, progress)
        val left = lerp(from.labelLeft, to.labelLeft, progress)
        val bar = measurable.measure(Constraints.fixed(width.roundToPx(), INDICATOR_HEIGHT.roundToPx()))
        // A scrolling row hands over the width of the label shown, and centres the indicator in its tab
        val centred = ((from.width.roundToPx() - constraints.maxWidth) / 2).coerceAtLeast(0)

        layout(constraints.maxWidth, constraints.maxHeight) {
            bar.place(left.roundToPx() - centred, constraints.maxHeight - bar.height)
        }
    }.background(color, shape))
}

@OptIn(ExperimentalMaterial3Api::class)
private val TabPosition.labelWidth: Dp get() = if (contentWidth > 0.dp) contentWidth else width

@OptIn(ExperimentalMaterial3Api::class)
private val TabPosition.labelLeft: Dp get() = left + (width - labelWidth) / 2
