package com.novelrealm.mobile.core.ui.attachment.quote

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonKind
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.paging.NrLoadingFooter
import com.novelrealm.mobile.core.designsystem.paging.NrPageError
import com.novelrealm.mobile.core.designsystem.settingsitem.CheckboxItem
import com.novelrealm.mobile.core.designsystem.settingsitem.CheckboxItemSpec
import com.novelrealm.mobile.core.designsystem.sheet.AdaptiveSheet
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrDivider
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.attachment.drawer.DrawerEmpty

@Composable
internal fun QuoteFilters(state: QuoteDrawerState, dismiss: () -> Unit) {
    val title = stringResource(R.string.ui_attachment_novels_title)

    AdaptiveSheet(dismiss) {
        Column(Modifier.semantics { paneTitle = title }) {
            Row(Modifier.fillMaxWidth().heightIn(min = NrSize.field).padding(start = NrSpace.xxl, end = NrSpace.md),
                verticalAlignment = Alignment.CenterVertically) {
                NrText(NrTextRole.Item, title, Modifier.weight(1f).semantics { heading() },
                    NrTextOptions(MaterialTheme.colorScheme.primary))
                NrButton(NrButtonSpec(stringResource(R.string.common_reset), NrButtonKind.Text), state::reset)
            }

            NrDivider()

            val novels = state.novels
            val error = state.countError

            when {
                error != null -> NrPageError(error.resolve(), state::filters)
                novels == null -> NrLoadingFooter()
                novels.isEmpty() -> DrawerEmpty(stringResource(R.string.ui_attachment_quotes_empty))
                else -> LazyColumn(contentPadding = PaddingValues(top = NrSpace.sm, bottom = NrSpace.xxl)) {
                    items(novels, key = { it.novelId }) { novel ->
                        val selected = novel.novelId in state.selection.novels

                        CheckboxItem(CheckboxItemSpec(novel.novelTitle, selected, novel.count)) {
                            state.toggle(novel.novelId)
                        }
                    }
                }
            }
        }
    }
}
