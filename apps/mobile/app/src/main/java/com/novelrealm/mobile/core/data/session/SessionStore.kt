package com.novelrealm.mobile.core.data.session

import com.novelrealm.mobile.core.network.ACCOUNT_DELETED_REASON
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The single source of truth of the session, shared by the sign-in screens and the network layer.
 *
 * The session can end away from the sign-in screens: any call answered with a 401, once the token expired, makes the
 * network layer call [onUnauthorized], with the reason the server gave. The entry point of the app observes
 * [isAuthenticated] and brings the user back to the sign-in screen, wherever they were. Every holder of what belongs
 * to the account hears the session start and end through [register].
 */
class SessionStore(private val tokenStore: TokenStore) {

    private val scoped = CopyOnWriteArrayList<SessionScoped>()

    private val mutableIsAuthenticated = MutableStateFlow(tokenStore.isSignedIn())
    val isAuthenticated: StateFlow<Boolean> = mutableIsAuthenticated.asStateFlow()

    private val mutablePseudo = MutableStateFlow(tokenStore.getPseudo())
    val pseudo: StateFlow<String?> = mutablePseudo.asStateFlow()

    private val mutableAccount = MutableStateFlow(signedInAccount())

    /** The account signed in, which names the data it keeps on the device; null when signed out. */
    val account: StateFlow<AccountKey?> = mutableAccount.asStateFlow()

    private val mutableSessionExpired = MutableStateFlow(false)

    /** True when the session ended without a sign-out, so that the sign-in screen can say why. */
    val sessionExpired: StateFlow<Boolean> = mutableSessionExpired.asStateFlow()

    private val mutableAccountDeleted = MutableStateFlow(false)

    /** True when it ended with the account itself, deleted here, on another device or on the web site. */
    val accountDeleted: StateFlow<Boolean> = mutableAccountDeleted.asStateFlow()

    /** [store] hears every start and end of a session from now on, and at once the account signed in, if any. */
    fun register(store: SessionScoped) {
        scoped += store
        mutableAccount.value?.let(store::onSessionStarted)
    }

    fun onAuthenticated(token: String, pseudo: String?, userId: Long? = null) {
        tokenStore.saveSession(token, pseudo)
        userId?.let(tokenStore::saveUserId)
        mutablePseudo.value = pseudo
        mutableSessionExpired.value = false
        mutableAccountDeleted.value = false

        val account = signedInAccount()

        mutableAccount.value = account
        mutableIsAuthenticated.value = true
        account?.let { started -> scoped.forEach { it.onSessionStarted(started) } }
    }

    /** The id of the signed-in user, which a push names its recipient by; null when the session predates it. */
    fun userId(): Long? = tokenStore.getUserId()

    /**
     * Opens the encrypted token, which the launch no longer waits for: call it off the main thread. A session whose
     * token the Keystore lost ends as an expired one, rather than sending every call without a token.
     */
    fun restore() {
        if (!tokenStore.hasToken()) onUnauthorized()
    }

    fun onLoggedOut() {
        clearSession()
        mutableSessionExpired.value = false
        mutableAccountDeleted.value = false
    }

    /**
     * The server deleted [deleted]: the holders learn which account goes, then the session ends. The caller names the
     * account as it was before the deletion, since a call answered 401 in between ends the session first.
     */
    fun onAccountDeleted(deleted: AccountKey? = mutableAccount.value) {
        deleted?.let { account -> scoped.forEach { it.onAccountDeleted(account) } }
        endUnasked(accountDeleted = true)
    }

    /**
     * Called from network threads, by several calls failing at once: only the first one ends the session. When the
     * server says the account was deleted ([ACCOUNT_DELETED_REASON]), the device also forgets what it kept of it.
     */
    fun onUnauthorized(reason: String? = null) {
        if (!mutableIsAuthenticated.value) return

        val deleted = reason == ACCOUNT_DELETED_REASON

        if (deleted) mutableAccount.value?.let { gone -> scoped.forEach { it.onAccountDeleted(gone) } }

        endUnasked(accountDeleted = deleted)
    }

    fun acknowledgeExpiry() {
        mutableSessionExpired.value = false
        mutableAccountDeleted.value = false
    }

    private fun endUnasked(accountDeleted: Boolean) {
        clearSession()
        mutableAccountDeleted.value = accountDeleted
        mutableSessionExpired.value = true
    }

    private fun clearSession() {
        tokenStore.clear()
        mutablePseudo.value = null
        mutableAccount.value = null
        mutableIsAuthenticated.value = false
        scoped.forEach(SessionScoped::onSessionEnded)
    }

    private fun signedInAccount(): AccountKey? =
        if (tokenStore.isSignedIn()) AccountKey.of(tokenStore.getUserId(), tokenStore.getPseudo()) else null
}
