// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/presentation/manga/components/MangaCoverDialog.kt.
// Modified for Novel Realm: the kit's buttons, menu and notices; the cover fitted to the screen without Mihon's zoom,
// and a tap on it or around it closing the sheet as Mihon's; the image picker of the edit action, which Mihon's
// MangaScreen holds, beside the button that opens it.
package com.novelrealm.mobile.feature.novel.cover

import android.content.ActivityNotFoundException
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.novel.asNovelCover
import com.novelrealm.mobile.core.data.card.prints.media.CardMediaRepository
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.menu.NrMenu
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec
import com.novelrealm.mobile.core.designsystem.menu.NrMenuSpec
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeQueue
import com.novelrealm.mobile.core.designsystem.notice.NrSnackbarHost
import com.novelrealm.mobile.core.designsystem.placeholder.LoadingScreen
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.ui.novel.CoverFrame
import com.novelrealm.mobile.core.ui.novel.NovelCover

private const val SCRIM_ALPHA = 0.9f
private const val IMAGE_TYPES = "image/*"

/** Mihon's cover sheet of the novel [novelId], over its page until [onDismiss]: its close button at the start. */
@Composable
fun NovelCoverPanel(novelId: Long, onDismiss: () -> Unit, modifier: Modifier = Modifier,
    viewModel: NovelCoverViewModel =
        viewModel(key = "cover-$novelId", factory = NovelCoverViewModel.factory(novelId))) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val save = rememberCoverSave(viewModel::onAction)

    CoverShare(state, viewModel::onAction)

    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = SCRIM_ALPHA))
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)) {
            val novel = state.novel

            if (novel == null) {
                LoadingScreen()
            } else {
                NovelCover(novel.asNovelCover(), stringResource(R.string.novel_cover_description),
                    Modifier.fillMaxWidth().align(Alignment.Center).padding(NrSpace.lg),
                    CoverFrame(shape = NrShape.tiny, fallbackTitle = novel.title,
                        artworkKey = "${novel.id}"))
            }

            Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding()) {
                NrSnackbarHost(NrNoticeQueue(state.notices) { id, _ ->
                    viewModel.onAction(NovelCoverAction.NoticeDone(id))
                })

                Row(Modifier.fillMaxWidth().padding(NrSpace.sm)) {
                    NrIconButton(NrIconButtonSpec(stringResource(R.string.common_close), Icons.Outlined.Close),
                        onDismiss)
                    Spacer(Modifier.weight(1f))
                    NrIconButton(NrIconButtonSpec(stringResource(R.string.common_share), Icons.Outlined.Share),
                        { viewModel.onAction(NovelCoverAction.Share) })
                    NrIconButton(NrIconButtonSpec(stringResource(R.string.common_save), Icons.Outlined.Save), save)
                    EditCoverButton(state, viewModel::onAction)
                }
            }
        }
    }
}

/**
 * Mihon's edit button: a novel outside the library says it must be added first, a custom cover opens Edit and Delete,
 * and otherwise the picker of the images opens at once.
 */
@Composable
private fun EditCoverButton(state: NovelCoverUiState, onAction: (NovelCoverAction) -> Unit) {
    val latest by rememberUpdatedState(onAction)
    var expanded by remember { mutableStateOf(false) }
    val pick = rememberImagePick { latest(NovelCoverAction.Edit(it)) }
    val edit = { action: EditCoverOption ->
        when (action) {
            EditCoverOption.EDIT -> pick()
            EditCoverOption.DELETE -> latest(NovelCoverAction.DeleteCustomCover)
            EditCoverOption.ADD_TO_LIBRARY -> latest(NovelCoverAction.AddToLibraryFirst)
        }
    }

    val items = listOf(
        NrMenuItemSpec(stringResource(R.string.common_edit), { edit(EditCoverOption.EDIT) }),
        NrMenuItemSpec(stringResource(R.string.common_delete), { edit(EditCoverOption.DELETE) }),
    )

    NrMenu(NrMenuSpec(expanded, items), { expanded = false }) {
        NrIconButton(NrIconButtonSpec(stringResource(R.string.novel_cover_edit_label), Icons.Outlined.Edit), {
            when {
                state.novel?.favorite != true -> edit(EditCoverOption.ADD_TO_LIBRARY)
                state.isCustomCover -> expanded = true
                else -> edit(EditCoverOption.EDIT)
            }
        })
    }
}

/** Mihon's GetContent of an image, which says nothing when no app of the phone picks one. */
@Composable
private fun rememberImagePick(onPick: (Uri) -> Unit): () -> Unit {
    val latest by rememberUpdatedState(onPick)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { latest(it) }
    }

    return {
        try {
            launcher.launch(IMAGE_TYPES)
        } catch (_: ActivityNotFoundException) {
            Unit
        }
    }
}

/** The gallery takes the cover at once from Android 10; before, the member chooses the file. */
@Composable
private fun rememberCoverSave(onAction: (NovelCoverAction) -> Unit): () -> Unit {
    val latest by rememberUpdatedState(onAction)
    val document = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(CardMediaRepository.MIME)) {
        uri -> uri?.let { latest(NovelCoverAction.Save(it)) }
    }

    return {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) latest(NovelCoverAction.Save(null))
        else document.launch(CardMediaRepository.filename(null))
    }
}

/** Starts the share sheet the view model prepared, once. */
@Composable
private fun CoverShare(state: NovelCoverUiState, onAction: (NovelCoverAction) -> Unit) {
    val context = LocalContext.current
    val latest by rememberUpdatedState(onAction)

    SideEffect(state.send) {
        val intent = state.send ?: return@SideEffect

        val opened = try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }

        latest(NovelCoverAction.ShareResult(opened))
    }
}
