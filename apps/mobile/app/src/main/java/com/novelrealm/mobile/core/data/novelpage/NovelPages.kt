package com.novelrealm.mobile.core.data.novelpage

import android.content.Context
import androidx.work.WorkerFactory
import com.novelrealm.client.api.EditionChapterApi
import com.novelrealm.client.api.SheetApi
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.link.LinkJobRepository
import com.novelrealm.mobile.core.data.link.LinkLookups
import com.novelrealm.mobile.core.data.link.LinkReason
import com.novelrealm.mobile.core.data.link.LinkRepository
import com.novelrealm.mobile.core.data.link.LinkRequests
import com.novelrealm.mobile.core.data.link.LinkSession
import com.novelrealm.mobile.core.data.link.LinkWorker
import com.novelrealm.mobile.core.data.linkreport.LaneSite
import com.novelrealm.mobile.core.data.linkreport.LinkLane
import com.novelrealm.mobile.core.data.linkreport.LinkLaneParts
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.novelsource.NovelSources
import com.novelrealm.mobile.core.data.serverlist.ServerChapterList
import com.novelrealm.mobile.core.data.serverlist.ServerLookup
import com.novelrealm.mobile.core.data.source.catalogue.sourceResult
import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import com.novelrealm.mobile.core.database.profile.DatabaseHandler

/**
 * The novel screen and the link lane, built once for the app: the repositories the screen's view models take, the
 * worker factory of the lane, and the request of a novel's server ids, which the reader and the community surfaces
 * make too.
 */
class NovelPages(context: Context, handler: DatabaseHandler, private val interactors: NovelInteractors,
    private val remote: NovelRemote) {

    private val novels = NovelRepository(handler)
    private val links = LinkRepository(handler)
    private val storedSources = SourceRepository(handler)
    private val sources = NovelSources(storedSources, remote.registry)
    private val session = LinkSession(handler, remote.signedIn)
    private val jobs = LinkJobRepository(handler)
    private val requests = LinkRequests(jobs, session, { profile, expedited ->
        LinkWorker.schedule(context.applicationContext, profile, expedited)
    })

    private val sheets by lazy { remote.retrofit.create(SheetApi::class.java) }
    private val lane by lazy {
        LinkLane(LinkLaneParts(jobs, novels, ChapterRepository(handler), links, ::laneSite,
            interactors.syncChaptersWithSource, LinkLookups(handler)::getMovedFromWork), sheets, remote.locks)
    }

    private val server by lazy {
        NovelServer(ServerChapterList(remote.retrofit.create(EditionChapterApi::class.java),
            interactors.insertServerChapters), ServerLookup(sheets, links), links, requests, remote.signedIn,
            remote.requestSync)
    }

    val workerFactory: WorkerFactory get() = LinkWorker.Factory(lane, session)

    val page by lazy { NovelPageRepository(novels, ChapterRepository(handler), links, sources::follow, remote.library) }
    val edits by lazy { NovelEditRepository(interactors, novels, remote.scope) }
    val refresh by lazy { NovelRefreshRepository(interactors, server) }

    val marks by lazy {
        ChapterMarkRepository(interactors, remote.library, remote.downloads)
    }

    /** Asks for [novelId]'s server ids, for the [reason] that needs them. */
    suspend fun requestLink(novelId: Long, reason: LinkReason) = requests.request(novelId, reason)

    /** Starts the link lane at once for the jobs already waiting, as the reader asks once it queued its own. */
    suspend fun wakeLinkLane() = requests.wake(expedited = true)

    /** Asks for the chapters the phone lacks of [novel], for the reader of [reading]; a failure stays silent. */
    suspend fun completeList(novel: Novel, reading: Long) {
        sourceResult { refresh.completeList(novel, sources.of(novel), reading) }
    }

    /** Asks the link lane, each time an account opens, for the library novels the server has not named. */
    fun followSignIn() = requests.followSignIn(remote.scope)

    private suspend fun laneSite(novel: Novel): LaneSite? {
        val site = sources.of(novel)
        val family = site.stored ?: return null

        // The server refuses the key of a variant that the index no longer lists
        val variant = novel.variant?.let { storedSources.getSource(it) }?.takeIf { it.installed }
        val reported = variant ?: family

        return LaneSite(reported.key, reported.language, site.source, family.key, site.personal)
    }
}
