// Adapted from Mihon's ChapterSettingsDialog.kt at 6770b88, Apache License 2.0.
package com.novelrealm.mobile.core.ui.chapterfilter

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec
import com.novelrealm.mobile.core.designsystem.sheet.TabbedDialog
import com.novelrealm.mobile.core.designsystem.sheet.TabbedDialogOptions
import com.novelrealm.mobile.core.designsystem.sheet.TabbedDialogPaddings
import com.novelrealm.mobile.core.preference.chapter.ChapterFlagChange
import com.novelrealm.mobile.core.preference.chapter.ChapterSettings

/** Only the novel page offers display settings and writes defaults. */
internal class ChapterTabOptions(val downloadedOnly: Boolean, val overflow: List<NrMenuItemSpec>)

@Composable
internal fun ChapterTabs(settings: ChapterSettings, change: (ChapterFlagChange) -> Unit,
    dismiss: () -> Unit, pageOptions: ChapterTabOptions? = null) {
    val tabs = if (pageOptions == null) listOf(stringResource(R.string.ui_attachment_filter_label),
        stringResource(R.string.ui_attachment_sort_label)) else null
    val options = TabbedDialogOptions(tabTitles = tabs, overflow = pageOptions?.overflow.orEmpty())

    TabbedDialog(dismiss, options = options) { page ->
        Column(Modifier.padding(vertical = TabbedDialogPaddings.Vertical).verticalScroll(rememberScrollState())) {
            when (page) {
                0 -> FilterPage(settings, pageOptions?.downloadedOnly == true, change)
                1 -> SortPage(settings, change)
                2 -> DisplayPage(settings, change)
            }
        }
    }
}
