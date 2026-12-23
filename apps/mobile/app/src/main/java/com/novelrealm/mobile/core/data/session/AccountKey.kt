package com.novelrealm.mobile.core.data.session

import android.content.SharedPreferences
import androidx.core.content.edit
import com.novelrealm.mobile.core.database.profile.ProfileKey
import java.net.URLEncoder

/**
 * The name the data of an account is kept under on the device, in a file name or a preference key: its user id, the
 * form the folders of the library, the updates and the messages already use. A session opened before the app kept the
 * id goes by its pseudo, in [alias] too once the id is known, so that a store moves what it kept under the pseudo to
 * the id at the next sign-in.
 */
class AccountKey(val name: String, val alias: String? = null) {

    override fun equals(other: Any?): Boolean = other is AccountKey && other.name == name

    override fun hashCode(): Int = name.hashCode()

    override fun toString(): String = name

    companion object {
        fun of(userId: Long?, pseudo: String?): AccountKey? {
            val byPseudo = pseudo?.let { "pseudo-${URLEncoder.encode(it, Charsets.UTF_8.name())}" }

            return when {
                userId != null -> AccountKey(userId.toString(), byPseudo)
                byPseudo != null -> AccountKey(byPseudo)
                else -> null
            }
        }
    }
}

/**
 * Gives [account] the value a store kept under [legacyKey] before it kept one per account, or under the [alias] of
 * the account, unless the account already has its own: the first account to sign in after the update takes it.
 */
fun SharedPreferences.adoptFor(account: AccountKey, legacyKey: String, keyOf: (String) -> String) {
    val own = keyOf(account.name)
    val former = listOfNotNull(account.alias?.let(keyOf), legacyKey).firstOrNull(::contains) ?: return

    edit {
        if (!contains(own)) putString(own, getString(former, null))
        remove(former)
    }
}

/** The profile that holds the reading of this account: the phone's own while signed out, or without its id. */
val AccountKey?.profile: ProfileKey get() = ProfileKey.of(this?.name?.toLongOrNull())
