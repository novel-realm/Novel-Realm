package com.novelrealm.mobile.core.database

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.novelrealm.mobile.core.data.syncprofile.ProfileFiles
import com.novelrealm.mobile.core.database.driver.DatabaseOpener
import com.novelrealm.mobile.core.database.profile.DatabaseHandler
import com.novelrealm.mobile.core.database.profile.DeviceIdentity
import com.novelrealm.mobile.core.database.profile.ProfileDatabase
import java.io.File
import java.util.Properties
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher

/** Opens each profile in a file of [folder], as the phone does, the schema created in a new one. */
class FileOpener(private val folder: File) : DatabaseOpener {
    override suspend fun open(fileName: String): SqlDriver {
        Class.forName("org.sqlite.JDBC")

        val file = File(folder.apply { mkdirs() }, fileName)
        val fresh = !file.exists()
        val driver = JdbcSqliteDriver("jdbc:sqlite:${file.path}", Properties().apply { put("foreign_keys", "true") })

        if (fresh) Database.Schema.create(driver).await()

        return driver
    }
}

/** The databases of the profiles of one phone, each in a file under [folder], one open at a time. */
@OptIn(ExperimentalCoroutinesApi::class)
class ProfilesFixture(folder: File) {
    val profileFolder = File(folder, "profiles")
    val opener = FileOpener(profileFolder)
    val files = ProfileFiles(profileFolder)
    val profiles = ProfileDatabase(opener, DeviceIdentity(File(folder, "devices")), UnconfinedTestDispatcher())
    val handler = DatabaseHandler(profiles, UnconfinedTestDispatcher())
}
