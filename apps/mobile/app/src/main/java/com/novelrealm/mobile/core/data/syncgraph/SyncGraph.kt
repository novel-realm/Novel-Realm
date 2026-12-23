package com.novelrealm.mobile.core.data.syncgraph

import android.content.Context
import com.novelrealm.client.api.SyncCoverApi
import com.novelrealm.mobile.core.data.accountdata.LocalAccountData
import com.novelrealm.mobile.core.data.category.CategoryRepository
import com.novelrealm.mobile.core.data.category.CategorySettings
import com.novelrealm.mobile.core.data.cover.CoverCache
import com.novelrealm.mobile.core.data.migration.migrate.MovedNovelCarry
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.profile
import com.novelrealm.mobile.core.data.syncapply.SyncResponseApplier
import com.novelrealm.mobile.core.data.synccover.CoverTransfer
import com.novelrealm.mobile.core.data.synccover.CustomCovers
import com.novelrealm.mobile.core.data.syncprofile.FirstSignIn
import com.novelrealm.mobile.core.data.syncprofile.ProfileFiles
import com.novelrealm.mobile.core.data.syncprofile.ProfileSteps
import com.novelrealm.mobile.core.data.syncprofile.ProfileSwitcher
import com.novelrealm.mobile.core.data.syncprofile.ProfileWrites
import com.novelrealm.mobile.core.data.syncrun.SyncLoop
import com.novelrealm.mobile.core.data.syncrun.SyncTransport
import com.novelrealm.mobile.core.data.syncschedule.CoverUploadWorker
import com.novelrealm.mobile.core.data.syncschedule.SyncHooks
import com.novelrealm.mobile.core.data.syncschedule.SyncScheduler
import com.novelrealm.mobile.core.data.syncschedule.SyncWorker
import com.novelrealm.mobile.core.data.syncschedule.SyncWorkerFactory
import com.novelrealm.mobile.core.data.syncschedule.WorkManagerSyncWork
import com.novelrealm.mobile.core.data.syncstatus.SyncStatusRepository
import com.novelrealm.mobile.core.database.driver.AndroidDatabaseOpener
import com.novelrealm.mobile.core.database.profile.DatabaseHandler
import com.novelrealm.mobile.core.database.profile.ProfileDatabase
import com.novelrealm.mobile.core.database.profile.ProfileKey
import com.novelrealm.mobile.core.database.write.DirtySignal
import com.novelrealm.mobile.core.database.write.NovelWriteLocks
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import retrofit2.Retrofit
import retrofit2.create

/** The value of the `sync` field of the push the server sends when another device of the account pushed. */
private const val READING_SYNC = "reading"

/** What the sync is built from: the reading database of the container, its network and its session. */
class SyncSources(
    val context: Context,
    val scope: CoroutineScope,
    val io: CoroutineContext,
    val database: SyncDatabase,
    val network: SyncNetwork,
    val session: SessionStore,
)

class SyncDatabase(
    val profiles: ProfileDatabase,
    val files: ProfileFiles,
    val handler: DatabaseHandler,
    val locks: NovelWriteLocks,
    val coverCache: CoverCache,
)

/** What the reading database tells the sync: each write of the member's state, and a chapter the reader finished. */
class SyncSignals(val dirty: DirtySignal, val chapterFinished: () -> Unit)

class SyncNetwork(val retrofit: Retrofit, val json: Json)

/** What the phone keeps outside the databases and that depends on the open one, each built when first used. */
class ProfileFollowers(val categorySettings: (ProfileKey) -> CategorySettings, val accountData: () -> LocalAccountData)

/**
 * The sync of the reading database and the switch of profile, wired once for the container: its jobs, its triggers,
 * the push of the server, the images of the custom covers and the line the Settings show. [followers],
 * outside the databases, follow the profile that opens.
 */
class SyncGraph(private val sources: SyncSources, private val followers: ProfileFollowers) {

    private val profiles = sources.database.profiles
    private val handler = sources.database.handler
    private val covers = CustomCovers(sources.database.coverCache)

    private val work = WorkManagerSyncWork(sources.context, SyncWorker::class.java, CoverUploadWorker::class.java)

    private val coverTransfer by lazy {
        CoverTransfer(sources.network.retrofit.create<SyncCoverApi>(), covers, handler, sources.io)
    }

