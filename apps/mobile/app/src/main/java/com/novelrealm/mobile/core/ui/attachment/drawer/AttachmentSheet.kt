package com.novelrealm.mobile.core.ui.attachment.drawer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.field.NrPillSearchField
import com.novelrealm.mobile.core.designsystem.field.NrPillSearchSpec
import com.novelrealm.mobile.core.designsystem.keyboard.NrFieldFocus
import com.novelrealm.mobile.core.designsystem.keyboard.NrSheetField
import com.novelrealm.mobile.core.designsystem.keyboard.nrFieldFocus
import com.novelrealm.mobile.core.designsystem.keyboard.rememberFieldFocus
import com.novelrealm.mobile.core.designsystem.sheet.NrSheet
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetForm
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetSpec
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetExit
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole

private const val SHEET_HEIGHT = 0.94f

internal class DrawerSearch(val hint: String, val query: String, val change: (String) -> Unit,
    val filter: DrawerFilter? = null)

internal class DrawerFilter(val label: String, val active: Boolean, val open: () -> Unit)

@Composable
internal fun AttachmentSheet(title: String, search: DrawerSearch, exit: NrSheetExit,
    content: @Composable ColumnScope.() -> Unit) {
    val focus = rememberFieldFocus()

    NrSheet(NrSheetSpec(title, initiallyExpanded = true, allowPartial = false, titled = false), exit) {
        NrSheetForm(header = { DrawerHeader(title, search, focus, exit) },
            modifier = Modifier.fillMaxHeight(SHEET_HEIGHT), content = content)
    }
}

@Composable
private fun DrawerHeader(title: String, search: DrawerSearch, focus: NrFieldFocus,
    exit: NrSheetExit) {
    Column {
        Row(Modifier.fillMaxWidth().padding(start = NrSpace.xl, top = NrSpace.md, end = NrSpace.xs),
            verticalAlignment = Alignment.CenterVertically) {
            NrText(NrTextRole.Title, title, Modifier.weight(1f))
            NrIconButton(NrIconButtonSpec(stringResource(R.string.common_close), Icons.Outlined.Close),
                { exit.leave() })
        }

        val end = if (search.filter == null) NrSpace.xl else NrSpace.xs + NrSpace.hair
        Row(Modifier.fillMaxWidth().padding(start = NrSpace.xl, top = NrSpace.sm, end = end, bottom = NrSpace.sm),
            horizontalArrangement = Arrangement.spacedBy(NrSpace.xs), verticalAlignment = Alignment.CenterVertically) {
            val field = NrPillSearchSpec(search.hint, onSearch = { focus.editor = null }, inSheet = true)

            NrPillSearchField(search.query, search.change, field,
                Modifier.weight(1f).nrFieldFocus(focus, NrSheetField.Search))

            search.filter?.let { FilterButton(it, focus) }
        }
    }
}

@Composable
private fun FilterButton(filter: DrawerFilter, focus: NrFieldFocus) {
    val manager = LocalFocusManager.current
    val active = stringResource(R.string.ui_attachment_filtered_state)
    val button = NrIconButtonSpec(filter.label, Icons.Outlined.FilterList, highlighted = filter.active)

    NrIconButton(button, {
        focus.editor = null
        manager.clearFocus()
        filter.open()
    }, Modifier.semantics { if (filter.active) stateDescription = active })
}

@Composable
internal fun DrawerEmpty(text: String) {
    NrText(NrTextRole.Post, text, Modifier.fillMaxWidth().padding(horizontal = NrSpace.xl, vertical = NrSpace.hero),
        NrTextOptions(MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center))
}
