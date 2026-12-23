package com.novelrealm.mobile.core.data.syncprofile

import com.novelrealm.mobile.core.database.Database
import com.novelrealm.mobile.core.database.driver.DatabaseOpener
import com.novelrealm.mobile.core.database.driver.read
import com.novelrealm.mobile.core.database.profile.DatabaseHandler
import com.novelrealm.mobile.core.database.profile.ProfileKey
import java.io.File

/** The companions SQLite keeps beside a database in WAL mode, which move and go with it. */
private val COMPANIONS = listOf("-wal", "-shm", "-journal")

/** The name of an account's database, as [ProfileKey.fileName] writes it. */
private val ACCOUNT_FILE = Regex("""reading-(\d+)\.db""")

/** The databases of the profiles of this phone, the open one and the others: read between two switches of profile. */
class ProfileDatabases(
    val files: ProfileFiles,
    private val opener: DatabaseOpener,
    val handler: DatabaseHandler,
) {

    suspend fun <T> read(profile: ProfileKey, block: suspend Database.() -> T): T =
        if (handler.sessions.value?.key == profile) handler.await(block) else opener.read(profile, block)
}

/** The files of the profile databases, in the folder the opener creates them in. */
class ProfileFiles(private val folder: File) {

    fun exists(profile: ProfileKey): Boolean = File(folder, profile.fileName).isFile

    /** The accounts this phone holds a database of. */
    fun accounts(): Set<Long> = folder.list().orEmpty()
        .mapNotNull { ACCOUNT_FILE.matchEntire(it)?.groupValues?.get(1)?.toLongOrNull() }
        .toSet()

    /** The profiles this phone holds a database of, the signed-out one included. */
    fun profiles(): List<ProfileKey> =
        accounts().map(ProfileKey::Account) + listOfNotNull(ProfileKey.Local.takeIf(::exists))

    /** Gives the database of [from] to [to], whose file does not exist; both are closed. */
    fun rename(from: ProfileKey, to: ProfileKey) {
        val target = File(folder, to.fileName)

        check(!target.exists()) { "The profile ${to.name} already has a database" }

        File(folder, from.fileName).renameTo(target)
        COMPANIONS.forEach { suffix ->
            File(folder, from.fileName + suffix).takeIf(File::exists)?.renameTo(File(folder, to.fileName + suffix))
        }
    }

    /** Deletes the database of [profile], closed, and its companions. */
    fun delete(profile: ProfileKey) {
        File(folder, profile.fileName).delete()
        COMPANIONS.forEach { File(folder, profile.fileName + it).delete() }
    }
}
