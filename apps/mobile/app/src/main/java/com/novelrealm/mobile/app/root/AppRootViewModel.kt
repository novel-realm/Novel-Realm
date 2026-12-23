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
import com.novelrealm.mobile.core.data.account.UserRepository
import com.novelrealm.mobile.core.data.notification.OpenedPushRepository
import com.novelrealm.mobile.core.data.shade.LOCAL_NOTIFICATION_ID
import com.novelrealm.mobile.core.data.shade.PushTarget
import com.novelrealm.mobile.core.data.shade.pushTargetOf
import com.novelrealm.mobile.core.data.shade.writeTo
import com.novelrealm.mobile.core.data.preferences.OwnBanner
import com.novelrealm.mobile.core.data.preferences.OwnBannerStore
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.profile
import com.novelrealm.mobile.core.preference.settings.AppAppearance
import com.novelrealm.mobile.core.preference.settings.UiPreferences
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.isConnectionFailure
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val STOP_TIMEOUT_MILLIS = 5_000L
private const val PENDING_TARGET = "pending-notification"

/**
 * Whether the user is signed in, which the root of the app switches on, the theme of the preferences, and the
 * notification the user tapped. The session can end away from here too: the network layer ends it on a 401
 * once the token expired. The ViewModel lives as long as the activity, which hands it the taps it receives.
 *
 * The member's own account is read once per launch through [users]: its banner, kept by [ownBannerStore], themes the
 * app, its avatar is the icon of the Profil tab, and either may have changed on another device since the last launch.
 */
class AppRootViewModel(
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
        combine(sessionStore.isAuthenticated, uiPreferences.appearanceChanges(), pendingTarget, banner) {
            signedIn, _, target, ownBanner ->
            // The theme of the account the screen is for, whichever of the two changes was heard first
            sessionStore.rootState(signedIn, uiPreferences.appearance(), target, ownBanner)
        }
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
                    val target = if (signedIn && tap != null) resolve(tap) else null
                    pendingTarget.value = target

                    if (signedIn && target == null) arrival.compareAndSet(tap, null)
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
            is AppRootAction.OpenNotification -> arrival.value = action.target
            is AppRootAction.NotificationOpened -> opened(action.target)
            is AppRootAction.BannerSampled -> accountStore?.banners?.sampled(action.url, action.seed)
        }
    }

    /**
     * Where [tap] leads, or null when it names a book of another profile. The profile is the one of the session, since
     * a cold start receives the tap before it opened any database.
     */
    private suspend fun resolve(tap: PushTarget): PushTarget? {
        val chat = tap.conversationId

        return when {
            tap.profile != null -> tap.takeIf { it.profile == sessionStore.account.value.profile.name }
            tap.notificationId == LOCAL_NOTIFICATION_ID -> tap
            chat != null -> when (val result = openedPush.chat(chat, tap.recipientId)) {
                is ApiResult.Error -> tap.copy(failure = result)
                is ApiResult.Success -> tap.copy(conversationId = result.data?.id, peerId = result.data?.member?.id)
            }
            else -> resolveNotice(tap)
        }
    }

    /**
     * The server says whether the notice still leads somewhere for this member. Out of its reach, the chapter the alert
     * named opens as the phone has it, and the notice stays unread; any other page needs the server.
     */
    private suspend fun resolveNotice(tap: PushTarget): PushTarget {
        val viewer = sessionStore.userId()
        val key = tap.noticeKey ?: "bell-${tap.notificationId}"

        return when (val result = openedPush.open(key, tap.grouped, tap.recipientId ?: viewer)) {
            is ApiResult.Error ->
                if (result.isConnectionFailure && tap.chapter != null) tap else tap.copy(failure = result)
            is ApiResult.Success -> tap.copy(notice = result.data, recipientId = viewer, chapter = null)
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
