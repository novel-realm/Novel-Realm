package com.novelrealm.mobile.core.data.session

/**
 * A holder of what belongs to the account signed in, which registers with [SessionStore.register] when the container
 * builds it, so that no sign-out depends on someone remembering it. The session also ends on a 401 once the token
 * expired, after a week without the app: what the account wants back then, its downloads or its progress waiting for
 * the network, is kept under its [AccountKey] and switched, never deleted; only what lives in memory is forgotten.
 *
 * The calls come on the thread that changed the session, a network thread for an expired token: they return at once
 * and are safe from any thread.
 */
interface SessionScoped {
    fun onSessionEnded()

    /** Also called at registration when an account is already signed in. */
    fun onSessionStarted(account: AccountKey) = Unit

    /** Before [onSessionEnded], which nothing names the account after: what the device keeps of it is to go. */
    fun onAccountDeleted(account: AccountKey) = Unit
}