    val loop by lazy {
        val applier = SyncResponseApplier(handler, sources.database.locks, onCategoryMerged = {
            profiles.session.value?.let { open -> followers.categorySettings(open.key).merged(it.absorbed, it.kept) }
        }, onServerReset = { coverTransfer.sendAgain() })

        SyncLoop(handler, profiles, SyncTransport.over(sources.network.retrofit), applier, sources.network.json)
    }

    val scheduler by lazy { SyncScheduler(work, loop, handler, sources.scope, hooks) }

    /** The writes a screen leaves to finish, which a switch of profile drains first. */
    val writes = ProfileWrites(profiles, sources.scope)

    val switcher by lazy {
        val firstSignIn = FirstSignIn(profiles, sources.database.files, AndroidDatabaseOpener(sources.context),
            ::applierOf)

        ProfileSwitcher(profiles, handler, writes, firstSignIn, steps)
    }

    val status by lazy { SyncStatusRepository(handler, loop, scheduler, coverTransfer) }

    val workerFactory = SyncWorkerFactory({ scheduler }, ::uploadCovers)


    /** Told after each write of the member's state: the push follows. */
    val dirtySignal = DirtySignal { scheduler.dirty() }

    /** The custom covers, which a choice of the member stores before naming it on the novel. */
    val customCovers: CustomCovers get() = covers

    /** A custom cover was chosen here: it goes up now, on a network, rather than after the next sync. */
    fun requestCoverUpload() {
        loop.account?.let(work::uploadCovers)
    }

    private var restartTask: () -> Unit = {}
    private var stopWork: suspend () -> Unit = {}
    private var cancelNotifications: (ProfileKey) -> Unit = {}
    private var announceJoined: () -> Unit = {}

    /**
     * Opens the profile of the session and follows it. [restart] starts the activity again in a new task after a
     * switch, [stopping] ends the work of a profile that closes, the sync aside, [closing] cancels its notifications,
     * and [joined] tells the member the reading of this phone joined the account; the writes the screens left, as the
     * reader's, are on [writes], which the switch drains before the database closes.
     */
    fun start(restart: () -> Unit, stopping: suspend () -> Unit, closing: (ProfileKey) -> Unit,
        joined: () -> Unit = {}) {
        restartTask = restart
        stopWork = stopping
        cancelNotifications = closing
        announceJoined = joined
        switcher.follow(sources.scope, sources.session.account.map { it.profile })
    }

    /** The app on the screen pulls when the last pull is old, and leaving it pushes what waits for the debounce. */
    fun followForeground(shown: Flow<Boolean>) {
        sources.scope.launch {
            shown.collect { visible -> if (visible) scheduler.onForeground() else scheduler.onBackground() }
        }
    }

    /** A push of the server: the `sync` one asks for a pull, when it is for the account open. */
    fun onPush(data: Map<String, String>): Boolean {
        if (data["sync"] != READING_SYNC) return false

        if (data["recipientId"] == loop.account?.name) scheduler.requestSync()

        return true
    }

    private fun applierOf(handler: DatabaseHandler) = SyncResponseApplier(handler, sources.database.locks)

    private suspend fun uploadCovers(profileName: String?): Boolean =
        loop.account?.name != profileName || coverTransfer.upload()

    private val movedNovels by lazy { MovedNovelCarry(handler) }

    private val hooks = object : SyncHooks {
        override suspend fun afterSync(profile: ProfileKey) {
            movedNovels.carry()
            coverTransfer.downloadMissing()

            if (coverTransfer.hasPending()) work.uploadCovers(profile)
        }
    }

    private val steps = object : ProfileSteps {
        override suspend fun stop(profile: ProfileKey) {
            stopWork()
            scheduler.stop(profile)
        }

        override fun closing(profile: ProfileKey) = cancelNotifications(profile)

        override suspend fun withoutSync(block: suspend () -> Unit) = loop.exclusive(block)

        override suspend fun opened(profile: ProfileKey) {
            if (profile is ProfileKey.Account) {
                followers.categorySettings(profile).nameByUuid(CategoryRepository(handler).getAll())
            }

            followers.accountData().onProfileOpened(profile)
        }

        override fun start(profile: ProfileKey) = scheduler.start(profile)

        override fun joined() = announceJoined()

        override fun restart() = restartTask()
    }
}
