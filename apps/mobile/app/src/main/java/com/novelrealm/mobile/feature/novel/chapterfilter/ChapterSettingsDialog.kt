// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/presentation/manga/ChapterSettingsDialog.kt.
// Modified for Novel Realm: the rows of the novel page of main, ChapterSettingRows, on the novel's own flags; no
// scanlator filter.
package com.novelrealm.mobile.feature.novel.chapterfilter

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmDialog
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmEvents
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmation
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec
import com.novelrealm.mobile.core.designsystem.settingsitem.CheckboxItem
import com.novelrealm.mobile.core.ui.chapterfilter.ChapterTabOptions
import com.novelrealm.mobile.core.ui.chapterfilter.ChapterTabs

@Composable
internal fun ChapterSettingsDialog(novel: Novel, downloadedOnly: Boolean, actions: ChapterSettingsActions) {
    var setAsDefault by rememberSaveable { mutableStateOf(false) }

    if (setAsDefault) SetAsDefaultDialog({ setAsDefault = false }, actions.onSetAsDefault)

    val overflow = listOf(
        NrMenuItemSpec(stringResource(R.string.novel_chapter_settings_set_default_label), { setAsDefault = true }),
        NrMenuItemSpec(stringResource(R.string.common_reset), actions.onResetToDefault),
    )

    ChapterTabs(novel.chapterSettings, actions.onChange, actions.onDismissRequest,
        ChapterTabOptions(downloadedOnly, overflow))
}

@Composable
private fun SetAsDefaultDialog(onDismissRequest: () -> Unit, onConfirm: (applyToLibrary: Boolean) -> Unit) {
    var applyToLibrary by rememberSaveable { mutableStateOf(false) }

    NrConfirmDialog(NrConfirmation(stringResource(R.string.novel_chapter_settings_title),
        stringResource(R.string.novel_chapter_settings_confirm),
        stringResource(R.string.novel_chapter_settings_ok_label)), NrConfirmEvents({
            onConfirm(applyToLibrary)
            onDismissRequest()
        }, onDismissRequest)) {
        CheckboxItem(stringResource(R.string.novel_chapter_settings_library_label), applyToLibrary) {
            applyToLibrary = !applyToLibrary
        }
    }
}
