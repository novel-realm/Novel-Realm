package com.novelrealm.mobile.core.database.driver

import app.cash.sqldelight.db.SqlDriver
import com.novelrealm.mobile.core.database.Database
import com.novelrealm.mobile.core.database.profile.ProfileKey

/** Opens the database file named [fileName], creating it with the schema when it does not exist yet. */
fun interface DatabaseOpener {
    suspend fun open(fileName: String): SqlDriver
}

/** Reads the database of [profile], which exists and is not the one open, and closes it again. */
suspend fun <T> DatabaseOpener.read(profile: ProfileKey, block: suspend Database.() -> T): T {
    val driver = open(profile.fileName)

    return try {
        databaseOf(driver).block()
    } finally {
        driver.close()
    }
}
