package com.novelrealm.mobile.core.data.syncprofile

import app.cash.sqldelight.db.SqlDriver
import com.novelrealm.mobile.core.data.syncapply.ApplyMode
import com.novelrealm.mobile.core.data.syncapply.SyncResponseApplier
import com.novelrealm.mobile.core.data.syncbatch.BatchHeader
import com.novelrealm.mobile.core.data.syncbatch.SentRows
import com.novelrealm.mobile.core.data.syncbatch.SyncCollector
import com.novelrealm.mobile.core.data.syncrun.PULL_AFTER_MERGE
import com.novelrealm.mobile.core.data.syncrun.PULL_FIRST
import com.novelrealm.mobile.core.database.Database
import com.novelrealm.mobile.core.database.driver.DatabaseOpener
import com.novelrealm.mobile.core.database.driver.databaseOf
import com.novelrealm.mobile.core.database.profile.DatabaseHandler
import com.novelrealm.mobile.core.database.profile.ProfileDatabase
import com.novelrealm.mobile.core.database.profile.ProfileKey
import java.util.UUID

/** The most batches the copy of a signed-out profile reads, far above any library: a safety against a loop. */
private const val MAX_COPIED_BATCHES = 10_000

/**
 * The first sign-in of an account on a phone read on signed out (plan 2.12). The signed-out profile keeps only what it
 * added; then its file becomes the account's when the account has none on the phone, or is copied into the account's,
 * each row it copies marked to push, and deleted. Either way the account pulls from the start before it pushes, so that
 * a value the account already holds is compared with the copied one, and the categories of one name become one.
 */
class FirstSignIn(
    private val profiles: ProfileDatabase,
    private val files: ProfileFiles,
    private val opener: DatabaseOpener,
    private val apply: (DatabaseHandler) -> SyncResponseApplier,
) {

    /**
     * Joins the signed-out profile to [account], both closed, and leaves the account's open; false, with nothing
     * opened, when the signed-out profile holds nothing to join.
     */
    suspend fun join(account: ProfileKey.Account, handler: DatabaseHandler): Boolean {
        val (driver, signedOut) = openPending() ?: return false

        signedOut.keepOnlyAdditions()

        if (files.exists(account)) {
            profiles.open(account)
            copy(signedOut, account, handler)
            driver.close()
            files.delete(ProfileKey.Local)
        } else {
            driver.close()
            files.rename(ProfileKey.Local, account)
            profiles.open(account)
        }

        handler.write { database.metaQueries.setValue(PULL_FIRST, PULL_AFTER_MERGE) }

        return true
    }

    /** The signed-out profile, open, when it holds something to join. */
    private suspend fun openPending(): Pair<SqlDriver, Database>? {
        val driver = if (files.exists(ProfileKey.Local)) opener.open(ProfileKey.Local.fileName) else return null
        val database = databaseOf(driver)
        val pending = database.hasPending()

        if (!pending) driver.close()

        return (driver to database).takeIf { pending }
    }

    private suspend fun copy(local: Database, account: ProfileKey.Account, handler: DatabaseHandler) {
        val collector = SyncCollector()
        val applier = apply(handler)
        val header = BatchHeader(account.accountId, UUID.randomUUID().toString(), null, null)

        repeat(MAX_COPIED_BATCHES) {
            val batch = collector.collect(local, header)

            if (batch.sent.isEmpty) return

            applier.apply(batch.request.asCopiedPage(), SentRows(), ApplyMode.Copy)
            handler.write { copyFinishes(batch.request) }
            local.forgetCopied(batch.sent)
        }
    }
}
