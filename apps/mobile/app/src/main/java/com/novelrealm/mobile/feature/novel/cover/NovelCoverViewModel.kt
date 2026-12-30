// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/manga/MangaCoverViewModel.kt.
// Modified for Novel Realm: the share and the save of the app's card media; the custom cover through EditCustomCover,
// which the sync carries; the notices of the kit rather than a snackbar host.
package com.novelrealm.mobile.feature.novel.cover

import android.graphics.Bitmap
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novel.asNovelCover
import com.novelrealm.mobile.core.data.novelpage.NovelPageRepository
import com.novelrealm.mobile.core.data.card.prints.media.CardMediaRepository
import com.novelrealm.mobile.core.data.card.prints.media.CardShipment
import com.novelrealm.mobile.core.data.synccover.EditCustomCover
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.di.appContainer
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

/** Mihon's cover sheet: the novel's cover in full, shared, saved, or replaced by an image of the phone. */
class NovelCoverViewModel(
    novelId: Long,
    page: NovelPageRepository,
    private val media: CardMediaRepository,
    private val covers: EditCustomCover,
) : ViewModel() {

    private val local = MutableStateFlow(NovelCoverUiState())

    val uiState: StateFlow<NovelCoverUiState> = combine(page.novel(novelId), local) { novel, state ->
        state.copy(novel = novel)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT.inWholeMilliseconds), NovelCoverUiState())

    fun onAction(action: NovelCoverAction) {
        when (action) {
            NovelCoverAction.Share -> run(R.string.novel_cover_share_failed_message) { bitmap ->
                val intent = media.share(CardShipment(listOf(bitmap), null, ""))

                local.update { it.copy(send = intent) }
            }
            is NovelCoverAction.Save -> run(R.string.novel_cover_save_failed_message) { bitmap ->
                media.save(listOf(bitmap), null, action.document)
                notify(R.string.novel_cover_saved_message)
            }
            is NovelCoverAction.Edit -> edit { novel -> covers.edit(novel, action.image) }
            NovelCoverAction.DeleteCustomCover -> edit { novel ->
                covers.delete(novel)
                true
            }
            NovelCoverAction.AddToLibraryFirst -> notify(R.string.novel_cover_add_first_message)
            is NovelCoverAction.ShareResult -> {
                local.update { it.copy(send = null) }

                if (!action.opened) notify(R.string.novel_cover_share_failed_message)
            }
            is NovelCoverAction.NoticeDone -> local.update { state ->
                state.copy(notices = state.notices.filterNot { it.id == action.id })
            }
        }
    }

    private fun edit(block: suspend (Novel) -> Boolean) {
        val novel = uiState.value.novel ?: return

        viewModelScope.launch {
            val done = try {
                block(novel)
            } catch (_: IOException) {
                false
            } catch (_: SecurityException) {
                false
            }

            notify(if (done) R.string.novel_cover_updated_message else R.string.novel_cover_update_failed_message)
        }
    }

    /** Loads the cover the novel shows, its custom cover first, then runs [block] on it; a failure says [failure]. */
    private fun run(@StringRes failure: Int, block: suspend (Bitmap) -> Unit) {
        val cover = uiState.value.novel?.asNovelCover() ?: return

        viewModelScope.launch {
            local.update { it.copy(busy = true) }

            val done = try {
                val bitmap = media.image(cover, enlarge = false)

                bitmap?.let { block(it) }
                bitmap != null
            } catch (_: IOException) {
                false
            } catch (_: SecurityException) {
                false
            }

            local.update { it.copy(busy = false) }

            if (!done) notify(failure)
        }
    }

    private fun notify(@StringRes message: Int) {
        val notice = NrNotice(UUID.randomUUID().toString(), UiText.Resource(message), withDismissAction = true)

        local.update { it.copy(notices = it.notices + notice) }
    }

    companion object {
        private val STOP_TIMEOUT = 5.seconds

        fun factory(novelId: Long) = viewModelFactory {
            initializer {
                val container = appContainer()

                NovelCoverViewModel(novelId, container.novelPages.page, container.cardMediaRepository,
                    container.editCustomCover)
            }
        }
    }
}
