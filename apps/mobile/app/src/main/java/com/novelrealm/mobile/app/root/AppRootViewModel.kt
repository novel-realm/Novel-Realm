package com.novelrealm.mobile.app.root

import com.novelrealm.mobile.core.data.composer.ComposerRepository
import android.content.Intent
import android.os.Bundle
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.novelrealm.mobile.core.network.CommunityTerms
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.app.notify.delivery.PushComponentsOwner
import com.novelrealm.mobile.app.notify.display.LOCAL_NOTIFICATION_ID
import com.novelrealm.mobile.app.notify.display.PushTarget
import com.novelrealm.mobile.app.notify.display.pushTargetOf
import com.novelrealm.mobile.app.notify.display.writeTo
import com.novelrealm.mobile.core.data.account.AuthRepository
import com.novelrealm.mobile.core.data.account.UserRepository
import com.novelrealm.mobile.core.data.notification.OpenedPushRepository
import com.novelrealm.mobile.core.data.preferences.OwnBanner
import com.novelrealm.mobile.core.data.preferences.OwnBannerStore
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.preference.settings.AppAppearance
import com.novelrealm.mobile.core.preference.settings.UiPreferences
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import com.novelrealm.mobile.core.network.ApiResult
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val STOP_TIMEOUT_MILLIS = 5_000L
private const val PENDING_TARGET = "pending-notification"

/**
 * Whether the user is signed in, which the root of the app switches on, the theme of the preferences, the sign-out,
 * and the notification the user tapped. The session can end away from here too: the network layer ends it on a 401
 * once the token expired. The ViewModel lives as long as the activity, which hands it the taps it receives.
 *
 * The member's own account is read once per launch through [users]: its banner, kept by [ownBannerStore], themes the
 * app, its avatar is the icon of the Profil tab, and either may have changed on another device since the last launch.
 */
class AppRootViewModel(
    private val authRepository: AuthRepository,
    private val sessionStore: SessionStore,
    uiPreferences: UiPreferences,
    openedPushRepository: () -> OpenedPushRepository,
    private val accountStore: RootAccountStore? = null,
) : ViewModel() {

    // The push components build about ten services: the first frame does not wait for them.
    private val openedPush by lazy(openedPushRepository)
    private val arrival = MutableStateFlow<PushTarget?>(null)
    private val pendingTarget = MutableStateFlow<PushTarget?>(null)
    private val banner = accountStore?.banners?.banner ?: MutableStateFlow(OwnBanner())

    val uiState: StateFlow<AppRootUiState> =
        combine(sessionStore.isAuthenticated, uiPreferences.appearanceChanges(), pendingTarget, banner,
            sessionStore::rootState)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = sessionStore.rootState(sessionStore.isAuthenticated.value, uiPreferences.appearance(),
                    null, banner.value),
            )

    internal val terms = MutableStateFlow<CommunityTerms?>(null)

    init {
        viewModelScope.launch {
            sessionStore.account.collect { account ->
                terms.value?.close()

                val next = account?.let { CommunityTerms { sessionStore.account.value == it } }
                terms.value = next
                CommunityTerms.active = next
            }
        }

        viewModelScope.launch {
            combine(arrival, sessionStore.isAuthenticated) { tap, signedIn -> tap to signedIn }
                .collectLatest { (tap, signedIn) ->
                    pendingTarget.value = if (signedIn && tap != null) resolve(tap) else null
                }
        }

        viewModelScope.launch {
            sessionStore.isAuthenticated.collect { signedIn ->
                val account = accountStore?.users ?: return@collect

                if (signedIn) account.getMe()
            }
        }
    }

    internal suspend fun acceptRules() = accountStore?.composer?.acceptTerms() ?: ApiResult.Error(null, "")

    override fun onCleared() {
        terms.value?.close()
    }

    fun onAction(action: AppRootAction) {
        when (action) {
            AppRootAction.SignOut -> viewModelScope.launch { authRepository.logout() }
            is AppRootAction.OpenNotification -> arrival.value = action.target
            is AppRootAction.NotificationOpened -> opened(action.target)
            is AppRootAction.BannerSampled -> accountStore?.banners?.sampled(action.url, action.seed)
        }
    }

    private suspend fun resolve(tap: PushTarget): PushTarget {
        val viewer = sessionStore.userId()
        val account = tap.recipientId ?: viewer
        val chat = tap.conversationId
        val key = tap.noticeKey ?: "bell-${tap.notificationId}"

        if (tap.notificationId == LOCAL_NOTIFICATION_ID || tap.local) return tap

        return if (chat != null) {
            when (val result = openedPush.chat(chat, tap.recipientId)) {
                is ApiResult.Error -> tap.copy(offline = true)
                is ApiResult.Success -> tap.copy(conversationId = chat.takeIf { result.data })
            }
        } else when (val result = openedPush.open(key, tap.grouped, account)) {
            is ApiResult.Error -> tap.copy(offline = true)
            is ApiResult.Success -> tap.copy(notice = result.data, recipientId = viewer)
        }
    }

    private fun opened(target: PushTarget) {
        pendingTarget.update { pending -> pending.takeUnless { it == target } }
        arrival.value = null
    }

    private fun retainArrival(handle: SavedStateHandle) {
        handle.remove<Bundle>(PENDING_TARGET)?.let { arrival.value = pushTargetOf(Intent().putExtras(it)) }
        handle.setSavedStateProvider(PENDING_TARGET) { arrival.value?.writeTo(Intent())?.extras ?: Bundle() }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                val application = this[APPLICATION_KEY]
                check(application is PushComponentsOwner) { "Push components require the application owner" }
                AppRootViewModel(
                    authRepository = container.authRepository,
                    sessionStore = container.sessionStore,
                    uiPreferences = container.uiPreferences,
                    openedPushRepository = { application.pushComponents.openedPushRepository },
                    accountStore = RootAccountStore(container.ownBannerStore, container.userRepository,
                        container.composer.repository),
                ).apply { retainArrival(createSavedStateHandle()) }
            }
        }
    }
}

private fun SessionStore.rootState(isSignedIn: Boolean, appearance: AppAppearance,
    pendingTarget: PushTarget?, banner: OwnBanner) = AppRootUiState(
    isSignedIn = isSignedIn,
    themeMode = appearance.themeMode,
    accent = appearance.accent,
    themeChoice = appearance.themeChoice,
    pendingTarget = pendingTarget?.takeIf { it.conversationId == null || it.recipientId != null &&
        it.recipientId == userId() },
    accountId = if (isSignedIn) userId() else null,
    ownBanner = banner.takeIf { isSignedIn && it.accountId == userId() },
)

class RootAccountStore(val banners: OwnBannerStore, val users: UserRepository, val composer: ComposerRepository)
