package com.novelrealm.mobile.core.data.session

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.novelrealm.mobile.core.data.vault.SealedTokenVault
import com.novelrealm.mobile.core.data.vault.TokenVault

private const val IDENTITY_FILE_NAME = "novelrealm_session"
private const val KEY_SIGNED_IN = "signed_in"
private const val KEY_PSEUDO = "user_pseudo"
private const val KEY_USER_ID = "user_id"
private const val KEY_ENDING = "ending"
private const val NO_USER_ID = -1L

/**
 * The session token, in a [TokenVault] sealed by a key of the Android Keystore so that it is never readable on the
 * disk, and who is signed in, in plain preferences.
 *
 * Opening the token waits for the Keystore, which the main thread waited for at every launch: the root of the app only
 * needs to know whether someone is signed in, so that part never touches the Keystore, and the token opens on the
 * first network thread that asks for it, or wherever [SessionStore.restore] runs.
 */
class TokenStore internal constructor(
    private val vault: TokenVault,
    openIdentity: () -> SharedPreferences,
) {

    constructor(context: Context) : this(
        vault = SealedTokenVault(context),
        openIdentity = { context.getSharedPreferences(IDENTITY_FILE_NAME, Context.MODE_PRIVATE) },
    )

    private val identity: SharedPreferences by lazy(openIdentity)
    private val tokenLock = Any()
    private var token: String? = null
    private var tokenRead = false

    /** Whether the member asked to end the session open, by [markEnding]. */
    val isEnding: Boolean get() = isSignedIn() && identity.getBoolean(KEY_ENDING, false)

    fun saveSession(token: String, pseudo: String?) {
        writeToken(token)
        identity.edit {
            putBoolean(KEY_SIGNED_IN, true)
            putString(KEY_PSEUDO, pseudo)
            remove(KEY_ENDING)
        }
    }

    /**
     * Keeps [refreshed], which the server sent back to a call that carried [used]: nothing changes when the session has
     * another token by then, or none, since the call answered may be of an account that signed out meanwhile.
     */
    fun adoptToken(used: String, refreshed: String) = synchronized(tokenLock) {
        if (getToken() == used) writeToken(refreshed)
    }

    /** Waits for the Keystore the first time: call it off the main thread. */
    fun getToken(): String? = synchronized(tokenLock) {
        if (!tokenRead) {
            token = vault.read()
            tokenRead = true
        }

        token
    }

    /** Opens the token the first time, as [getToken] does. */
    fun hasToken(): Boolean = !getToken().isNullOrBlank()

    fun isSignedIn(): Boolean = identity.getBoolean(KEY_SIGNED_IN, false)

    fun getPseudo(): String? = identity.getString(KEY_PSEUDO, null)

    fun saveUserId(userId: Long) {
        identity.edit { putLong(KEY_USER_ID, userId) }
    }

    /** Null for a session opened by a version of the app that did not keep the id yet. */
    fun getUserId(): Long? = identity.getLong(KEY_USER_ID, NO_USER_ID).takeIf { it != NO_USER_ID }

    /**
     * Marks this session as one the member asked to end, on the disk when this returns: it lives in the file of the
     * session, so that the sign-out and a later sign-in take it with them.
     */
    fun markEnding() {
        if (isSignedIn()) identity.edit(commit = true) { putBoolean(KEY_ENDING, true) }
    }

    fun clear() {
        synchronized(tokenLock) {
            vault.clear()
            token = null
            tokenRead = true
        }

        // Kept false rather than removed, which would read the token again at the next launch.
        identity.edit {
            clear()
            putBoolean(KEY_SIGNED_IN, false)
        }
    }

    private fun writeToken(value: String) = synchronized(tokenLock) {
        vault.write(value)
        token = value
        tokenRead = true
    }
}
