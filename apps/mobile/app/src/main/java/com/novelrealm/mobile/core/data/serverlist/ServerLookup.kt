package com.novelrealm.mobile.core.data.serverlist

import com.novelrealm.client.api.SheetApi
import com.novelrealm.client.model.SheetAddressRequest
import com.novelrealm.client.model.SheetLookupRequest
import com.novelrealm.mobile.core.data.link.LinkRepository
import com.novelrealm.mobile.core.data.link.NovelFigures
import com.novelrealm.mobile.core.data.link.ServerIds
import com.novelrealm.mobile.core.data.sheetreport.addressOf
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.safeApiCall
import kotlin.time.Clock

/** A novel of the phone as the server's lookup names it: its id, its address and the key of its source's family. */
data class LookupEntry(val novelId: Long, val url: String, val familyKey: String)

/**
 * Asks the server whether it keeps a novel (`POST /api/sheets/lookup`), and writes what it answered in `novel_link`:
 * its ids and its figures, or empty figures dated now when the server does not know it, so that the novel screen does
 * not ask again within the hour. Ids already set stay when the server forgot them.
 */
class ServerLookup(
    private val api: SheetApi,
    private val links: LinkRepository,
    private val clock: Clock = Clock.System,
) {

    /** Looks [entry] up; false when the server could not be reached. */
    suspend fun lookUp(entry: LookupEntry): Boolean {
        val asked = SheetAddressRequest(addressOf(entry.familyKey, entry.url), entry.familyKey)
        val request = SheetLookupRequest(listOf(asked))
        val answer = safeApiCall { api.lookup(request) }

        if (answer !is ApiResult.Success) return false

        val found = answer.data.firstOrNull()
        val figures = found?.let { NovelFigures(it.averageRating, it.ratingCount, it.readerCount, clock.now()) }
            ?: NovelFigures(null, null, null, clock.now())

        links.saveLookup(entry.novelId, found?.let { ServerIds(it.novelId, it.editionId) }, figures)

        return true
    }
}
