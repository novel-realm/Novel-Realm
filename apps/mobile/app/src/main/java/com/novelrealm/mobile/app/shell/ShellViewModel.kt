package com.novelrealm.mobile.app.shell

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.EventKind
import com.novelrealm.mobile.core.data.libraryupdate.run.LibraryUpdateRepository
import com.novelrealm.mobile.core.data.messages.MessagingLiveRepository
import com.novelrealm.mobile.core.data.notification.NotificationRepository
import com.novelrealm.mobile.core.data.preferences.OwnAvatar
import com.novelrealm.mobile.core.data.preferences.OwnAvatarStore
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.syncschedule.AppForeground
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the badges of the tabs count: the new chapters not seen yet and the extensions to update, as Mihon's. */
class TabCounts(val newChapters: Flow<Long>, val extensionUpdates: Flow<Int>)

/**
 * The count of the bell badge, asked once each time the app comes to the [foreground], and again when a push arrives
 * while the app is open or the inbox is refreshed, rather than polled or asked on a change of tab. A failure keeps the
 * previous count: a stale number beats a badge that blinks with the network. The avatar is the one the device kept for
 * the signed-in account, never another account's. The [counts] of the tabs come when they are known: nothing else
 * waits for them.
 */
class ShellViewModel(
    private val notificationRepository: NotificationRepository,
    private val sessionStore: SessionStore,
    ownAvatarStore: OwnAvatarStore,
    private val messaging: MessagingLiveRepository,
    counts: TabCounts,
    foreground: AppForeground? = null,
) : ViewModel() {
    private val messageUnread = messaging.unreadConversations

    val uiState: StateFlow<ShellUiState> = combine(notificationRepository.unread, sessionStore.pseudo,
        ownAvatarStore.avatar, messageUnread, sessionStore.account) { unread, pseudo, avatar, messages, _ ->
        state(unread, pseudo, avatar, messages)
    }.combine(counts.newChapters) { state, unseen -> state.copy(newUpdates = unseen) }
        .combine(counts.extensionUpdates.onStart { emit(0) }) { state, count -> state.copy(extensionUpdates = count) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, state(notificationRepository.unread.value,
            sessionStore.pseudo.value, ownAvatarStore.avatar.value, messageUnread.value))

    private var watch: Job? = null

    init {
        viewModelScope.launch { foreground?.entries?.collect { refreshBell() } }
    }

    fun onAction(action: ShellAction) {
        when (action) {
            ShellAction.Watch -> if (watch?.isActive != true) watch = viewModelScope.launch {
                messaging.events.filter { it.kind != EventKind.TYPING }.collect { messaging.unread() }
            }
            ShellAction.Unwatch -> watch?.cancel()
        }
    }

    private suspend fun refreshBell() {
        notificationRepository.unreadCount()
        messaging.unread()
    }

    private fun state(unread: Long, pseudo: String?, avatar: OwnAvatar, messages: Long): ShellUiState {
        val accountId = sessionStore.userId()
        val own = avatar.takeIf { accountId != null && it.accountId == accountId }

        return ShellUiState(unread, accountId, own?.pseudo ?: pseudo, own?.url, messages)
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                val counts = TabCounts(LibraryUpdateRepository(container.libraryPreferences).unseen,
                    container.extensionUpdateCount)

                ShellViewModel(container.notificationRepository, container.sessionStore, container.ownAvatarStore,
                    container.messagingLiveRepository, counts, container.foreground)
            }
        }
    }
}
