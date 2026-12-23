package com.novelrealm.mobile.core.data.accountdata

import com.novelrealm.mobile.core.data.account.AuthRepository
import com.novelrealm.mobile.core.data.session.SessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The sign-out the member confirmed, which runs in the [scope] of the app: its calls take seconds on a slow network,
 * and a member who leaves the app meanwhile still signs out. The account to erase is noted in the same run, so that no
 * note stays behind for a later sign-out that promised to keep the data.
 */
class SignOut(
    private val authRepository: AuthRepository,
    private val session: SessionStore,
    private val accountData: LocalAccountData,
    private val scope: CoroutineScope,
) {

    private val ending = Mutex()

    /** Asked again before the first run ended, from the app opened anew, it ends the session once. */
    fun start(removeData: Boolean) {
        scope.launch {
            if (removeData) accountData.eraseAfterSignOut()

            ending.withLock { if (session.isAuthenticated.value) authRepository.logout() }
        }
    }
}
