package com.novelrealm.mobile.core.data.libraryupdate.work

import android.content.Context
import android.util.Log
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import com.novelrealm.client.api.EditionChapterApi
import com.novelrealm.mobile.core.data.category.GetCategories
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chapterlookup.GetChaptersByNovelId
import com.novelrealm.mobile.core.data.chaptermark.SetReadStatus
import com.novelrealm.mobile.core.data.chaptersync.InsertServerChapters
import com.novelrealm.mobile.core.data.download.manager.DownloadManager
import com.novelrealm.mobile.core.data.download.work.AndroidDownloadNetwork
import com.novelrealm.mobile.core.data.library.favorite.GetLibraryNovel
import com.novelrealm.mobile.core.data.libraryupdate.notify.ActionParts
import com.novelrealm.mobile.core.data.libraryupdate.notify.LibraryUpdateAction
import com.novelrealm.mobile.core.data.libraryupdate.notify.LibraryUpdateActions
import com.novelrealm.mobile.core.data.libraryupdate.notify.LibraryUpdateNotifier
import com.novelrealm.mobile.core.data.libraryupdate.run.LibraryUpdateRunner
import com.novelrealm.mobile.core.data.libraryupdate.run.ManualUpdateStore
import com.novelrealm.mobile.core.data.libraryupdate.run.NewChapterDownloads
import com.novelrealm.mobile.core.data.libraryupdate.run.RunnerParts
import com.novelrealm.mobile.core.data.libraryupdate.run.ServerChapterUpdate
import com.novelrealm.mobile.core.data.libraryupdate.run.ServerFirstStep
import com.novelrealm.mobile.core.data.libraryupdate.run.ServerStepParts
import com.novelrealm.mobile.core.data.link.LinkReason
import com.novelrealm.mobile.core.data.link.LinkLookups
import com.novelrealm.mobile.core.data.link.LinkRepository
import com.novelrealm.mobile.core.data.novelchange.UpdateNovelFromRemote
import com.novelrealm.mobile.core.data.novellookup.GetNovel
import com.novelrealm.mobile.core.data.novelsource.NovelSources
import com.novelrealm.mobile.core.data.source.registry.SourceRegistry
import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import com.novelrealm.mobile.core.database.profile.DatabaseHandler
import com.novelrealm.mobile.core.database.profile.ProfileDatabase
import com.novelrealm.mobile.core.database.profile.ProfileKey
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.safeApiCall
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.preference.settings.DownloadPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import retrofit2.Retrofit

internal const val LIBRARY_UPDATE_LOG_TAG = "LibraryUpdate"

/**
 * The database and settings the library update reads, the profile the session names, which those settings are of, and
 * the scope its buttons act in.
 */
data class LibraryUpdateInput(
    val signedIn: () -> ProfileKey,
    val profiles: ProfileDatabase,
    val handler: DatabaseHandler,
    val library: LibraryPreferences,
    val download: DownloadPreferences,
    val scope: CoroutineScope,
)

/** The interactors of Mihon's library update and of its notification buttons. */
data class LibraryUpdateInteractors(
    val getLibraryNovel: GetLibraryNovel,
    val getNovel: GetNovel,
    val getCategories: GetCategories,
    val getChaptersByNovelId: GetChaptersByNovelId,
    val updateNovelFromRemote: UpdateNovelFromRemote,
    val insertServerChapters: InsertServerChapters,
    val setReadStatus: SetReadStatus,
)

/** The network and the other lanes: the sites, the server, the sync, the link lane and the downloads. */
data class LibraryUpdateRemote(
    val registry: () -> SourceRegistry,
    val signedIn: StateFlow<Boolean>,
    val retrofit: Retrofit,
    val requestSync: () -> Unit,
    val requestLink: suspend (Long, LinkReason) -> Unit,
    val downloads: () -> DownloadManager,
)

/**
 * The library update of the app, built once: Mihon's LibraryUpdateWorker and MetadataUpdateWorker with their
 * scheduler and notifier, the buttons of the notifications, and the schedule kept as the settings change.
 */
