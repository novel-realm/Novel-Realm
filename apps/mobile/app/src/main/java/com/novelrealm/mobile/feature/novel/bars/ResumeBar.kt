// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, the start and resume button of app/src/main/java/eu/kanade/presentation/manga/
// MangaScreen.kt.
// Modified for Novel Realm: the bar of the novel page of main, ResumeBar, its button and the locate button retyped to
// the phone's chapter.
package com.novelrealm.mobile.feature.novel.bars

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrDivider
import com.novelrealm.mobile.core.designsystem.surface.NrSurface
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceSpec
import com.novelrealm.mobile.core.ui.novel.formatChapterNumber

/** Mihon's next chapter to read, and whether the member began the novel: "Start" before, "Resume" after. */
data class ResumeTarget(val chapter: Chapter, val started: Boolean)

/** [onLocate] is null when the filters hide the chapter, which leaves nothing to scroll to. */
data class ResumeActions(val onResume: () -> Unit, val onLocate: (() -> Unit)?)

@Composable
internal fun ResumeBar(target: ResumeTarget, actions: ResumeActions, modifier: Modifier = Modifier) {
    val number = target.chapter.takeIf { it.isRecognizedNumber }?.let { formatChapterNumber(it.chapterNumber) }
    val label = when {
        !target.started -> stringResource(R.string.novel_resume_start_label)
        number != null -> stringResource(R.string.novel_resume_chapter_label, number)
        else -> stringResource(R.string.novel_resume_label)
    }

    NrSurface(NrSurfaceSpec(shape = NrShape.none), modifier.fillMaxWidth()) {
        Column(Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))) {
            NrDivider()
            Row(Modifier.fillMaxWidth().padding(horizontal = NrSpace.lg, vertical = NrSpace.sm),
                horizontalArrangement = Arrangement.spacedBy(NrSpace.sm),
                verticalAlignment = Alignment.CenterVertically) {
                NrButton(NrButtonSpec(label, icon = Icons.Filled.PlayArrow), actions.onResume, Modifier.weight(1f))

                actions.onLocate?.let { locate ->
                    val description = if (number == null) stringResource(R.string.novel_locate_description)
                        else stringResource(R.string.novel_locate_chapter_description, number)

                    NrIconButton(NrIconButtonSpec(description, Icons.Outlined.MyLocation), locate)
                }
            }
        }
    }
}
