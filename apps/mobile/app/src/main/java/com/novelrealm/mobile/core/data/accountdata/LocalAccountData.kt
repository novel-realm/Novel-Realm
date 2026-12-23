package com.novelrealm.mobile.core.data.accountdata

import android.util.Log
import com.novelrealm.mobile.core.data.session.AccountKey
import com.novelrealm.mobile.core.data.session.SessionScoped
import com.novelrealm.mobile.core.data.syncprofile.ProfileFiles
import com.novelrealm.mobile.core.database.profile.ProfileKey
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.withContext

private const val LOG_TAG = "LocalAccountData"

/** The tag of the background jobs that serve one account, which go with its data. */
fun accountJobTag(accountId: Long): String = "account-$accountId"

/**
 * The stores the data of the accounts is in, beside their databases: [own] are kept by account; [shared] are those of
 * the phone, the downloads and the sessions of the sites, which serve every account it knows.
 */
class AccountStores(val own: List<suspend (Long) -> Unit>, val shared: List<suspend () -> Unit>)

/** Runs a block between two switches of profile, with the profile open then, null before the first. */
fun interface BetweenSwitches {
    fun run(block: suspend (ProfileKey?) -> Unit)
}

/**
 * What this phone keeps of its accounts, and the only place that erases it: when a member signs out and removes the
 * data of this phone, and when an account is deleted, here or elsewhere. A new store kept by account joins [stores].
 *
 * The account is noted on the disk while its session is open, and its data goes once its database closed, so that no
 * screen writes any of it again. An erasure that did not end goes on at the next start, unless that account is open
 * then: the sign-out did not happen, or the member came back, and nothing goes. What the accounts share goes with the
 * last of them.
 */
class LocalAccountData(
    private val notes: ErasureNotes,
    private val databases: () -> ProfileFiles,
    private val stores: AccountStores,
    private val account: () -> Long?,
    private val betweenSwitches: BetweenSwitches,
    private val io: CoroutineContext,
) : SessionScoped {

    /** The notes of erasures that did not end, of the last run of the app or of this one: their account may be back. */
    private val left by lazy { ConcurrentHashMap.newKeySet<Long>().apply { addAll(notes.accounts()) } }

    /** Whether the account signed in is the only one this phone keeps the data of. */
    suspend fun isAlone(): Boolean = withContext(io) { databases().accounts().none { it != account() } }

    /** The member signs out next, and wants nothing of the account left on this phone. */
    suspend fun eraseAfterSignOut() {
        withContext(io) { account()?.let { note(it) } }
    }

    override fun onSessionEnded() = Unit

    override fun onAccountDeleted(account: AccountKey) {
        val id = account.name.toLongOrNull() ?: return

        note(id)
        // The session may have ended before: no switch of profile follows then
        betweenSwitches.run { open -> if (open != null) eraseNoted(open) }
    }

    /** The database of [open] opened, and that of every other profile is closed. */
    suspend fun onProfileOpened(open: ProfileKey) = withContext(io) {
        if (open is ProfileKey.Account && left.remove(open.accountId)) notes.remove(open.accountId)

        eraseNoted(open)
    }

    private fun note(accountId: Long) {
        // Read before the note joins them
        left
        notes.add(accountId)
    }

    private suspend fun eraseNoted(open: ProfileKey) {
        notes.accounts().filterNot { ProfileKey.Account(it) == open }.forEach { accountId ->
            runCatching { erase(accountId) }.onFailure {
                if (it is CancellationException) throw it

                left += accountId
                Log.w(LOG_TAG, "The data of an account is not all erased; the next start goes on", it)
            }
        }
    }

    private suspend fun erase(accountId: Long) {
        databases().delete(ProfileKey.Account(accountId))
        stores.own.forEach { it(accountId) }

        if (databases().accounts().isEmpty()) stores.shared.forEach { it() }

        notes.remove(accountId)
    }
}