class LibraryUpdates(
    context: Context,
    private val input: LibraryUpdateInput,
    private val interactors: LibraryUpdateInteractors,
    private val remote: LibraryUpdateRemote,
) {

    private val appContext = context.applicationContext
    private val workManager by lazy { WorkManager.getInstance(appContext) }
    private val links = LinkRepository(input.handler)
    private val chapters = ChapterRepository(input.handler)
    private val notifier = LibraryUpdateNotifier(appContext, input.scope) {
        input.library.hideLibraryNotificationTitles.get()
    }

    private val sources by lazy { NovelSources(SourceRepository(input.handler), remote.registry()) }

    private val runner = LibraryUpdateRunner(RunnerParts(interactors.getNovel::await, { sources.of(it) },
        { interactors.updateNovelFromRemote(it) }))

    private val actions = LibraryUpdateActions(
        ActionParts({ input.handler.session().key.name }, chapters::getChaptersByNovelId, interactors.setReadStatus,
            remote.downloads),
        NewChapterDownloads(input.download, interactors.getCategories::await, interactors.getCategories::await,
            interactors.getChaptersByNovelId::await),
        notifier,
    )

    val scheduler by lazy { LibraryUpdateScheduler(workManager, input.library) }

    val manual = ManualUpdateStore()

    private val job by lazy {
        LibraryUpdateJob(JobInputs(::runProfile, ::isCurrent, interactors.getLibraryNovel::await,
            interactors.getNovel::await, { remote.signedIn.value }, serverStep()), runner, input.library,
            JobOutputs(notifier::showProgress, notifier::announce, actions::downloadNew, ::requestLinks,
                QueueFeedback(manual::record, notifier::showSizeWarning)) { Log.i(LIBRARY_UPDATE_LOG_TAG, it) },
            interactors.getCategories::await)
    }

    /** The workers of the library update, for the WorkManager configuration of the app. */
    val workerFactory: List<WorkerFactory> = listOf(
        LibraryUpdateWorker.Factory {
            val network = AndroidDownloadNetwork(appContext)
            LibraryUpdateWorkerParts(job, notifier, scheduler, input.library) { network.issue(true) == null }
        },
        MetadataUpdateWorker.Factory {
            MetadataUpdateParts(interactors.getLibraryNovel::await, runner, notifier::showProgress,
                notifier::showSizeWarning, notifier::foregroundInfo, notifier::cancelProgress)
        },
    )

    /** Creates the channels, then keeps the schedule as the settings set it. */
    fun start() {
        notifier.createChannels()
        input.scope.launch {
            input.library.hideLibraryNotificationTitles.changes().distinctUntilChanged().drop(1)
                .collect { notifier.privacyChanged() }
        }

        input.scope.launch {
            input.library.autoUpdateInterval.changes()
                .combine(input.library.autoUpdateDeviceRestrictions.changes(), ::Pair)
                .distinctUntilChanged()
                .collect { scheduler.setupTask() }
        }
    }

    /** Android keeps the name a channel was created with: a change of language names them again. */
    fun createChannels() = notifier.createChannels()

    /**
     * Starts the update of [categoryId], or of the library, in the profile open, and a sync beside it, as a pull to
     * refresh asks; false when an update already runs.
     */
    suspend fun startNow(categoryId: Long? = null): Boolean {
        remote.requestSync()

        return scheduler.startNow(input.handler.session().key.name, categoryId)
    }

    /** The start of the update, for the screens that offer it. */
    val startLibraryUpdate = StartLibraryUpdate(::startNow)

    /** Starts the refresh of the details of the library; false when one already runs. */
    suspend fun startMetadataUpdate(): Boolean = MetadataUpdateWorker.startNow(workManager)

    /** A profile closes: its update stops and its notifications go, so that none acts on the next profile. */
    fun closing() {
        manual.clear()
        input.scope.launch { scheduler.stop() }
        notifier.cancelAll()
    }

    fun onAction(action: LibraryUpdateAction) {
        input.scope.launch {
            when (action) {
                LibraryUpdateAction.Cancel -> scheduler.stop()
                is LibraryUpdateAction.MarkRead -> actions.markRead(action.chapters)
                is LibraryUpdateAction.Download -> actions.download(action.chapters)
            }
        }
    }

    // Once the session changed, what the run counts would go to the settings of the next account
    private fun isCurrent(generation: Long): Boolean =
        input.profiles.isCurrent(generation) && input.profiles.session.value?.key == input.signedIn()

    private suspend fun runProfile(): RunProfile =
        input.handler.session().let { RunProfile(it.key.name, it.generation) }

    private fun serverStep(): ServerFirstStep {
        val api = remote.retrofit.create(EditionChapterApi::class.java)
        val update = ServerChapterUpdate(interactors.insertServerChapters, interactors.getChaptersByNovelId,
            interactors.setReadStatus, input.library)

        return ServerFirstStep(ServerStepParts(remote.requestSync, LinkLookups(input.handler)::getLibraryCursors,
            { request -> (safeApiCall { api.chaptersAfter(request) } as? ApiResult.Success)?.data },
            update::await))
    }

    private suspend fun requestLinks(novelIds: List<Long>) {
        novelIds.filter { links.getNovelLink(it)?.serverEditionId != null }
            .forEach { remote.requestLink(it, LinkReason.NEW_CHAPTERS) }
    }
}
