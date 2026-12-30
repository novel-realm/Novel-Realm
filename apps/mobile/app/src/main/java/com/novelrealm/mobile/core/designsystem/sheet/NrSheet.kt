// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.

package com.novelrealm.mobile.core.designsystem.sheet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.appbar.AppBar
import com.novelrealm.mobile.core.designsystem.appbar.AppBarOptions
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec
import com.novelrealm.mobile.core.designsystem.menu.NrMenuRow
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetExit
import com.novelrealm.mobile.core.designsystem.sheetmotion.rememberSheetExit
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

private val HANDLED_TITLE = 14.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NrSheet(sheet: NrSheetSpec, onDismiss: () -> Unit, modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit) =
    materialAppearance().NrSheet(sheet, onDismiss, modifier, content)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NrAppearance.NrSheet(sheet: NrSheetSpec, onDismiss: () -> Unit, modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit) =
    this.NrSheet(sheet, rememberSheetExit(onDismiss), modifier, content)

/** A sheet whose screen or whose buttons hold the [exit]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NrSheet(sheet: NrSheetSpec, exit: NrSheetExit, modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit) =
    materialAppearance().NrSheet(sheet, exit, modifier, content)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NrAppearance.NrSheet(sheet: NrSheetSpec, exit: NrSheetExit, modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit) {
    val anchors = SheetAnchors(sheet.dismissible, sheet.allowPartial, sheet.initiallyExpanded)
    this.AdaptiveSheetSurface(exit, anchors, modifier) {
        Column(Modifier.fillMaxWidth().semantics { paneTitle = sheet.title }) {
            val leaving = exit.takeIf { sheet.dismissible }

            when {
                sheet.handled -> HandledTitle(sheet.title, leaving)
                sheet.titled -> NrSheetTitle(sheet.title, leaving)
            }

            content()
        }
    }
}

@Composable
internal fun NrSheetTitle(title: String, exit: NrSheetExit?) {
    NrSheetHeader(title) {
        if (exit != null) NrIconButton(NrIconButtonSpec(stringResource(R.string.common_close), Icons.Rounded.Close),
            { exit.leave() })
    }
}

@Composable
private fun HandledTitle(title: String, exit: NrSheetExit?) = Box {
    Box(Modifier.padding(NrSpace.xs, HANDLED_TITLE, NrSpace.xs, NrSpace.none)) { NrSheetTitle(title, exit) }
    Column(Modifier.fillMaxWidth()) { NrSheetHandle() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NrSheetHeader(title: String, actions: @Composable RowScope.() -> Unit) {
    AppBar(titleContent = {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            NrText(NrTextRole.Title, title, Modifier.align(Alignment.CenterVertically))
            Spacer(Modifier.weight(1f))

            // The app bar insets its title slot by 4 dp more than its action slot.
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
                Row(Modifier.align(Alignment.CenterVertically).offset(x = NrSpace.xs), content = actions)
            }
        }
    }, options = AppBarOptions(windowInsets = WindowInsets(0)))
}

/** A lazy list needs a bounded viewport even when the keyboard leaves too little room for the form around it. */
@Composable
internal fun NrSheetForm(header: @Composable () -> Unit, modifier: Modifier = Modifier,
    footer: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val viewport = constraints.maxHeight

        Layout(modifier = Modifier.verticalScroll(rememberScrollState()), content = {
            Box { header() }
            Column(content = content)
            Box { footer() }
        }) { children, bounds ->
            val headerRow = children.first().measure(bounds)
            val footerRow = children.last().measure(bounds)
            val room = viewport - headerRow.height - footerRow.height
            val minimum = minOf(viewport, NrSize.expandedBar.roundToPx())
            val body = children[1].measure(bounds.copy(maxHeight = maxOf(room, minimum)))

            layout(bounds.maxWidth, headerRow.height + body.height + footerRow.height) {
                headerRow.placeRelative(0, 0)
                body.placeRelative(0, headerRow.height)
                footerRow.placeRelative(0, headerRow.height + body.height)
            }
        }
    }
}

/** The bar at the top of a sheet without title, which says it drags down to close. */
@Composable
fun ColumnScope.NrSheetHandle(modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = NrSharedTokens.Opacity.disabledInk)

    Box(modifier.align(Alignment.CenterHorizontally).padding(vertical = NrSpace.md)
        .size(NrSize.iconState, NrSpace.xs).background(ink, NrShape.pill))
}

@Composable
internal fun ColumnScope.NrSheetActions(rows: List<NrMenuItemSpec>, close: () -> Unit,
    header: @Composable (() -> Unit)? = null) {
    NrSheetHandle()

    Column(Modifier.verticalScroll(rememberScrollState())) {
        header?.invoke()

        val item = Modifier.fillMaxWidth().heightIn(min = NrSize.row).padding(horizontal = NrSpace.lg)

        rows.forEach { row -> NrMenuRow(row.copy(labelRole = NrTextRole.Body), close, item) }

        Spacer(Modifier.navigationBarsPadding().height(NrSpace.sm))
    }
}
