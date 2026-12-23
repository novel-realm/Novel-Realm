// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/presentation/manga/MangaNotesScreen.kt and
// components/MangaNotesTextArea.kt.
// Modified for Novel Realm: a plain text field, where the member writes the Markdown the novel page renders, in place
// of the rich text editor, which the app does not have; the notes stop at the length the server keeps.
package com.novelrealm.mobile.feature.novel.notes

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.novelchange.MAX_NOTES_LENGTH
import com.novelrealm.mobile.core.designsystem.appbar.AppBar
import com.novelrealm.mobile.core.designsystem.appbar.AppBarOptions
import com.novelrealm.mobile.core.designsystem.field.NrInlineField
import com.novelrealm.mobile.core.designsystem.field.NrInlineFieldSpec
import com.novelrealm.mobile.core.designsystem.field.NrInlineKind
import com.novelrealm.mobile.core.designsystem.scaffold.Scaffold
import com.novelrealm.mobile.core.designsystem.scaffold.ScaffoldBars
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce

private val TYPING_PAUSE = 250.milliseconds

/** Mihon's notes screen: the novel's notes in one field, written as the member types and when the screen closes. */
@Composable
fun NovelNotesScreen(navigation: NovelNotesNavigation, modifier: Modifier = Modifier,
    viewModel: NovelNotesViewModel = viewModel(factory = NovelNotesViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val bars = ScaffoldBars(topBar = {
        AppBar(stringResource(R.string.novel_edit_notes_label), options = AppBarOptions(navigation.onBack),
            subtitle = state.title)
    })

    Scaffold(modifier, bars = bars) { padding ->
        state.notes?.let { notes ->
            NotesField(notes, { viewModel.onAction(NovelNotesAction.Update(it)) },
                Modifier.padding(padding).consumeWindowInsets(padding).imePadding())
        }
    }
}

@OptIn(FlowPreview::class)
@Composable
private fun NotesField(initial: String, onUpdate: (String) -> Unit, modifier: Modifier = Modifier) {
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initial, TextRange(initial.length)))
    }

    val latest by rememberUpdatedState(onUpdate)
    val focus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focus.requestFocus()
        snapshotFlow { field.text }.debounce(TYPING_PAUSE).collect { latest(it) }
    }

    DisposableEffect(Unit) { onDispose { latest(field.text) } }

    val hint = stringResource(R.string.novel_notes_placeholder)

    Column(modifier.fillMaxSize().padding(NrSpace.lg)) {
        NrInlineField(field, { field = field.edit(it) }, NrInlineFieldSpec(hint, NrInlineKind.Notes),
            Modifier.weight(1f).fillMaxWidth().focusRequester(focus))

        if (nearNotesLimit(field.text.length)) {
            NrText(NrTextRole.Meta, "${field.text.length} / $MAX_NOTES_LENGTH",
                Modifier.align(Alignment.End).padding(top = NrSpace.sm))
        }
    }
}
