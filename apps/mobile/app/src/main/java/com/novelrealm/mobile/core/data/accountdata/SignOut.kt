package com.novelrealm.mobile.core.data.accountdata

import com.novelrealm.mobile.core.data.account.AuthRepository
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The sign-out the member confirmed, which runs in the [scope] of the app: its calls take seconds on a slow network,
 * and a member who leaves the app meanwhile still signs out. The account to erase is noted in the same run, so that no
 * note stays behind for a later sign-out that promised to keep the data.
 *
 * A sign-out that erases is marked on the session before anything else: [endSessionCutShort] finishes at the next
 * start the one the end of the app interrupts.
 */
class SignOut(
    private val authRepository: AuthRepository,
    private val session: SessionStore,
    private val tokens: TokenStore,
    private val accountData: LocalAccountData,
    private val scope: CoroutineScope,
) {

    private val ending = Mutex()

    /** Asked again before the first run ended, from the app opened anew, it ends the session once. */
    fun start(removeData: Boolean) {
        scope.launch {
            if (removeData) {
                tokens.markEnding()
                accountData.eraseAfterSignOut()
            }

            ending.withLock { if (session.isAuthenticated.value) authRepository.logout() }
        }
    }
}

/**
 * Ends the session whose sign-out was to erase its data and never came to its end. It runs before anything reads the
 * session, so that nothing of the account is sent or shown: the app starts signed out, and [LocalAccountData] erases
 * the account noted here as after any sign-out. The server needs no call: it keeps no session, the token goes with the
 * phone's, and the app forgets its push token at each start signed out.
 */
internal fun endSessionCutShort(tokens: TokenStore, notes: ErasureNotes) {
    if (!tokens.isEnding) return

    tokens.getUserId()?.let(notes::add)
    tokens.clear()
}
