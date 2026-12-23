package com.novelrealm.mobile.feature.profile.shelf

import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.SharedShelfNovelResponse
import com.novelrealm.mobile.core.data.paging.ListSlice
import com.novelrealm.mobile.core.data.account.MemberRepository
import com.novelrealm.mobile.core.network.map
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.ui.backstack.toRoute
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.profile.paging.ProfilePager
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

sealed interface SharedShelfAction {
    data class Load(val first: Boolean) : SharedShelfAction

    /** The member came back to the shelf, which reads again the pages it shows. */
    data object Returned : SharedShelfAction
}

class SharedShelfViewModel(memberId: Long, shelfId: Long, members: MemberRepository, display: LibraryPreferences) :
    ViewModel() {
    private val layout = display.displayMode.get()
    private val pager = ProfilePager(viewModelScope, SharedShelfNovelResponse::entryId) { cursor ->
        members.shelf(memberId, shelfId, cursor).map { ListSlice(it.items, it.nextCursor) }
    }

    val uiState: StateFlow<SharedShelfUiState> = pager.page.map { SharedShelfUiState(it, layout) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, SharedShelfUiState(pager.page.value, layout))

    init {
        pager.load(true)
    }

    fun onAction(action: SharedShelfAction) {
        when (action) {
            is SharedShelfAction.Load -> pager.load(action.first)
            SharedShelfAction.Returned -> pager.refresh()
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                val route = createSavedStateHandle().toRoute<SharedShelfRoute>()
                SharedShelfViewModel(route.userId, route.shelfId, container.memberRepository,
                    container.libraryPreferences)
            }
        }
    }
}
